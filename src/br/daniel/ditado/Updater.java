package br.daniel.ditado;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.widget.Toast;
import java.io.*;
import java.net.*;
import org.json.JSONObject;

/** Procura versão nova no GitHub e instala por cima (o Android exige a mesma assinatura). */
class Updater {
    static final String INFO = "https://raw.githubusercontent.com/brzndan/ditado/main/version.json";
    static final String DOWNLOADS = "https://raw.githubusercontent.com/brzndan/ditado/main/dist/";
    private static boolean asking, downloading;
    static final String HELP =
        "1. Configurações > Segurança e privacidade > Bloqueador automático: desligue.\n"
      + "2. Volte ao Ditado e toque em Atualizar.\n"
      + "3. Depois de instalar, ligue o bloqueador de novo.\n\n"
      + "Desligado, o celular aceita apps de fora da loja: faça só a atualização e religue. Não desinstale o Ditado, "
      + "para não perder a chave e o dicionário.";

    static void closed() { asking = false; }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("cfg", Context.MODE_PRIVATE); }

    private static void failed(final Activity a, final String url, final int code) {
        asking = true;
        boolean sure = prefs(a).getString("up_reason", "").contains("Self update");
        new AlertDialog.Builder(a)
            .setTitle("Não foi possível atualizar")
            .setMessage((sure ? "Seu celular bloqueou a instalação (Bloqueador automático da Samsung)."
                    : "A instalação não terminou. O motivo mais comum é o Bloqueador automático da Samsung.") + "\n\n" + HELP)
            .setPositiveButton("Já desbloqueei, tentar de novo", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { install(a, url, code); }
            })
            .setNeutralButton("Abrir Configurações", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    a.startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
                }
            })
            .setNegativeButton("Fechar", null)
            .setOnDismissListener(new DialogInterface.OnDismissListener() {
                public void onDismiss(DialogInterface d) { asking = false; }
            })
            .show();
    }

    static String versionName(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }

    private static int versionCode(Context c) throws Exception {
        return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setUseCaches(false);
        if (c.getResponseCode() != 200) throw new IOException("erro " + c.getResponseCode());
        return c;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    }

    private static void toast(final Activity a, final String m) {
        a.runOnUiThread(new Runnable() { public void run() { Toast.makeText(a, m, Toast.LENGTH_LONG).show(); } });
    }

    static void check(final Activity a, final boolean manual) {
        if (downloading) { if (manual) toast(a, "Ainda baixando a atualização..."); return; }
        if (manual) asking = false;
        else if (asking) return;
        new Thread(new Runnable() { public void run() {
            try {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                InputStream in = open(INFO).getInputStream();
                try { copy(in, body); } finally { in.close(); }
                final JSONObject v = new JSONObject(body.toString("UTF-8"));
                if (v.getInt("versionCode") <= versionCode(a)) {
                    if (manual) toast(a, "Você já está na versão mais nova");
                    return;
                }
                final String url = v.getString("url"), name = v.getString("versionName"), notes = v.optString("notes");
                if (!url.startsWith(DOWNLOADS)) throw new IOException("endereço inesperado");
                final int code = v.getInt("versionCode");
                a.runOnUiThread(new Runnable() { public void run() {
                    if (a.isFinishing() || asking) return;
                    // Já tentou esta versão e ela não entrou: explica em vez de oferecer de novo.
                    if (prefs(a).getInt("up_tried", 0) == code) {
                        // Sem recusa do Android e há pouco tempo: ainda está instalando, não é erro nem hora de oferecer.
                        if (prefs(a).getString("up_reason", "").length() == 0
                                && System.currentTimeMillis() - prefs(a).getLong("up_time", 0) < 60000) {
                            toast(a, "Instalando a atualização, aguarde...");
                        } else failed(a, url, code);
                        return;
                    }
                    asking = true;
                    new AlertDialog.Builder(a)
                        .setTitle("Atualização " + name + " disponível")
                        .setMessage(notes)
                        .setPositiveButton("Atualizar", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { install(a, url, code); }
                        })
                        .setNegativeButton("Depois", null)
                        .setOnDismissListener(new DialogInterface.OnDismissListener() {
                            public void onDismiss(DialogInterface d) { asking = false; }
                        })
                        .show();
                } });
            } catch (Exception e) {
                if (manual) toast(a, "Não consegui procurar atualização: " + e.getMessage());
            }
        } }).start();
    }

    /** canRequestPackageInstalls() é do Android 8, mais novo que o SDK usado para compilar. */
    private static boolean mayInstall(Context c) {
        try { return (Boolean) android.content.pm.PackageManager.class.getMethod("canRequestPackageInstalls").invoke(c.getPackageManager()); }
        catch (Exception e) { return true; }
    }

    private static void install(final Activity a, final String url, final int code) {
        if (!mayInstall(a)) {
            toast(a, "Permita que o Ditado instale atualizações e volte para cá");
            a.startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + a.getPackageName())));
            return;
        }
        downloading = true;
        toast(a, "Baixando...");
        final Context app = a.getApplicationContext();
        new Thread(new Runnable() { public void run() {
            PackageInstaller.Session session = null;
            try {
                PackageInstaller installer = app.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(app.getPackageName());
                int id = installer.createSession(params);
                session = installer.openSession(id);
                InputStream in = open(url).getInputStream();
                OutputStream out = session.openWrite("Ditado.apk", 0, -1);
                try { copy(in, out); session.fsync(out); } finally { out.close(); in.close(); }
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* FLAG_MUTABLE */ : 0);
                PendingIntent done = PendingIntent.getBroadcast(app, id, new Intent(app, InstallReceiver.class), flags);
                prefs(app).edit().putInt("up_tried", code)
                        .putLong("up_time", System.currentTimeMillis()).remove("up_reason").commit();
                session.commit(done.getIntentSender());
                session.close();
            } catch (Exception e) {
                if (session != null) session.abandon();
                toast(a, "Falha na atualização: " + e.getMessage());
            }
            downloading = false;
        } }).start();
    }
}
