package es.ivan.hop;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;

/** Busca la última versión en la rama descargas del repositorio y la instala. Android comprueba que la firma sea la misma y te pide confirmarlo. */
final class Actualizar {
    private Actualizar() { }

    private static final String DE = "https://raw.githubusercontent.com/igarciaoliva26/hop/descargas/";

    /** {versión, notas, dirección del .apk, huella}, o null si no hay ninguna subida. */
    static String[] mirar() throws IOException, JSONException {
        try { return leer(Red.pedir(DE + "version.json", null, "User-Agent", "Hop")); }
        catch (IOException e) { if ("404".equals(e.getMessage())) return null; throw e; }
    }

    static String[] leer(String json) throws JSONException {
        JSONObject r = new JSONObject(json);
        String v = r.getString("version"), h = r.getString("sha256");
        if (!v.matches("\\d+(\\.\\d+)+") || !h.matches("[0-9a-f]{64}")) throw new JSONException("versión rara");
        return new String[] { v, r.optString("notas"), DE + "Hop-" + v + ".apk", h };
    }

    static boolean nueva(String a, String b) {
        String[] x = a.replaceAll("[^0-9.]", "").split("\\."), y = b.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && x[i].length() > 0 ? Integer.parseInt(x[i]) : 0, q = i < y.length && y[i].length() > 0 ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    static void instalar(Context c, String url, String huella) throws IOException {
        java.security.MessageDigest d;
        try { d = java.security.MessageDigest.getInstance("SHA-256"); } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        int id = pi.createSession(p);
        PackageInstaller.Session s = pi.openSession(id);
        boolean bien = false;
        try {
            HttpURLConnection h = Red.abrir(url, null, "User-Agent", "Hop");
            try {
                InputStream e = h.getInputStream();
                OutputStream o = s.openWrite("hop.apk", 0, -1);
                try { byte[] b = new byte[65536]; int n; while ((n = e.read(b)) > 0) { o.write(b, 0, n); d.update(b, 0, n); } s.fsync(o); } finally { o.close(); e.close(); }
            } finally { h.disconnect(); }
            StringBuilder x = new StringBuilder();
            for (byte k : d.digest()) x.append(String.format("%02x", k));
            if (!huella.contentEquals(x)) throw new IOException("ha llegado incompleta");
            // 1 << 25 es FLAG_MUTABLE: Android tiene que añadir la respuesta
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, Instalado.class), PendingIntent.FLAG_UPDATE_CURRENT | 1 << 25).getIntentSender());
            bien = true;
        } finally { if (!bien) s.abandon(); s.close(); }
    }
}
