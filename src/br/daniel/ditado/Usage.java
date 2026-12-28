package br.daniel.ditado;

import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Contador de ditados do dia, guardado neste aparelho. */
class Usage {
    static final int FREE_PER_DAY = 100, FREE_SECONDS = 7200;

    static String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }

    static boolean isToday(SharedPreferences p) { return today().equals(p.getString("u_day", "")); }

    static int count(SharedPreferences p) { return isToday(p) ? p.getInt("u_count", 0) : 0; }

    static int seconds(SharedPreferences p) { return isToday(p) ? p.getInt("u_secs", 0) : 0; }

    static synchronized void add(SharedPreferences p, long millis, String remaining, String limit) {
        int count = count(p) + 1;
        int secs = seconds(p) + (int) Math.ceil(millis / 1000.0);
        p.edit().putString("u_day", today()).putInt("u_count", count).putInt("u_secs", secs)
            .putString("u_remaining", remaining == null ? "" : remaining)
            .putString("u_limit", limit == null ? "" : limit).apply();
    }
}
