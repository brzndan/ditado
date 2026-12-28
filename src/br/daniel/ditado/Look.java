package br.daniel.ditado;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** Aparência do botão, usada pelo serviço e pela prévia das configurações. */
class Look {
    static final String[] COLOR_NAMES = {"Azul", "Verde", "Roxo", "Laranja", "Rosa", "Preto", "Cinza", "Branco"};
    static final int[] COLORS = {0xFF1565C0, 0xFF2E7D32, 0xFF6A1B9A, 0xFFEF6C00, 0xFFC2185B, 0xFF111111, 0xFF546E7A, 0xFFFFFFFF};
    static final String[] SHAPE_NAMES = {"Círculo", "Quadrado arredondado", "Quadrado"};
    static final String[] ICONS = {"🎤", "🎙️", "💬", "✏️", "🗣️", "D"};
    static final int MIN_SIZE = 32, MAX_SIZE = 72, MIN_ALPHA = 25;
    static final int IDLE = 0, REC = 1, BUSY = 2;

    static int pick(SharedPreferences p, String name, int length) {
        int v = p.getInt(name, 0);
        return v >= 0 && v < length ? v : 0;
    }

    static int sizeDp(SharedPreferences p) { return Math.max(MIN_SIZE, Math.min(MAX_SIZE, p.getInt("size", 56))); }

    static void paint(TextView v, SharedPreferences p, int state, int mode) {
        float density = v.getResources().getDisplayMetrics().density;
        int size = sizeDp(p);
        int color = state == REC ? 0xFFD32F2F : state == BUSY ? 0xFF757575 : COLORS[pick(p, "color", COLORS.length)];
        GradientDrawable d = new GradientDrawable();
        int shape = pick(p, "shape", SHAPE_NAMES.length);
        d.setShape(shape == 0 ? GradientDrawable.OVAL : GradientDrawable.RECTANGLE);
        if (shape == 1) d.setCornerRadius(size * density / 4);
        d.setColor(color);
        v.setBackground(d);
        String text = state == REC ? "■" : state == BUSY ? "…" : ICONS[pick(p, "icon", ICONS.length)]
                + (Groq.MODE_TAGS[mode].length() > 0 ? "\n" + Groq.MODE_TAGS[mode] : "");
        v.setText(text);
        v.setTextColor(color == 0xFFFFFFFF ? Color.BLACK : Color.WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size * (text.indexOf('\n') >= 0 ? 0.28f : 0.42f));
        v.setGravity(Gravity.CENTER);
        v.setIncludeFontPadding(false);
        // Gravando ou processando fica sempre bem visível.
        v.setAlpha(state == IDLE ? Math.max(MIN_ALPHA, Math.min(100, p.getInt("alpha", 90))) / 100f : 1f);
    }
}
