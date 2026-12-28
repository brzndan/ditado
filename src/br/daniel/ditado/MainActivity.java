package br.daniel.ditado;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.ViewGroup;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        text(box, "Versão " + Updater.versionName(this));
        button(box, "Procurar atualização", new View.OnClickListener() { public void onClick(View v) {
            Updater.check(MainActivity.this, true);
        } });
        text(box, "1. Cole a chave da Groq (console.groq.com > API Keys) e salve.");
        final EditText key = new EditText(this);
        key.setHint("gsk_...");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(getSharedPreferences("cfg", MODE_PRIVATE).getString("key", ""));
        box.addView(key);
        button(box, "Salvar chave", new View.OnClickListener() { public void onClick(View v) {
            getSharedPreferences("cfg", MODE_PRIVATE).edit().putString("key", key.getText().toString().trim()).apply();
            Toast.makeText(MainActivity.this, "Chave salva", Toast.LENGTH_SHORT).show();
        } });
        text(box, "Meu dicionário: nomes e termos que saem errados, um por linha.");
        final EditText words = new EditText(this);
        words.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        words.setMinLines(4);
        words.setText(getSharedPreferences("cfg", MODE_PRIVATE).getString("words", ""));
        box.addView(words);
        button(box, "Salvar dicionário", new View.OnClickListener() { public void onClick(View v) {
            getSharedPreferences("cfg", MODE_PRIVATE).edit().putString("words", words.getText().toString()).apply();
            Toast.makeText(MainActivity.this, "Dicionário salvo", Toast.LENGTH_SHORT).show();
        } });
        text(box, "2. Permita o microfone.");
        button(box, "Permitir microfone", new View.OnClickListener() { public void onClick(View v) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        } });
        text(box, "3. Em Acessibilidade > Aplicativos instalados, ative \"Ditado\". Se o Android bloquear: Configurações > Apps > Ditado > ⋮ > Permitir configurações restritas.");
        button(box, "Abrir Acessibilidade", new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } });
        text(box, "Uso: abra o teclado e toque no 🎤. Toque de novo para terminar. Gravando, segure para cancelar. Parado, segure para escolher o modo. Arraste para mover.");

        appearance(box);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(box);
        setContentView(scroll);
    }

    private TextView preview;

    private void appearance(LinearLayout box) {
        final SharedPreferences p = getSharedPreferences("cfg", MODE_PRIVATE);
        text(box, "Aparência do botão (muda na hora)");
        preview = new TextView(this);
        box.addView(preview, new LinearLayout.LayoutParams(1, 1));
        show(p);
        slider(box, p, "size", "Tamanho", Look.MIN_SIZE, Look.MAX_SIZE, Look.sizeDp(p));
        slider(box, p, "alpha", "Opacidade (%)", Look.MIN_ALPHA, 100, p.getInt("alpha", 90));
        choice(box, p, "color", "Cor", Look.COLOR_NAMES);
        choice(box, p, "shape", "Formato", Look.SHAPE_NAMES);
        choice(box, p, "icon", "Ícone", Look.ICONS);
    }

    private void show(SharedPreferences p) {
        int px = Math.round(Look.sizeDp(p) * getResources().getDisplayMetrics().density);
        ViewGroup.LayoutParams size = preview.getLayoutParams();
        size.width = size.height = px;
        preview.setLayoutParams(size);
        Look.paint(preview, p, Look.IDLE, 0);
    }

    private void slider(LinearLayout box, final SharedPreferences p, final String name, String label, final int min, int max, int now) {
        text(box, label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(0, now - min));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int value, boolean user) {
                if (!user) return;
                p.edit().putInt(name, min + value).apply();
                show(p);
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(bar);
    }

    private void choice(LinearLayout box, final SharedPreferences p, final String name, String label, String[] options) {
        text(box, label);
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> list = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, options);
        list.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(list);
        spinner.setSelection(Look.pick(p, name, options.length));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int which, long id) {
                p.edit().putInt(name, which).apply();
                show(p);
            }
            public void onNothingSelected(AdapterView<?> a) { }
        });
        box.addView(spinner);
    }

    @Override protected void onResume() {
        super.onResume();
        Updater.check(this, false);
    }

    private void text(LinearLayout box, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setPadding(0, 24, 0, 8);
        box.addView(t);
    }

    private void button(LinearLayout box, String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setOnClickListener(l);
        box.addView(b);
    }
}
