package br.daniel.ditado;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.widget.Toast;
import java.util.ArrayList;
import org.json.JSONArray;

/** Últimos ditados, guardados só neste aparelho. */
class History {
    static final int MAX = 10;

    static ArrayList<String> list(SharedPreferences p) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(p.getString("history", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (Exception ignored) { }
        return out;
    }

    static void add(SharedPreferences p, String text) {
        if (text.trim().length() == 0) return;
        ArrayList<String> all = list(p);
        all.add(0, text.trim());
        while (all.size() > MAX) all.remove(all.size() - 1);
        p.edit().putString("history", new JSONArray(all).toString()).apply();
    }

    /** Lista para tocar e copiar. overlay = aberta por cima de outro app. */
    static void show(final Context c, final SharedPreferences p, int overlayType) {
        final ArrayList<String> all = list(p);
        AlertDialog.Builder b = new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Últimos ditados (toque para copiar)")
                .setNegativeButton("Fechar", null);
        if (all.isEmpty()) b.setMessage("Nenhum ditado ainda.");
        else {
            b.setItems(all.toArray(new String[0]), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE))
                            .setPrimaryClip(ClipData.newPlainText("ditado", all.get(which)));
                    Toast.makeText(c, "Copiado", Toast.LENGTH_SHORT).show();
                }
            });
            b.setNeutralButton("Apagar histórico", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) { p.edit().remove("history").apply(); }
            });
        }
        AlertDialog dialog = b.create();
        if (overlayType != 0) dialog.getWindow().setType(overlayType);
        dialog.show();
    }
}
