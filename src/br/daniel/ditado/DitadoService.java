package br.daniel.ditado;

import android.accessibilityservice.AccessibilityService;
import android.app.AlertDialog;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaRecorder;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.view.accessibility.*;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;

public class DitadoService extends AccessibilityService {
    private static final int IDLE = 0, REC = 1, BUSY = 2;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private TextView button;
    private WindowManager.LayoutParams lp;
    private MediaRecorder recorder;
    private File audio;
    private int state = IDLE;
    private boolean shown;
    private long started;
    private TextView undoButton;
    private AccessibilityNodeInfo lastNode;
    private String lastBefore, lastRaw, lastResult;

    private final Runnable limit = new Runnable() { public void run() { if (state == REC) stop(); } };

    @Override protected void onServiceConnected() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        button = new TextView(this);
        int size = dp(Look.sizeDp(prefs()));
        lp = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        SharedPreferences p = prefs();
        p.edit().remove("mode").apply();  // sempre começa no modo Normal
        lp.x = p.getInt("x", getResources().getDisplayMetrics().widthPixels - size - dp(8));
        lp.y = p.getInt("y", getResources().getDisplayMetrics().heightPixels / 3);
        button.setOnTouchListener(new Touch());
        paint();
        refresh();
        p.registerOnSharedPreferenceChangeListener(look);
    }

    private SharedPreferences prefs() { return getSharedPreferences("cfg", MODE_PRIVATE); }
    private int mode() { int m = prefs().getInt("mode", 0); return m >= 0 && m < Groq.MODE_NAMES.length ? m : 0; }

    private void chooseMode() {
        hideUndo();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        final AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Ditado")
            .setView(scroll)
            .setPositiveButton("Fechar", null)
            .setNeutralButton("Configurações", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    startActivity(new Intent(DitadoService.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            }).create();
        Context c = dialog.getContext();
        action(c, box, dialog, "↩ Desfazer último ditado", lastResult != null, new Runnable() { public void run() { undo(); } });
        action(c, box, dialog, "Usar o texto sem revisão", lastResult != null, new Runnable() { public void run() { useRaw(); } });
        action(c, box, dialog, "Histórico", true, new Runnable() { public void run() {
            History.show(DitadoService.this, prefs(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        } });
        RadioGroup group = new RadioGroup(c);
        for (int i = 0; i < Groq.MODE_NAMES.length; i++) {
            final int which = i;
            RadioButton option = new RadioButton(c);
            option.setId(1000 + i);
            option.setText(Groq.MODE_NAMES[i]);
            option.setTextSize(16);
            option.setPadding(dp(8), dp(8), 0, dp(8));
            option.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                prefs().edit().putInt("mode", which).apply();
                dialog.dismiss();
                paint();
            } });
            group.addView(option);
        }
        group.check(1000 + mode());
        box.addView(group);
        dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        dialog.show();
    }

    private void action(Context c, LinearLayout box, final AlertDialog dialog, String name, boolean on, final Runnable run) {
        Button b = new Button(c);
        b.setText(name);
        b.setAllCaps(false);
        b.setEnabled(on);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            dialog.dismiss();
            ui.postDelayed(run, 350);  // espera o campo de texto voltar a ter o foco
        } });
        box.addView(b);
    }

    /** Só troca o texto se o campo ainda estiver como o app deixou. */
    private boolean replaceLast(String text) {
        if (lastNode == null || lastResult == null || !lastNode.refresh() || !textOf(lastNode).equals(lastResult)
                || !setText(lastNode, text)) {
            say("O texto mudou depois do ditado; não mexi.");
            return false;
        }
        return true;
    }

    private void undo() {
        hideUndo();
        if (replaceLast(lastBefore)) { lastResult = null; say("Desfeito"); }
    }

    private void useRaw() {
        hideUndo();
        String raw = Groq.join(lastBefore, lastRaw);
        if (replaceLast(raw)) lastResult = raw;
    }

    private final Runnable expireUndo = new Runnable() { public void run() { hideUndo(); } };

    /** Botãozinho ↩ ao lado do microfone por alguns segundos. */
    private void showUndo() {
        hideUndo();
        if (!shown || lastResult == null) return;
        undoButton = new TextView(this);
        undoButton.setText("↩");
        undoButton.setTextColor(Color.WHITE);
        undoButton.setTextSize(22);
        undoButton.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0xDD333333);
        undoButton.setBackground(d);
        undoButton.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { undo(); } });
        int size = dp(44);
        WindowManager.LayoutParams at = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        at.gravity = Gravity.TOP | Gravity.LEFT;
        boolean right = lp.x > getResources().getDisplayMetrics().widthPixels / 2;
        at.x = right ? lp.x - size - dp(8) : lp.x + lp.width + dp(8);
        at.y = lp.y + (lp.height - size) / 2;
        wm.addView(undoButton, at);
        ui.postDelayed(expireUndo, 8000);
    }

    private void hideUndo() {
        ui.removeCallbacks(expireUndo);
        if (undoButton != null) { wm.removeView(undoButton); undoButton = null; }
    }

    private void buzz(long[] pattern) {
        if (!prefs().getBoolean("vibrate", true)) return;
        Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (v != null) v.vibrate(pattern, -1);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { refresh(); }
    @Override public void onInterrupt() { }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (shown) { clamp(); wm.updateViewLayout(button, lp); }
    }

    private void clamp() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        lp.x = Math.max(0, Math.min(lp.x, m.widthPixels - lp.width));
        lp.y = Math.max(0, Math.min(lp.y, m.heightPixels - lp.height));
    }

    /** O botão aparece só com o teclado aberto (ou enquanto grava/processa). */
    private void refresh() {
        if (button == null) return;
        boolean want = state != IDLE;
        for (AccessibilityWindowInfo w : getWindows())
            if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) want = true;
        if (want && !shown) { clamp(); wm.addView(button, lp); shown = true; }
        else if (!want && shown) { hideUndo(); wm.removeView(button); shown = false; }
    }

    private void paint() {
        Look.paint(button, prefs(), state, mode());
    }

    /** Aplica na hora o que foi mudado nas configurações. */
    private final SharedPreferences.OnSharedPreferenceChangeListener look = new SharedPreferences.OnSharedPreferenceChangeListener() {
        public void onSharedPreferenceChanged(SharedPreferences p, String name) {
            if (button == null || "x".equals(name) || "y".equals(name)) return;
            lp.width = lp.height = dp(Look.sizeDp(p));
            paint();
            if (shown) { clamp(); wm.updateViewLayout(button, lp); }
        }
    };

    private void set(int s) { state = s; paint(); refresh(); }
    private void say(String m) { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); }

    private void start() {
        if (prefs().getString("key", "").length() == 0) { say("Abra o app Ditado e cole a chave da Groq"); return; }
        try {
            audio = new File(getCacheDir(), "ditado.m4a");
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(16000);
            recorder.setAudioEncodingBitRate(48000);
            recorder.setOutputFile(audio.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            recorder.getMaxAmplitude();
            started = SystemClock.elapsedRealtime();
            ui.postDelayed(limit, 5 * 60 * 1000);
            hideUndo();
            buzz(new long[]{0, 40});
            set(REC);
        } catch (Exception e) {
            release();
            say("Não consegui usar o microfone. Abra o app Ditado e permita o microfone.");
        }
    }

    private void release() {
        if (recorder != null) { recorder.release(); recorder = null; }
    }

    private int finish() {
        ui.removeCallbacks(limit);
        int peak = 0;
        try { peak = recorder.getMaxAmplitude(); recorder.stop(); } catch (Exception e) { peak = 0; }
        release();
        return peak;
    }

    private void cancel() { finish(); audio.delete(); set(IDLE); say("Gravação cancelada"); }

    private AccessibilityNodeInfo field() {
        AccessibilityNodeInfo n = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        return n != null && n.isEditable() && !n.isPassword() ? n : null;
    }

    /** Texto real do campo; ignora a dica ("Mensagem") mostrada quando está vazio. */
    private static String textOf(AccessibilityNodeInfo n) {
        try {
            if ((Boolean) AccessibilityNodeInfo.class.getMethod("isShowingHintText").invoke(n)) return "";
        } catch (Exception ignored) { }
        CharSequence t = n.getText();
        if (t == null) return "";
        String s = t.toString();
        try {
            Object hint = AccessibilityNodeInfo.class.getMethod("getHintText").invoke(n);
            if (hint != null && s.equals(hint.toString())) return "";
        } catch (Exception ignored) { }
        // WhatsApp nem sempre marca a dica: caixa vazia chega como o texto "Mensagem".
        String clean = s.replaceAll("[\\p{Cf}\\p{Z}\\s\u2026.]+", "");
        if (clean.equalsIgnoreCase("Mensagem") || clean.equalsIgnoreCase("Message")) return "";
        return s;
    }

    private void stop() {
        final long length = SystemClock.elapsedRealtime() - started;
        boolean tooShort = length < 700;
        int peak = finish();
        buzz(new long[]{0, 30, 80, 30});
        if (tooShort || peak < 300) { audio.delete(); set(IDLE); say("Não ouvi nada"); return; }
        final AccessibilityNodeInfo node = field();
        final String before = node == null ? "" : textOf(node);
        final String key = prefs().getString("key", "");
        final File file = audio;
        final String words = prefs().getString("words", "");
        final int style = mode();
        final String shortcuts = prefs().getString("shortcuts", "");
        set(BUSY);
        new Thread(new Runnable() { public void run() {
            String result = null, problem = null, heard = "";
            try {
                String spoken = Groq.transcribe(key, file, words);
                Usage.add(prefs(), length, Groq.remaining, Groq.limit);
                heard = spoken;
                String shortcut = Snippets.whole(shortcuts, spoken);
                if (spoken.length() == 0) problem = "Não ouvi nada";
                else if (shortcut != null) result = Groq.join(before, shortcut);
                else try { result = Snippets.inline(shortcuts, Groq.edit(key, before, spoken, words, style)); }
                catch (Exception e) {
                    result = Groq.join(before, Snippets.inline(shortcuts, spoken));
                    problem = "Revisão falhou (" + e.getMessage() + "). Escrevi sem revisar.";
                }
            } catch (Exception e) { problem = "Falhou: " + e.getMessage(); }
            file.delete();
            final String r = result, p = problem, raw = heard;
            ui.post(new Runnable() { public void run() {
                boolean wrote = r != null && write(node, before, r);
                if (r != null) History.add(prefs(), r.startsWith(before) ? r.substring(before.length()) : r);
                lastResult = null;
                if (wrote) { lastNode = node; lastBefore = before; lastRaw = raw; lastResult = r; }
                if (p != null) say(p);
                set(IDLE);
                if (wrote) showUndo();
            } });
        } }).start();
    }

    private boolean setText(AccessibilityNodeInfo node, String text) {
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) return false;
        Bundle s = new Bundle();
        s.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, text.length());
        s.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, text.length());
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, s);
        return true;
    }

    /** true quando escreveu no campo; senão deixa o texto na área de transferência. */
    private boolean write(AccessibilityNodeInfo node, String before, String text) {
        if (node != null && node.refresh() && textOf(node).equals(before) && setText(node, text)) return true;
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ditado", text));
        say("Texto copiado: toque no campo e cole");
        return false;
    }

    /** Toque grava/para; arrastar move; segurar cancela a gravação ou, parado, escolhe o modo. */
    private class Touch implements View.OnTouchListener {
        float downX, downY; int startX, startY; boolean moved, held;
        final Runnable hold = new Runnable() { public void run() {
            if (moved) return;
            if (state == REC) { held = true; cancel(); }
            else if (state == IDLE) { held = true; chooseMode(); }
        } };

        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY(); startX = lp.x; startY = lp.y;
                    moved = false; held = false;
                    ui.postDelayed(hold, 700);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dx) > dp(10) || Math.abs(dy) > dp(10)) moved = true;
                    if (moved && shown) { lp.x = startX + (int) dx; lp.y = startY + (int) dy; clamp(); wm.updateViewLayout(button, lp); }
                    return true;
                case MotionEvent.ACTION_UP:
                    ui.removeCallbacks(hold);
                    if (moved) prefs().edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                    else if (!held) { if (state == IDLE) start(); else if (state == REC) stop(); }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    ui.removeCallbacks(hold);
                    return true;
            }
            return false;
        }
    }

    @Override public void onDestroy() {
        prefs().unregisterOnSharedPreferenceChangeListener(look);
        if (state == REC) finish();
        hideUndo();
        if (shown) { wm.removeView(button); shown = false; }
        super.onDestroy();
    }
}
