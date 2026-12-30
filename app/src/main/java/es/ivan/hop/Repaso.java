package es.ivan.hop;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/** Unas cuantas veces al día, solo con wifi y aunque no abras la app: portadas, datos y subtítulos, para tenerlo todo sin conexión. */
public final class Repaso extends JobService {
    static void programar(Context c) {
        JobScheduler s = (JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE);
        for (JobInfo j : s.getAllPendingJobs()) if (j.getId() == 1) return;
        s.schedule(new JobInfo.Builder(1, new ComponentName(c, Repaso.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setPeriodic(6 * 3600000L).setPersisted(true).build());
    }

    static boolean wifi(Context c) {
        ConnectivityManager m = (ConnectivityManager) c.getSystemService(CONNECTIVITY_SERVICE);
        Network n = m.getActiveNetwork();
        NetworkCapabilities k = n == null ? null : m.getNetworkCapabilities(n);
        return k != null && k.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }

    private Thread hilo;

    @Override public boolean onStartJob(final JobParameters p) {
        hilo = new Thread() { @Override public void run() {
            try {
                Datos d = Datos.de(Repaso.this);
                Catalogo k = new Catalogo(Repaso.this);
                Fuentes f = new Fuentes(Repaso.this);
                k.actualizar(d.foto());
                Subtitulos.repasar(getApplicationContext(), d, f);
                k.temporadas(d.foto(), null);
                Subtitulos.comprobar(getApplicationContext(), d, f);
                Widget.actualizar(Repaso.this);
            } finally { jobFinished(p, false); }
        } };
        hilo.start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { if (hilo != null) hilo.interrupt(); return true; } // se ha ido el wifi: seguirá cuando vuelva
}
