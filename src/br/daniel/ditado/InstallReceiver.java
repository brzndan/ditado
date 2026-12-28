package br.daniel.ditado;

import android.content.*;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Recebe o andamento da instalação e mostra a confirmação do Android. */
public class InstallReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            String why = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Updater.prefs(c).edit().putString("up_reason", why == null ? "" : why).apply();
            Toast.makeText(c, "Não foi possível atualizar", Toast.LENGTH_LONG).show();
            // Volta para a tela do app, que mostra o motivo e como resolver.
            c.startActivity(new Intent(c, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        }
    }
}
