package br.daniel.ditado;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

public class MainActivity extends Activity {
    private static final int BACK = 0xFFF1F3F8, CARD = 0xFFFFFFFF, INK = 0xFF1B1F2A, SOFT = 0xFF6B7280,
            ACCENT = 0xFF1565C0, PALE = 0xFFE7EEF9, OK = 0xFF2E7D32, BAD = 0xFFC62828;

    private TextView preview, usageBig, usageDetail, micState, accessState, keyState;
    private ProgressBar usageBar;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = column();
        page.setPadding(dp(16), dp(8), dp(16), dp(24));

        TextView title = label(page, "🎤 Ditado", 28, INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(4), dp(12), 0, 0);
        label(page, "Versão " + Updater.versionName(this), 13, SOFT).setPadding(dp(4), 0, 0, dp(4));

        usageCard(card(page, "Uso de hoje"));
        appearanceCard(card(page, "Aparência do botão"));
        dictionaryCard(card(page, "Meu dicionário"));
        modesCard(card(page, "Modos de escrita"));
        shortcutsCard(card(page, "Atalhos"));
        extrasCard(card(page, "Histórico e vibração"));
        setupCard(card(page, "Configuração"));
        helpCard(card(page, "Como usar"));

        label(card(page, "Atualização bloqueada?"), Updater.HELP, 13, SOFT);

        button(page, "Procurar atualização", false, new View.OnClickListener() { public void onClick(View v) {
            Updater.check(MainActivity.this, true);
        } });

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BACK);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        getWindow().setStatusBarColor(ACCENT);
        setContentView(scroll);
    }

    private SharedPreferences prefs() { return getSharedPreferences("cfg", MODE_PRIVATE); }

    /** Fechar a tela com a pergunta aberta não dispara o "dispensar"; sem isto a procura ficava muda. */
    @Override protected void onDestroy() {
        Updater.closed();
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        if (Updater.blocked) { Updater.blocked = false; blockedHelp(); }
        else Updater.check(this, false);
    }

    private void blockedHelp() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("O celular bloqueou a atualização")
            .setMessage(Updater.HELP)
            .setPositiveButton("Abrir Configurações", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                }
            })
            .setNegativeButton("Fechar", null)
            .show();
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) { refresh(); }

    private void usageCard(LinearLayout box) {
        usageBig = label(box, "", 26, ACCENT);
        usageBig.setTypeface(Typeface.DEFAULT_BOLD);
        usageBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        usageBar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        box.addView(usageBar, wide());
        usageDetail = label(box, "", 13, SOFT);
    }

    private void appearanceCard(LinearLayout box) {
        final SharedPreferences p = prefs();
        FrameLayout stage = new FrameLayout(this);
        stage.setBackground(round(PALE, 12));
        preview = new TextView(this);
        stage.addView(preview, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
        box.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)));
        show();
        slider(box, p, "size", "Tamanho", Look.MIN_SIZE, Look.MAX_SIZE, Look.sizeDp(p));
        slider(box, p, "alpha", "Opacidade", Look.MIN_ALPHA, 100, p.getInt("alpha", 90));
        chips(box, p, "color", "Cor", Look.COLOR_NAMES, Look.COLORS);
        chips(box, p, "shape", "Formato", new String[]{"●", "▢", "■"}, null);
        chips(box, p, "icon", "Ícone", Look.ICONS, null);
    }

    private void dictionaryCard(LinearLayout box) {
        label(box, "Nomes e termos que saem errados, um por linha.", 13, SOFT);
        final EditText words = new EditText(this);
        words.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        words.setMinLines(4);
        words.setGravity(Gravity.TOP);
        words.setTextSize(16);
        words.setText(prefs().getString("words", ""));
        box.addView(words, wide());
        button(box, "Salvar dicionário", true, new View.OnClickListener() { public void onClick(View v) {
            prefs().edit().putString("words", words.getText().toString()).apply();
            toast("Dicionário salvo");
        } });
    }

    private void modesCard(LinearLayout box) {
        String[] about = {"Como você fala, só com pontuação.", "Corrige o português e tira gírias.",
                "Pomposo, para fazer graça.", "Adolescente rica e afetada.", "Bah, tchê!", "Curto e claro, sem rodeios.",
                "Você fala em português, sai em inglês.", "Você fala em português, sai em espanhol."};
        for (int i = 0; i < Groq.MODE_NAMES.length; i++) {
            TextView name = label(box, Groq.MODE_NAMES[i], 15, INK);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setPadding(0, dp(6), 0, 0);
            label(box, about[i], 13, SOFT).setPadding(0, 0, 0, 0);
        }
        label(box, "Para trocar: segure o botão parado. Ele volta ao Normal quando o celular reinicia.", 13, ACCENT);
    }

    private void shortcutsCard(LinearLayout box) {
        label(box, "Um por linha, assim: meu endereço = Rua Exemplo, 100\nDite só a frase, ou \"atalho meu endereço\" no meio de uma mensagem.", 13, SOFT);
        final EditText list = new EditText(this);
        list.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        list.setMinLines(3);
        list.setGravity(Gravity.TOP);
        list.setTextSize(16);
        list.setText(prefs().getString("shortcuts", ""));
        box.addView(list, wide());
        button(box, "Salvar atalhos", true, new View.OnClickListener() { public void onClick(View v) {
            prefs().edit().putString("shortcuts", list.getText().toString()).apply();
            toast("Atalhos salvos");
        } });
    }

    private void extrasCard(LinearLayout box) {
        Switch vibrate = new Switch(this);
        vibrate.setText("Vibrar ao começar e parar");
        vibrate.setTextSize(15);
        vibrate.setTextColor(INK);
        vibrate.setChecked(prefs().getBoolean("vibrate", true));
        vibrate.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { prefs().edit().putBoolean("vibrate", on).apply(); }
        });
        box.addView(vibrate, wide());
        button(box, "Ver últimos ditados", false, new View.OnClickListener() { public void onClick(View v) {
            History.show(MainActivity.this, prefs(), 0);
        } });
        label(box, "Os 10 últimos ficam só neste aparelho.", 13, SOFT);
    }

    private void setupCard(LinearLayout box) {
        keyState = label(box, "", 15, INK);
        final EditText key = new EditText(this);
        key.setHint("Chave da Groq (gsk_...)");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setTextSize(16);
        key.setText(prefs().getString("key", ""));
        box.addView(key, wide());
        label(box, "Crie em console.groq.com > API Keys.", 13, SOFT);
        button(box, "Salvar chave", false, new View.OnClickListener() { public void onClick(View v) {
            prefs().edit().putString("key", key.getText().toString().trim()).apply();
            toast("Chave salva");
            refresh();
        } });
        micState = label(box, "", 15, INK);
        button(box, "Permitir microfone", false, new View.OnClickListener() { public void onClick(View v) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        } });
        accessState = label(box, "", 15, INK);
        label(box, "Acessibilidade > Aplicativos instalados > Ditado. Se o Android bloquear: Configurações > Apps > Ditado > ⋮ > Permitir configurações restritas.", 13, SOFT);
        button(box, "Abrir Acessibilidade", false, new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } });
    }

    private void helpCard(LinearLayout box) {
        label(box, "• Abra o teclado e toque no botão; toque de novo para terminar.\n• Gravando, segure para cancelar.\n"
                + "• Parado, segure para abrir o menu: modos, desfazer, texto sem revisão e histórico.\n• Depois de ditar, toque em ↩ para desfazer.\n• Arraste para mover.\n"
                + "• Comandos falados: \"apaga a última frase\", \"nova linha\", \"troca X por Y\", \"apaga tudo\".", 14, INK);
    }

    private void refresh() {
        SharedPreferences p = prefs();
        int count = Usage.count(p), secs = Usage.seconds(p);
        usageBig.setText(count + (count == 1 ? " ditado" : " ditados"));
        usageBar.setMax(Usage.FREE_PER_DAY);
        usageBar.setProgress(Math.min(count, Usage.FREE_PER_DAY));
        String text = "de cerca de " + Usage.FREE_PER_DAY + " por dia no plano grátis\n"
                + (secs / 60) + " min " + (secs % 60) + " s de áudio (limite: " + (Usage.FREE_SECONDS / 60) + " min)";
        String left = p.getString("u_remaining", ""), max = p.getString("u_limit", "");
        if (Usage.isToday(p) && left.length() > 0 && max.length() > 0)
            text += "\nSaldo informado pela Groq no último ditado: " + left + " de " + max + " pedidos";
        usageDetail.setText(text + "\nContagem só deste aparelho, a partir desta versão.");
        status(keyState, "Chave da Groq", p.getString("key", "").length() > 0);
        status(micState, "Microfone", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED);
        String on = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        status(accessState, "Acessibilidade", on != null && on.contains(getPackageName() + "/"));
    }

    private void status(TextView t, String name, boolean ok) {
        t.setText((ok ? "✓ " : "✗ ") + name + (ok ? ": pronto" : ": falta"));
        t.setTextColor(ok ? OK : BAD);
    }

    private void show() {
        SharedPreferences p = prefs();
        ViewGroup.LayoutParams size = preview.getLayoutParams();
        size.width = size.height = dp(Look.sizeDp(p));
        preview.setLayoutParams(size);
        Look.paint(preview, p, Look.IDLE, 0);
    }

    private void slider(LinearLayout box, final SharedPreferences p, final String name, String text, final int min, int max, int now) {
        label(box, text, 14, INK);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(0, now - min));
        bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(ACCENT));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int value, boolean user) {
                if (!user) return;
                p.edit().putInt(name, min + value).apply();
                show();
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(bar, wide());
    }

    /** Fileira de opções para tocar; com cores, cada opção é uma bolinha. */
    private void chips(LinearLayout box, final SharedPreferences p, final String name, String text,
                       final String[] options, final int[] colors) {
        label(box, text, 14, INK);
        LinearLayout row = new LinearLayout(this);
        final TextView[] all = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            final int which = i;
            all[i] = new TextView(this);
            all[i].setGravity(Gravity.CENTER);
            all[i].setTextSize(18);
            all[i].setTextColor(INK);
            if (colors == null) all[i].setText(options[i]);
            all[i].setContentDescription(options[i]);
            all[i].setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                p.edit().putInt(name, which).apply();
                mark(all, colors, which);
                show();
            } });
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(42), dp(42));
            size.setMargins(0, 0, dp(8), 0);
            row.addView(all[i], size);
        }
        mark(all, colors, Look.pick(p, name, options.length));
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.addView(row);
        box.addView(scroll, wide());
    }

    private void mark(TextView[] all, int[] colors, int chosen) {
        for (int i = 0; i < all.length; i++) {
            GradientDrawable d = round(colors == null ? (i == chosen ? PALE : BACK) : colors[i], colors == null ? 10 : 21);
            if (i == chosen) d.setStroke(dp(3), ACCENT);
            else if (colors != null && colors[i] == Color.WHITE) d.setStroke(dp(1), SOFT);
            all[i].setBackground(d);
            if (colors != null) {
                all[i].setText(i == chosen ? "✓" : "");
                all[i].setTextColor(colors[i] == Color.WHITE ? Color.BLACK : Color.WHITE);
            }
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout card(LinearLayout page, String title) {
        LinearLayout c = column();
        c.setBackground(round(CARD, 18));
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        c.setElevation(dp(1));
        LinearLayout.LayoutParams at = wide();
        at.setMargins(0, dp(12), 0, 0);
        page.addView(c, at);
        TextView t = label(c, title.toUpperCase(), 13, ACCENT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, dp(8));
        return c;
    }

    private TextView label(LinearLayout box, String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(6), 0, dp(4));
        box.addView(t);
        return t;
    }

    private void button(LinearLayout box, String s, boolean strong, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(strong ? Color.WHITE : ACCENT);
        b.setBackground(round(strong ? ACCENT : PALE, 24));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        at.setMargins(0, dp(10), 0, 0);
        box.addView(b, at);
    }
}
