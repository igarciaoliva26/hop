package es.ivan.hop;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Lo que contesta Android al instalar una versión nueva: primero pide tu confirmación. No la puede llamar otra app. */
public final class Instalado extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        int e = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (e == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent p = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (p != null) c.startActivity(p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (e == PackageInstaller.STATUS_FAILURE_CONFLICT || e == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) Toast.makeText(c, "Esa versión no lleva la misma firma, así que no se ha instalado", Toast.LENGTH_LONG).show();
        else if (e != PackageInstaller.STATUS_SUCCESS && e != PackageInstaller.STATUS_FAILURE_ABORTED) Toast.makeText(c, "No se ha podido instalar", Toast.LENGTH_LONG).show();
    }
}
