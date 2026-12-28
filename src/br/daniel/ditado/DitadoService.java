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
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Modo do ditado")
            .setSingleChoiceItems(Groq.MODE_NAMES, mode(), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    prefs().edit().putInt("mode", which).apply();
                    d.dismiss();
                    paint();
                }
            })
            .setNeutralButton("Configurações", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    startActivity(new Intent(DitadoService.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            }).create();
        dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        dialog.show();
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
        else if (!want && shown) { wm.removeView(button); shown = false; }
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
        if (tooShort || peak < 300) { audio.delete(); set(IDLE); say("Não ouvi nada"); return; }
        final AccessibilityNodeInfo node = field();
        final String before = node == null ? "" : textOf(node);
        final String key = prefs().getString("key", "");
        final File file = audio;
        final String words = prefs().getString("words", "");
        final int style = mode();
        set(BUSY);
        new Thread(new Runnable() { public void run() {
            String result = null, problem = null;
            try {
                String spoken = Groq.transcribe(key, file, words);
                Usage.add(prefs(), length, Groq.remaining, Groq.limit);
                if (spoken.length() == 0) problem = "Não ouvi nada";
                else try { result = Groq.edit(key, before, spoken, words, style); }
                catch (Exception e) {
                    result = Groq.join(before, spoken);
                    problem = "Revisão falhou (" + e.getMessage() + "). Escrevi sem revisar.";
                }
            } catch (Exception e) { problem = "Falhou: " + e.getMessage(); }
            file.delete();
            final String r = result, p = problem;
            ui.post(new Runnable() { public void run() {
                if (r != null) write(node, before, r);
                if (p != null) say(p);
                set(IDLE);
            } });
        } }).start();
    }

    private void write(AccessibilityNodeInfo node, String before, String text) {
        if (node != null && node.refresh() && textOf(node).equals(before)) {
            Bundle b = new Bundle();
            b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) {
                Bundle s = new Bundle();
                s.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, text.length());
                s.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, text.length());
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, s);
                return;
            }
        }
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ditado", text));
        say("Texto copiado: toque no campo e cole");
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
        if (shown) { wm.removeView(button); shown = false; }
        super.onDestroy();
    }
}
