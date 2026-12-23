package es.ivan.hop;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import org.json.JSONException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Carpetas que has elegido tú: de dónde se lee cada categoría y dónde se dejan las copias. */
final class Fuentes {
    static final String MIHON = "mihon", COPIAS = "copias";
    static final String[] VIDEO = { "serie", "anime", "peli" };
    private static final int GUARDADAS = 7;

    private final Context ctx;
    private final ContentResolver cr;
    private final SharedPreferences ajustes;
    private final Datos datos;

    Fuentes(Context c) {
        ctx = c.getApplicationContext();
        cr = ctx.getContentResolver();
        ajustes = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
        datos = Datos.de(ctx);
    }

    /** Android recuerda el permiso de la carpeta aunque reinicies o actualices el sistema. */
    void elegir(String cual, Uri carpeta) {
        cr.takePersistableUriPermission(carpeta, Intent.FLAG_GRANT_READ_URI_PERMISSION
                | (cual.equals(COPIAS) ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0));
        ajustes.edit().putString(cual, carpeta.toString()).remove(cual + "_leido").remove(cual + "_error").remove(cual + "_fecha").apply();
    }

    /** La carpeta de vídeos se usa como ruta, porque los vídeos se leen del índice de Android. Null si no se ha elegido. */
    static String ruta(Context c, String cual) { return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getString(cual + "_ruta", null); }

    /** "primary:Movies/Anime" es la memoria del móvil; cualquier otra cosa no sirve. */
    boolean elegirVideo(String cual, Uri carpeta) {
        String id = DocumentsContract.getTreeDocumentId(carpeta);
        if (!id.startsWith("primary:")) return false;
        cr.takePersistableUriPermission(carpeta, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); // para buscar subtítulos y poner los que elijas
        ajustes.edit().putString(cual + "_ruta", "/storage/emulated/0/" + id.substring(8) + "/").putString(cual, carpeta.toString()).apply();
        return true;
    }

    private static final String RAIZ = "/storage/emulated/0/", MIO = ".hop.";

    /**
     * El mejor subtítulo para este vídeo, en su carpeta o en una de subtítulos que haya dentro, o null.
     * Manda el que hayas puesto tú; luego, los que están en español y los que mejor encajan.
     */
    String subtitulo(String ruta) {
        for (String cual : VIDEO) {
            String base = ruta(ctx, cual);
            Uri arbol = carpeta(cual);
            if (base == null || arbol == null || !ruta.startsWith(base)) continue;
            try {
                List<Archivo> l = hijos(arbol, "primary:" + ruta.substring(RAIZ.length(), ruta.lastIndexOf('/')));
                String dir = ruta.substring(0, ruta.lastIndexOf('/') + 1), nombre = Nombres.normal(ruta.substring(dir.length()).replaceFirst("\\.[^.]+$", ""));
                int videos = 0;
                boolean misma = true;
                Ficha yo = Nombres.leer(ruta);
                for (Archivo a : l) if (!a.carpeta && Nombres.esVideo(a.nombre)) { videos++; misma &= Nombres.leer(dir + a.nombre).grupo().equals(yo.grupo()); }
                final java.util.Map<Archivo, Integer> puntos = new java.util.HashMap<Archivo, Integer>();
                List<Archivo> pendientes = new ArrayList<Archivo>();
                for (Archivo a : l) {
                    if (a.carpeta) { if (Nombres.carpetaDeSubtitulos(a.nombre)) pendientes.add(a); }
                    else if (Nombres.esSubtitulo(a.nombre)) puntos.put(a, Nombres.encaja(ruta, a.nombre, videos == 1, misma));
                }
                for (Archivo c : pendientes) for (Archivo a : hijos(arbol, c.id)) {
                    // "Subs/Nombre del vídeo/2_Spanish.srt": todo lo de esa carpeta es suyo
                    if (a.carpeta) { if (Nombres.normal(a.nombre).equals(nombre)) for (Archivo x : hijos(arbol, a.id)) if (Nombres.esSubtitulo(x.nombre)) puntos.put(x, 4); }
                    else if (Nombres.esSubtitulo(a.nombre)) puntos.put(a, Nombres.encaja(ruta, a.nombre, videos == 1, misma));
                }
                int mejor = puntos.isEmpty() ? 0 : Collections.max(puntos.values());
                List<Archivo> v = new ArrayList<Archivo>();
                for (java.util.Map.Entry<Archivo, Integer> e : puntos.entrySet()) if (e.getValue() > 0 && (e.getValue() > 1 || mejor == 1)) v.add(e.getKey());
                Collections.sort(v, new Comparator<Archivo>() {
                    @Override public int compare(Archivo a, Archivo b) {
                        if (a.nombre.contains(MIO) != b.nombre.contains(MIO)) return a.nombre.contains(MIO) ? -1 : 1;
                        boolean x = Nombres.espanol(a.nombre), y = Nombres.espanol(b.nombre);
                        return x != y ? (x ? -1 : 1) : !puntos.get(a).equals(puntos.get(b)) ? puntos.get(b) - puntos.get(a) : a.nombre.compareTo(b.nombre);
                    }
                });
                if (!v.isEmpty() && v.get(0).id.startsWith("primary:")) return RAIZ + v.get(0).id.substring(8);
            } catch (IOException e) { continue; } // sin subtítulos también se puede ver
            catch (RuntimeException e) { continue; }
            return null;
        }
        return null;
    }

    /** Copia el subtítulo que has elegido junto al vídeo y con su nombre. El original y el vídeo no se tocan. Null si ha ido bien. */
    String ponerSubtitulo(String ruta, Uri origen) {
        String nombre = null;
        Cursor c = cr.query(origen, new String[] { Document.COLUMN_DISPLAY_NAME }, null, null, null);
        if (c != null) { if (c.moveToFirst()) nombre = c.getString(0); c.close(); }
        if (nombre == null || !Nombres.esSubtitulo(nombre)) return "Eso no es un subtítulo. Valen .srt, .ass, .ssa y .vtt";
        for (String cual : VIDEO) {
            String base = ruta(ctx, cual);
            Uri arbol = carpeta(cual);
            if (base == null || arbol == null || !ruta.startsWith(base)) continue;
            try {
                String padre = "primary:" + ruta.substring(RAIZ.length(), ruta.lastIndexOf('/'));
                String nuevo = ruta.substring(ruta.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "") + MIO + nombre.substring(nombre.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
                InputStream e = cr.openInputStream(origen);
                if (e == null) return "No puedo leer ese archivo";
                byte[] b;
                try { b = Mihon.todo(e); } finally { e.close(); }
                Uri u = null;
                for (Archivo a : hijos(arbol, padre)) { // solo se sustituye o se quita uno puesto antes por Hop
                    if (a.nombre.equals(nuevo)) u = DocumentsContract.buildDocumentUriUsingTree(arbol, a.id);
                    else if (a.nombre.startsWith(nuevo.substring(0, nuevo.lastIndexOf('.') + 1))) DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, a.id));
                }
                if (u == null) u = DocumentsContract.createDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, padre), "application/octet-stream", nuevo);
                OutputStream o = u == null ? null : cr.openOutputStream(u, "wt");
                if (o == null) return "No puedo escribir en la carpeta del vídeo";
                try { o.write(b); } finally { o.close(); }
                return null;
            } catch (IOException e) { return "No se ha podido copiar"; }
            catch (RuntimeException e) { return "No puedo escribir ahí. Vuelve a elegir la carpeta en Ajustes"; }
        }
        return "Elige antes en Ajustes la carpeta donde está este vídeo";
    }

    Uri carpeta(String cual) {
        String s = ajustes.getString(cual, null);
        if (s == null) return null;
        for (UriPermission p : cr.getPersistedUriPermissions()) if (p.getUri().toString().equals(s)) return p.getUri();
        return null;
    }

    String estado(String cual) {
        if (carpeta(cual) == null) return "Sin elegir";
        String e = ajustes.getString(cual + "_error", null);
        if (e != null) return "Error: " + e;
        long t = ajustes.getLong(cual + "_fecha", 0);
        return t == 0 ? "Elegida, sin datos todavía" : "Última vez: " + new SimpleDateFormat("d MMM, HH:mm", new Locale("es")).format(new Date(t));
    }

    /** Se llama al volver a la pantalla de inicio. Si nada ha cambiado, no hace nada. */
    void actualizar() {
        intentar(MIHON);
        if (System.currentTimeMillis() - ajustes.getLong(COPIAS + "_fecha", 0) > 20 * 3600000L) intentar(COPIAS);
    }

    synchronized void intentar(String cual) {
        Uri c = carpeta(cual);
        if (c == null) return;
        try {
            boolean hecho = cual.equals(MIHON) ? mihon(c) : copiar(c);
            SharedPreferences.Editor e = ajustes.edit().remove(cual + "_error");
            if (hecho) e.putLong(cual + "_fecha", System.currentTimeMillis());
            e.apply();
        } catch (IOException e) { fallo(cual, e); }
        catch (JSONException e) { fallo(cual, e); }
        catch (RuntimeException e) { fallo(cual, e); } // carpeta borrada, base de datos ilegible...
    }

    private void fallo(String cual, Exception e) { ajustes.edit().putString(cual + "_error", String.valueOf(e.getMessage())).apply(); }

    // ---- Mihon: deja una copia automática cada 12 horas en autobackup

    private boolean mihon(Uri arbol) throws IOException {
        List<Archivo> l = new ArrayList<Archivo>();
        for (Archivo a : hijos(arbol, null)) {
            if (a.nombre.endsWith(".tachibk")) l.add(a);
            else if (a.carpeta && a.nombre.equals("autobackup")) {
                for (Archivo b : hijos(arbol, a.id)) if (b.nombre.endsWith(".tachibk")) l.add(b);
            }
        }
        if (l.isEmpty()) throw new IOException("no hay copias automáticas de Mihon en esa carpeta");
        Archivo ultima = Collections.max(l, POR_FECHA);
        if (leido(MIHON, ultima)) return false;
        InputStream e = abrir(arbol, ultima);
        List<Mihon.Manga> mangas;
        try { mangas = Mihon.leer(e); } finally { e.close(); }
        SQLiteDatabase db = datos.getWritableDatabase();
        db.beginTransaction();
        try {
            for (Mihon.Manga m : mangas) {
                for (Mihon.Lectura x : m.lecturas) {
                    if (x.duro > 0) datos.actividad("manga", m.titulo, x.capitulo, x.cuando, x.duro, "mihon", m.titulo + "|" + x.url);
                }
                datos.lectura("manga", m.titulo, m.siguiente == null ? "Al día" : m.siguiente, m.leidos, m.total, m.ultima);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        apuntar(MIHON, ultima);
        return true;
    }

    // ---- Copias de seguridad

    private boolean copiar(Uri arbol) throws IOException, JSONException {
        byte[] texto = datos.exportar().getBytes("UTF-8");
        String nombre = "hop-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date()) + ".json";
        Uri padre = DocumentsContract.buildDocumentUriUsingTree(arbol, DocumentsContract.getTreeDocumentId(arbol));
        Uri nuevo = DocumentsContract.createDocument(cr, padre, "application/json", nombre);
        OutputStream o = nuevo == null ? null : cr.openOutputStream(nuevo);
        if (o == null) throw new IOException("no se puede escribir en la carpeta");
        try { o.write(texto); } finally { o.close(); }
        // Las antiguas solo se borran cuando la nueva ya está escrita, y solo las de esta app
        List<Archivo> l = new ArrayList<Archivo>();
        for (Archivo a : hijos(arbol, null)) if (a.nombre.matches("hop-\\d{4}-\\d{2}-\\d{2}-\\d{4}\\.json")) l.add(a);
        Collections.sort(l, new Comparator<Archivo>() {
            @Override public int compare(Archivo a, Archivo b) { return b.nombre.compareTo(a.nombre); }
        });
        for (int i = GUARDADAS; i < l.size(); i++) DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, l.get(i).id));
        return true;
    }

    /** "Me falta.txt", junto a las copias, para abrirlo desde el PC con el cable. Solo se reescribe si cambia. */
    synchronized void lista(String texto) {
        Uri arbol = carpeta(COPIAS);
        String huella = arbol + texto.substring(texto.indexOf(')')); // la fecha no cuenta como cambio
        if (arbol == null || String.valueOf(huella.hashCode()).equals(ajustes.getString("lista_huella", ""))) return;
        try {
            Uri u = null;
            for (Archivo a : hijos(arbol, null)) if (a.nombre.equals("Me falta.txt")) u = DocumentsContract.buildDocumentUriUsingTree(arbol, a.id);
            if (u == null) u = DocumentsContract.createDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, DocumentsContract.getTreeDocumentId(arbol)), "text/plain", "Me falta.txt");
            OutputStream o = u == null ? null : cr.openOutputStream(u, "wt");
            if (o == null) return;
            try { o.write(("\ufeff" + texto).getBytes("UTF-8")); } finally { o.close(); }
            ajustes.edit().putString("lista_huella", String.valueOf(huella.hashCode())).apply();
        } catch (IOException e) { fallo(COPIAS, e); }
        catch (RuntimeException e) { fallo(COPIAS, e); }
    }

    // ---- Archivos

    private static final class Archivo {
        String id, nombre;
        boolean carpeta;
        long fecha, bytes;
    }

    private static final Comparator<Archivo> POR_FECHA = new Comparator<Archivo>() {
        @Override public int compare(Archivo a, Archivo b) { return Long.compare(a.fecha, b.fecha); }
    };

    private List<Archivo> hijos(Uri arbol, String id) throws IOException {
        Uri u = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, id == null ? DocumentsContract.getTreeDocumentId(arbol) : id);
        Cursor c = cr.query(u, new String[] { Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE }, null, null, null);
        if (c == null) throw new IOException("no se puede leer la carpeta");
        List<Archivo> r = new ArrayList<Archivo>();
        while (c.moveToNext()) {
            Archivo a = new Archivo();
            a.id = c.getString(0);
            a.nombre = String.valueOf(c.getString(1));
            a.carpeta = Document.MIME_TYPE_DIR.equals(c.getString(2));
            a.fecha = c.getLong(3);
            a.bytes = c.getLong(4);
            r.add(a);
        }
        c.close();
        return r;
    }

    private InputStream abrir(Uri arbol, Archivo a) throws IOException {
        InputStream e = cr.openInputStream(DocumentsContract.buildDocumentUriUsingTree(arbol, a.id));
        if (e == null) throw new IOException("no se puede leer " + a.nombre);
        return e;
    }

    private static String huella(Archivo a) { return a.nombre + "|" + a.fecha + "|" + a.bytes; }
    private boolean leido(String cual, Archivo a) { return huella(a).equals(ajustes.getString(cual + "_leido", "")); }
    private void apuntar(String cual, Archivo a) { ajustes.edit().putString(cual + "_leido", huella(a)).apply(); }
}
