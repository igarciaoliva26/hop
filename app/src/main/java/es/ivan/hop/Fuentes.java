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
    static final String MANGA = "manga", LIBRO = "libro", ENTRADA = "entrada", COPIAS = "copias";
    static final String[] VIDEO = { "serie", "anime", "peli" };
    /** Donde puede haber vídeos: la carpeta de Hop (que se guarda como "entrada") y las de cada categoría que se elegían antes de la 1.6. */
    private static final String[] TODAS = { "entrada", "serie", "anime", "peli" };
    private static final String[] DENTRO = { "Series", "Anime", "Pelis", "Libros", "Copias", "YouTube" };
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
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        permisos = null;
        ajustes.edit().putString(cual, carpeta.toString()).remove(cual + "_leido").remove(cual + "_error").remove(cual + "_fecha").apply();
    }

    /** Los vídeos se leen del índice de Android, que va por rutas. Null si no se ha elegido. */
    static String ruta(Context c, String cual) {
        SharedPreferences a = c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
        if (!cual.equals(ENTRADA)) return a.getString(cual + "_ruta", null);
        String u = a.getString(ENTRADA, null);
        String id = u == null ? "" : DocumentsContract.getTreeDocumentId(Uri.parse(u));
        return id.startsWith("primary:") && id.length() > 8 ? RAIZ + id.substring(8) + "/" : null;
    }

    /** "primary:Hop" es la memoria del móvil; cualquier otra cosa no sirve. */
    boolean elegirHop(Uri carpeta) {
        String id = DocumentsContract.getTreeDocumentId(carpeta);
        if (!id.startsWith("primary:") || id.length() == 8) return false;
        elegir(ENTRADA, carpeta);
        ajustes.edit().putBoolean("preparar", true).apply();
        return true;
    }

    /**
     * Dónde abrir el selector para elegir la carpeta de Hop. Si no hay ninguna, la crea: sin permisos, Android solo deja hacerlo dentro de Documents,
     * y para leer lo que copies tú desde el PC hay que darle a "Usar esta carpeta" una vez.
     */
    Uri crear() {
        String c = camino(ENTRADA), id = c;
        if (c.length() == 0) {
            java.io.File suelta = new java.io.File(RAIZ + "Hop"), f = new java.io.File(RAIZ + "Documents/Hop");
            id = suelta.isDirectory() ? "Hop" : f.isDirectory() || f.mkdirs() ? "Documents/Hop" : "";
        }
        return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:" + id);
    }

    /** Deja hechas las carpetas de dentro, la primera vez. */
    void preparar() {
        Uri a = carpeta(ENTRADA);
        if (a == null || !ajustes.getBoolean("preparar", true) && ajustes.getBoolean("con_youtube", false)) return;
        try {
            Uri raiz = DocumentsContract.buildDocumentUriUsingTree(a, DocumentsContract.getTreeDocumentId(a));
            if (ajustes.getBoolean("preparar", true)) for (String n : DENTRO) hija(a, raiz, n); else hija(a, raiz, "YouTube"); // la de YouTube llegó en la 1.28
            ajustes.edit().putBoolean("con_youtube", true).putBoolean("preparar", false).apply();
        } catch (IOException e) { fallo(ENTRADA, e); } catch (RuntimeException e) { fallo(ENTRADA, e); }
    }

    /** Dónde van las copias: {árbol, carpeta}. La de Hop, o la que se eligiera antes de la 1.6. Null si no hay. */
    private Uri[] copias() throws IOException {
        Uri a = carpeta(COPIAS);
        if (a != null) return new Uri[] { a, DocumentsContract.buildDocumentUriUsingTree(a, DocumentsContract.getTreeDocumentId(a)) };
        a = carpeta(ENTRADA);
        return a == null ? null : new Uri[] { a, hija(a, DocumentsContract.buildDocumentUriUsingTree(a, DocumentsContract.getTreeDocumentId(a)), "Copias") };
    }

    boolean hayCopias() { return carpeta(COPIAS) != null || carpeta(ENTRADA) != null; }

    private static final String RAIZ = "/storage/emulated/0/", MIO = ".hop.";

    /**
     * El mejor subtítulo para este vídeo, en su carpeta o en una de subtítulos que haya dentro, o null.
     * Manda el que hayas puesto tú; luego, los que están en español y los que mejor encajan.
     */
    String subtitulo(String ruta) {
        for (String cual : TODAS) {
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
                // Hay varios y ninguno dice que esté en español: se mira dentro
                if (v.size() > 1 && !v.get(0).nombre.contains(MIO) && !Nombres.espanol(v.get(0).nombre)) for (int i = 0; i < Math.min(8, v.size()); i++) if (v.get(i).id.startsWith("primary:") && Subtitulos.vale(RAIZ + v.get(i).id.substring(8), this)) { v.add(0, v.remove(i)); break; }
                if (v.isEmpty() && !yo.episodio()) { // ninguno se llama como la peli: puede estar en otro idioma o ser el único que queda
                    List<String[]> pelis = new ArrayList<String[]>();
                    List<Archivo> subs = new ArrayList<Archivo>(puntos.keySet());
                    for (Archivo a : l) if (!a.carpeta && Nombres.esVideo(a.nombre) && !Nombres.leer(dir + a.nombre).episodio()) {
                        boolean suyo = false;
                        for (int i = subs.size() - 1; i >= 0; i--) if (Nombres.encaja(dir + a.nombre, subs.get(i).nombre, false, false) >= 3) { suyo = true; subs.remove(i); }
                        if (!suyo) pelis.add(new String[] { dir + a.nombre, "", dir + a.nombre });
                    }
                    Collections.sort(subs, new Comparator<Archivo>() { @Override public int compare(Archivo a, Archivo b) { return a.nombre.compareTo(b.nombre); } });
                    List<String> n = new ArrayList<String>();
                    for (Archivo a : subs) n.add(a.nombre);
                    String[] d = Orden.emparejar(n, pelis);
                    for (int i = 0; i < d.length; i++) if (ruta.equals(d[i])) v.add(subs.get(i));
                }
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
        try {
            InputStream e = cr.openInputStream(origen);
            if (e == null) return "No puedo leer ese archivo";
            try { return ponerSubtitulo(ruta, Zip.todo(e), nombre.substring(nombre.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)); } finally { e.close(); }
        } catch (IOException e) { return "No puedo leer ese archivo"; }
    }

    String ponerSubtitulo(String ruta, byte[] b, String tipo) {
        for (String cual : TODAS) {
            String base = ruta(ctx, cual);
            Uri arbol = carpeta(cual);
            if (base == null || arbol == null || !ruta.startsWith(base)) continue;
            try {
                String padre = "primary:" + ruta.substring(RAIZ.length(), ruta.lastIndexOf('/'));
                String nuevo = ruta.substring(ruta.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "") + MIO + tipo;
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
            catch (RuntimeException e) { return "No puedo escribir ahí. Vuelve a elegir la carpeta de Hop en Ajustes"; }
        }
        return "Este vídeo está fuera de la carpeta de Hop. Muévelo dentro";
    }

    /** Un archivo que está dentro de tus carpetas de vídeo, por su ruta. */
    byte[] leer(String ruta) throws IOException {
        for (String cual : TODAS) {
            String b = ruta(ctx, cual);
            Uri arbol = carpeta(cual);
            if (b == null || arbol == null || !ruta.startsWith(b)) continue;
            InputStream e = cr.openInputStream(DocumentsContract.buildDocumentUriUsingTree(arbol, "primary:" + ruta.substring(RAIZ.length())));
            if (e != null) try { return Zip.todo(e); } finally { e.close(); }
        }
        throw new IOException("no está en tus carpetas");
    }

    /** Si se puede dejar un subtítulo junto a este vídeo: está dentro de una de tus carpetas. */
    /** Borra el vídeo, sus subtítulos y, si se queda vacía, su carpeta. Falso si no se ha podido borrar el vídeo. */
    boolean borrar(Ficha f) {
        for (String cual : TODAS) {
            String base = ruta(ctx, cual);
            Uri arbol = carpeta(cual);
            if (base == null || arbol == null || !f.ruta.startsWith(base)) continue;
            try {
                String dir = f.ruta.substring(0, f.ruta.lastIndexOf('/') + 1), nombre = f.ruta.substring(dir.length()), id = "primary:" + dir.substring(RAIZ.length(), dir.length() - 1);
                String resto = dir.substring(base.length());
                boolean suya = resto.length() > 0 && !(resto.indexOf('/') == resto.length() - 1 && Nombres.categoria(resto.substring(0, resto.length() - 1)) != null); // no es la de Hop ni la de una categoría
                List<Archivo> l = hijos(arbol, id);
                List<String> videos = new ArrayList<String>();
                for (Archivo a : l) if (!a.carpeta && Nombres.esVideo(a.nombre)) videos.add(a.nombre);
                if (!videos.contains(nombre) || !DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, id + "/" + nombre))) return false;
                try { // lo demás es limpieza: si algo falla, el vídeo ya está borrado
                    boolean todo = suya && !f.episodio();
                    for (Archivo a : l) {
                        if (!a.carpeta) { if (Nombres.sobraCon(nombre, a.nombre, videos, todo)) quitar(arbol, a); continue; }
                        if (!Nombres.carpetaDeSubtitulos(a.nombre)) continue;
                        for (Archivo b : hijos(arbol, a.id)) {
                            if (b.carpeta && Nombres.normal(b.nombre).equals(Nombres.normal(nombre.replaceFirst("\\.[^.]+$", "")))) { for (Archivo c : hijos(arbol, b.id)) if (Nombres.esSubtitulo(c.nombre)) quitar(arbol, c); if (hijos(arbol, b.id).isEmpty()) quitar(arbol, b); }
                            else if (!b.carpeta && Nombres.sobraCon(nombre, b.nombre, videos, todo)) quitar(arbol, b);
                        }
                        if (hijos(arbol, a.id).isEmpty()) quitar(arbol, a);
                    }
                    while (suya && hijos(arbol, id).isEmpty() && DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, id))) {
                        id = id.substring(0, id.lastIndexOf('/'));
                        String r = RAIZ + id.substring(8) + "/";
                        suya = r.length() > base.length() && !(r.indexOf('/', base.length()) == r.length() - 1 && Nombres.categoria(r.substring(base.length(), r.length() - 1)) != null);
                    }
                } catch (IOException e) { /* se queda algún resto */ } catch (RuntimeException e) { /* se queda algún resto */ }
                return true;
            } catch (IOException e) { return false; }
            catch (RuntimeException e) { return false; }
        }
        return false;
    }

    private void quitar(Uri arbol, Archivo a) throws IOException { DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, a.id)); }

    boolean alcanza(String ruta) {
        for (String cual : TODAS) { String b = ruta(ctx, cual); if (b != null && ruta.startsWith(b) && carpeta(cual) != null) return true; }
        return false;
    }

    private static volatile List<UriPermission> permisos;
    private static volatile long mirados;

    Uri carpeta(String cual) {
        String s = ajustes.getString(cual, null);
        if (s == null) return null;
        long ya = android.os.SystemClock.elapsedRealtime();
        List<UriPermission> l = permisos;
        if (l == null || ya - mirados > 3000) { permisos = l = cr.getPersistedUriPermissions(); mirados = ya; } // se pregunta por cada vídeo y es una consulta a Android
        for (UriPermission p : l) if (p.getUri().toString().equals(s)) return p.getUri();
        return null;
    }

    /** "Libros/Manga", para enseñarla. Vacío si no se ha elegido. */
    String camino(String cual) {
        Uri u = carpeta(cual);
        if (u == null) return "";
        String id = DocumentsContract.getTreeDocumentId(u);
        return id.substring(id.indexOf(':') + 1);
    }

    String estadoCopias() {
        if (!hayCopias()) return "Elige antes la carpeta de Hop";
        String e = ajustes.getString(COPIAS + "_error", null);
        if (e != null) return "Error: " + e;
        long t = ajustes.getLong(COPIAS + "_fecha", 0);
        return t == 0 ? "Se hace sola cada día" : "Última: " + new SimpleDateFormat("d MMM, HH:mm", new Locale("es")).format(new Date(t));
    }

    /** Se llama al volver a la pantalla de inicio. Si nada ha cambiado, no hace nada. */
    void actualizar() {
        if (System.currentTimeMillis() - ajustes.getLong(COPIAS + "_fecha", 0) > 20 * 3600000L) intentar(COPIAS);
    }

    synchronized void intentar(String cual) {
        try {
            Uri[] c = copias();
            if (c == null) return;
            boolean hecho = copiar(c[0], c[1]);
            SharedPreferences.Editor e = ajustes.edit().remove(cual + "_error");
            if (hecho) e.putLong(cual + "_fecha", System.currentTimeMillis());
            e.apply();
        } catch (IOException e) { fallo(cual, e); }
        catch (JSONException e) { fallo(cual, e); }
        catch (RuntimeException e) { fallo(cual, e); } // carpeta borrada, base de datos ilegible...
    }

    private void fallo(String cual, Exception e) { ajustes.edit().putString(cual + "_error", String.valueOf(e.getMessage())).apply(); }

    // ---- Carpeta de entrada: reparte lo que pasas por cable

    static final class Llegado { Archivo a; Orden.Destino d; final List<Archivo> subs = new ArrayList<Archivo>(); }

    /** Lo que hay en la carpeta de entrada y a dónde iría. obliga: por documento, la categoría que has elegido tú. */
    List<Llegado> entrada(java.util.Map<String, String> tuyos, java.util.Map<String, String> obliga, List<Ficha> videos, List<Suelto> sueltos, List<Archivo> ajenos) {
        List<Llegado> r = new ArrayList<Llegado>();
        Uri arbol = carpeta(ENTRADA);
        if (arbol == null) return r;
        try {
            List<Archivo> todos = new ArrayList<Archivo>();
            for (Archivo a : recorrer(arbol, null, "", 3)) if (Nombres.dentro(a.ruta) == null) todos.add(a); // lo demás ya está en su sitio
            for (Archivo a : todos) {
                Orden.Destino d = Orden.de(a.ruta, tuyos, obliga.get(a.id));
                if (d == null) continue;
                Llegado l = new Llegado();
                l.a = a; l.d = d;
                r.add(l);
            }
            for (Archivo s : todos) if (Nombres.esSubtitulo(s.nombre)) {
                Llegado mejor = null;
                int puntos = 0;
                for (Llegado l : r) if (Nombres.esVideo(l.a.nombre) && s.ruta.startsWith(l.a.ruta.substring(0, l.a.ruta.lastIndexOf('/') + 1))) {
                    String dir = l.a.ruta.substring(0, l.a.ruta.lastIndexOf('/') + 1);
                    int juntos = 0;
                    for (Llegado q : r) if (Nombres.esVideo(q.a.nombre) && q.a.ruta.startsWith(dir) && q.a.ruta.indexOf('/', dir.length()) < 0) juntos++;
                    int p = Nombres.encaja("/" + l.a.ruta, s.nombre, juntos == 1 && dir.length() > 0, dir.length() > 0);
                    if (p > puntos) { puntos = p; mejor = l; }
                }
                if (mejor != null) mejor.subs.add(s); else if (sueltos != null) { Suelto x = new Suelto(); x.a = s; sueltos.add(x); }
            }
            if (sueltos != null && !sueltos.isEmpty()) proponer(sueltos, r, videos);
            if (ajenos != null) for (Archivo a : todos) if (Nombres.ajeno(a.nombre)) ajenos.add(a);
        } catch (IOException e) { fallo(ENTRADA, e); }
        catch (RuntimeException e) { fallo(ENTRADA, e); }
        return r;
    }

    /** Un subtítulo que no se sabe de qué vídeo es. para: el que se propone, "e" + documento si está en Entrada o "v" + id si ya está en su sitio; vacío si no se sabe. */
    static final class Suelto { Archivo a; String para = ""; final List<String[]> opciones = new ArrayList<String[]>(); }

    private void proponer(List<Suelto> l, List<Llegado> nuevos, List<Ficha> videos) {
        List<String[]> pelis = new ArrayList<String[]>(); // {para, nombre, ruta} de las que no tienen subtítulos
        for (Llegado x : nuevos) if (Nombres.esVideo(x.a.nombre) && x.subs.isEmpty()) pelis.add(new String[] { "e" + x.a.id, x.d.titulo + (x.d.k.equals(Ficha.PELI) ? "" : ", " + x.d.etiqueta), "/" + x.a.ruta });
        java.util.Set<String> ya = new java.util.HashSet<String>();
        for (Llegado x : nuevos) ya.add(RAIZ + x.a.id.replaceFirst("^primary:", ""));
        for (Ficha f : videos) if (f.archivo >= 0 && !f.episodio() && !ya.contains(f.ruta) && alcanza(f.ruta) && subtitulo(f.ruta) == null) pelis.add(new String[] { "v" + f.archivo, f.titulo, f.ruta });
        for (Suelto s : l) {
            for (Ficha f : videos) if (f.archivo >= 0 && f.episodio() && !ya.contains(f.ruta) && alcanza(f.ruta) && Nombres.encaja(f.ruta, s.a.nombre, false, false) >= 3 && s.opciones.size() < 5) s.opciones.add(new String[] { "v" + f.archivo, f.titulo + ", " + f.etiqueta() });
            if (!s.opciones.isEmpty()) s.para = s.opciones.get(0)[0];
            for (String[] p : pelis) if (s.opciones.size() < 60) s.opciones.add(new String[] { p[0], p[1] });
        }
        List<String> sin = new ArrayList<String>();
        for (Suelto s : l) sin.add(s.para.length() == 0 ? s.a.nombre : null);
        String[] d = Orden.emparejar(sin, pelis);
        for (int i = 0; i < d.length; i++) if (d[i] != null) l.get(i).para = d[i];
    }

    /** De la entrada a la carpeta de un vídeo que ya está en su sitio, con su nombre delante. Falso si no ha podido. */
    boolean llevarSub(Archivo s, String ruta) {
        Uri de = carpeta(ENTRADA);
        for (String cual : TODAS) {
            String base = ruta(ctx, cual);
            Uri a = carpeta(cual);
            if (base == null || a == null || !ruta.startsWith(base)) continue;
            try {
                if (Nombres.encaja(ruta, s.nombre, false, false) < 4) {
                    Uri u = DocumentsContract.renameDocument(cr, DocumentsContract.buildDocumentUriUsingTree(de, s.id), ruta.substring(ruta.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "") + "." + s.nombre);
                    if (u != null) s.id = DocumentsContract.getDocumentId(u);
                }
                llevar(de, s, DocumentsContract.buildDocumentUriUsingTree(a, "primary:" + ruta.substring(RAIZ.length(), ruta.lastIndexOf('/'))));
                return true;
            } catch (IOException e) { return false; } catch (RuntimeException e) { return false; }
        }
        return false;
    }

    /** Subtítulos del móvil que se le pueden poner a este vídeo: los de Entrada y los que haya junto a él, delante los que más se parecen. {documento, nombre, dónde}. */
    List<String[]> cerca(final String ruta) {
        List<String[]> r = new ArrayList<String[]>();
        String puesto = subtitulo(ruta);
        List<String> uno = new ArrayList<String>(java.util.Arrays.asList(TODAS));
        for (String cual : uno) {
            Uri a = carpeta(cual);
            boolean entra = cual.equals(ENTRADA);
            if (a == null || !entra && (ruta(ctx, cual) == null || !ruta.startsWith(ruta(ctx, cual)))) continue;
            try {
                for (Archivo x : recorrer(a, entra ? null : "primary:" + ruta.substring(RAIZ.length(), ruta.lastIndexOf('/')), "", entra ? 4 : 1))
                    if (Nombres.esSubtitulo(x.nombre) && !"copias".equals(Nombres.dentro(x.ruta)) && !(RAIZ + x.id.replaceFirst("^primary:", "")).equals(puesto) && r.size() < 80) r.add(new String[] { cual + "|" + x.id, x.nombre, "En " + (x.ruta.contains("/") ? x.ruta.substring(0, x.ruta.lastIndexOf('/')) : entra ? camino(ENTRADA) : "la carpeta del vídeo") });
            } catch (IOException e) { continue; } catch (RuntimeException e) { continue; }
        }
        Collections.sort(r, new Comparator<String[]>() { @Override public int compare(String[] a, String[] b) { return peso(b[1]) - peso(a[1]); } int peso(String n) { return Nombres.encaja(ruta, n, false, false) * 10 + Nombres.parecido(ruta, n); } });
        return r;
    }

    /** Uno de los de cerca(). El original se queda donde está. Null si ha ido bien. */
    String usar(String ruta, String cual) {
        int i = cual.indexOf('|');
        Uri a = carpeta(cual.substring(0, i));
        if (a == null) return "Vuelve a elegir la carpeta en Ajustes";
        try {
            Uri u = DocumentsContract.buildDocumentUriUsingTree(a, cual.substring(i + 1));
            String e = ponerSubtitulo(ruta, u);
            return e;
        } catch (RuntimeException e) { return "No puedo leer ese archivo"; }
    }

    /** Dónde abrir el selector de Android, que si no empieza en Recientes y ahí no salen los subtítulos. */
    Uri desde() {
        String c = camino(ENTRADA);
        return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:" + (c.length() > 0 ? c : "Download"));
    }

    /** La carpeta de cada categoría, dentro de la de Hop. */
    static String dentroDe(String k) { return k.equals("serie") ? "Series" : k.equals("anime") ? "Anime" : k.equals("peli") ? "Pelis" : "Libros"; }

    /** Mueve cada archivo a su carpeta. No copia ni sustituye: si allí ya hay uno igual, se queda donde estaba. Devuelve qué ha pasado. */
    synchronized String mover(List<Llegado> l) {
        Uri de = carpeta(ENTRADA);
        int bien = 0, mal = 0;
        java.util.Set<String> tocadas = new java.util.LinkedHashSet<String>();
        for (Llegado x : l) {
            Uri a = de;
            try {
                if (a == null) throw new IOException("sin carpeta");
                Uri dir = DocumentsContract.buildDocumentUriUsingTree(a, DocumentsContract.getTreeDocumentId(a));
                for (String p : (dentroDe(x.d.k) + "/" + x.d.carpeta).split("/")) if (p.length() > 0) dir = hija(a, dir, p);
                llevar(de, x.a, dir);
                tocadas.add(x.a.padre);
                bien++;
                String base = x.a.nombre.replaceFirst("\\.[^.]+$", "");
                for (Archivo s : x.subs) try {
                    // El nombre suelto puede no decir de quién es ("2_Spanish.srt"): se le pone delante el del vídeo
                    if (Nombres.encaja("/x/" + x.a.nombre, s.nombre, false, false) < 3) {
                        Uri u = DocumentsContract.renameDocument(cr, DocumentsContract.buildDocumentUriUsingTree(de, s.id), base + "." + s.nombre);
                        if (u != null) s.id = DocumentsContract.getDocumentId(u);
                    }
                    llevar(de, s, dir);
                    tocadas.add(s.padre);
                } catch (IOException e) { mal++; } catch (RuntimeException e) { mal++; }
            } catch (IOException e) { mal++; }
            catch (RuntimeException e) { mal++; }
        }
        // Las carpetas que se han quedado vacías sobran. Nunca la de entrada
        String raiz = DocumentsContract.getTreeDocumentId(de);
        for (String t : tocadas) while (t != null && !t.equals(raiz) && t.startsWith(raiz)) {
            try { if (!hijos(de, t).isEmpty() || !DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(de, t))) break; }
            catch (IOException e) { break; } catch (RuntimeException e) { break; }
            t = t.contains("/") ? t.substring(0, t.lastIndexOf('/')) : null;
        }
        return (bien == 1 ? "1 archivo ordenado" : bien + " archivos ordenados") + (mal > 0 ? ". " + mal + " se han quedado donde estaban" : "");
    }

    private Uri hija(Uri arbol, Uri dir, String nombre) throws IOException {
        for (Archivo a : hijos(arbol, DocumentsContract.getDocumentId(dir))) if (a.carpeta && Nombres.normal(a.nombre).equals(Nombres.normal(nombre))) return DocumentsContract.buildDocumentUriUsingTree(arbol, a.id);
        Uri u = DocumentsContract.createDocument(cr, dir, Document.MIME_TYPE_DIR, nombre);
        if (u == null) throw new IOException("no se puede crear la carpeta");
        return u;
    }

    private void llevar(Uri de, Archivo a, Uri dir) throws IOException {
        try { // moveDocument existe desde Android 7 y aquí se compila contra uno anterior
            Object u = DocumentsContract.class.getMethod("moveDocument", ContentResolver.class, Uri.class, Uri.class, Uri.class)
                    .invoke(null, cr, DocumentsContract.buildDocumentUriUsingTree(de, a.id), DocumentsContract.buildDocumentUriUsingTree(de, a.padre), dir);
            if (u == null) throw new IOException("Android no ha movido " + a.nombre);
        } catch (ReflectiveOperationException e) { throw new IOException("Android no ha movido " + a.nombre); }
    }

    // ---- Copias de seguridad

    private boolean copiar(Uri arbol, Uri padre) throws IOException, JSONException {
        byte[] texto = datos.exportar().getBytes("UTF-8");
        String nombre = "hop-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date()) + ".json";
        Uri nuevo = DocumentsContract.createDocument(cr, padre, "application/json", nombre);
        OutputStream o = nuevo == null ? null : cr.openOutputStream(nuevo);
        if (o == null) throw new IOException("no se puede escribir en la carpeta");
        try { o.write(texto); } finally { o.close(); }
        // Las antiguas solo se borran cuando la nueva ya está escrita, y solo las de esta app
        List<Archivo> l = new ArrayList<Archivo>();
        for (Archivo a : hijos(arbol, DocumentsContract.getDocumentId(padre))) if (a.nombre.matches("hop-\\d{4}-\\d{2}-\\d{2}-\\d{4}\\.json")) l.add(a);
        Collections.sort(l, new Comparator<Archivo>() {
            @Override public int compare(Archivo a, Archivo b) { return b.nombre.compareTo(a.nombre); }
        });
        for (int i = GUARDADAS; i < l.size(); i++) DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(arbol, l.get(i).id));
        return true;
    }

    /** "Me falta.txt", junto a las copias, para abrirlo desde el PC con el cable. Solo se reescribe si cambia. */
    synchronized void lista(String texto) {
        Uri[] c;
        try { c = copias(); } catch (IOException e) { return; } catch (RuntimeException e) { return; }
        String huella = (c == null ? "" : c[1]) + texto.substring(texto.indexOf(')')); // la fecha no cuenta como cambio
        if (c == null || String.valueOf(huella.hashCode()).equals(ajustes.getString("lista_huella", ""))) return;
        try {
            Uri u = null;
            for (Archivo a : hijos(c[0], DocumentsContract.getDocumentId(c[1]))) if (a.nombre.equals("Me falta.txt")) u = DocumentsContract.buildDocumentUriUsingTree(c[0], a.id);
            if (u == null) u = DocumentsContract.createDocument(cr, c[1], "text/plain", "Me falta.txt");
            OutputStream o = u == null ? null : cr.openOutputStream(u, "wt");
            if (o == null) return;
            try { o.write(("\ufeff" + texto).getBytes("UTF-8")); } finally { o.close(); }
            ajustes.edit().putString("lista_huella", String.valueOf(huella.hashCode())).apply();
        } catch (IOException e) { fallo(COPIAS, e); }
        catch (RuntimeException e) { fallo(COPIAS, e); }
    }

    // ---- Archivos

    static final class Archivo {
        String id, nombre, padre, ruta;
        boolean carpeta;
        long fecha, bytes;
    }

    /** Todos los archivos de una carpeta y de las que tenga dentro. */
    List<Archivo> recorrer(Uri arbol, String id, String ruta, int fondo) throws IOException {
        List<Archivo> r = new ArrayList<Archivo>();
        for (Archivo a : hijos(arbol, id)) {
            a.ruta = ruta + a.nombre;
            if (!a.carpeta) r.add(a);
            else if (fondo > 0 && !a.nombre.startsWith(".")) r.addAll(recorrer(arbol, a.id, a.ruta + "/", fondo - 1));
        }
        return r;
    }

    private List<Archivo> hijos(Uri arbol, String id) throws IOException {
        Uri u = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, id == null ? DocumentsContract.getTreeDocumentId(arbol) : id);
        Cursor c = cr.query(u, new String[] { Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE }, null, null, null);
        if (c == null) throw new IOException("no se puede leer la carpeta");
        List<Archivo> r = new ArrayList<Archivo>();
        while (c.moveToNext()) {
            Archivo a = new Archivo();
            a.id = c.getString(0);
            a.padre = id == null ? DocumentsContract.getTreeDocumentId(arbol) : id;
            a.nombre = String.valueOf(c.getString(1));
            a.carpeta = Document.MIME_TYPE_DIR.equals(c.getString(2));
            a.fecha = c.getLong(3);
            a.bytes = c.getLong(4);
            r.add(a);
        }
        c.close();
        return r;
    }

    static String huella(Archivo a) { return a.nombre + "|" + a.fecha + "|" + a.bytes; }
}
