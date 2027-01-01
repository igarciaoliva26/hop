package es.ivan.hop;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tus mangas y libros: qué hay en sus carpetas, por dónde vas y lo que pide el lector. */
final class Lecturas {
    /** Un tomo de manga. Sin archivo (doc null) es uno que ya leíste y borraste. */
    static final class Parte { String doc, clave, nombre; int paginas, pos; boolean leido; double numero = -1; }

    static final class Lec {
        String k, grupo, titulo, autor = "", uni = "tomo", doc;
        final List<Parte> partes = new ArrayList<Parte>();
        final List<Object[]> caps = new ArrayList<Object[]>(); // libros: {título, letras}
        boolean pdf; // mientras no se sabe si es manga, un PDF se lee de izquierda a derecha
        int i, hecho, total;
        double f;
        long ultima, quedaMs;
        String detalle = "";
    }

    private final Context ctx;
    private final Datos datos;
    private final Fuentes fuentes;
    private final File archivo;
    private JSONObject indice;                      // lo caro de averiguar de cada archivo, para no abrirlos todos cada vez
    private volatile List<Lec> hay = new ArrayList<Lec>();
    private final Map<String, String[]> docs = Collections.synchronizedMap(new HashMap<String, String[]>()); // id corto: {carpeta, documento}
    private final LinkedHashMap<String, Object[]> abiertos = new LinkedHashMap<String, Object[]>();          // id corto: {Zip, páginas o Epub} o {Pdf}
    volatile int fallos;

    Lecturas(Context c, Fuentes f) {
        ctx = c.getApplicationContext();
        datos = Datos.de(ctx);
        fuentes = f;
        archivo = new File(ctx.getFilesDir(), "indice.json");
        try { FileInputStream i = new FileInputStream(archivo); try { indice = new JSONObject(new String(Zip.todo(i), "UTF-8")); } finally { i.close(); } }
        catch (IOException e) { indice = new JSONObject(); }
        catch (JSONException e) { indice = new JSONObject(); }
    }

    static String grupoLibro(String titulo) { return "l|" + Nombres.normal(titulo); }

    List<Lec> lista() { return hay; }
    Lec buscar(String grupo) { for (Lec l : hay) if (l.grupo.equals(grupo)) return l; return null; }

    /** Mira las carpetas. Solo abre los archivos nuevos o cambiados. */
    synchronized void mirar() {
        List<Lec> r = new ArrayList<Lec>();
        JSONObject nuevo = new JSONObject();
        int mal = 0;
        java.util.Set<String> vistos = new java.util.HashSet<String>(); // una carpeta puede estar dentro de la otra
        Map<String, Lec> por = new LinkedHashMap<String, Lec>();
        for (String cual : new String[] { Fuentes.ENTRADA, Fuentes.MANGA, Fuentes.LIBRO }) {
            Uri arbol = fuentes.carpeta(cual);
            if (arbol == null) continue;
            try {
                List<Fuentes.Archivo> todos = fuentes.recorrer(arbol, null, "", 5);
                for (Fuentes.Archivo a : todos) {
                    String entera = a.ruta;
                    if (cual.equals(Fuentes.ENTRADA)) { // "Libros/Manga/Vagabond/05.cbz": el título es la primera que no es genérica
                        if ("copias".equals(Nombres.dentro(a.ruta))) continue;
                        while (Nombres.dentro(a.ruta) != null) a.ruta = a.ruta.substring(a.ruta.indexOf('/') + 1);
                    }
                    // En cualquiera puede haber de todo
                    boolean manga = Comic.es(a.nombre);
                    if (!vistos.add(a.id)) continue;
                    if (Nombres.ajeno(a.nombre)) mal++;
                    if (!manga && !a.nombre.toLowerCase(java.util.Locale.ROOT).endsWith(".epub")) continue;
                    JSONObject x = indice.optJSONObject(a.id);
                    if (x == null || !x.optString("h").equals(Fuentes.huella(a)) || x.has("c") && x.getJSONArray("c").getJSONArray(0).length() < 3) x = abrir(arbol, a, manga);
                    nuevo.put(a.id, x);
                    if (x.has("e")) { mal++; continue; }
                    docs.put(Catalogo.nombre(a.id), new String[] { arbol.toString(), a.id, a.nombre });
                    if (manga) {
                        Comic.Parte p = Comic.parte(a.nombre);
                        String t = a.ruta.contains("/") ? a.ruta.substring(0, a.ruta.indexOf('/')) : p.titulo.length() > 0 ? p.titulo : "Sin nombre";
                        if (a.ruta.startsWith("local/") && a.ruta.indexOf('/', 6) > 0) t = a.ruta.substring(6, a.ruta.indexOf('/', 6)); // la carpeta de Mihon también vale
                        Lec l = por.get(Catalogo.manga(t));
                        if (l == null) { por.put(Catalogo.manga(t), l = new Lec()); l.k = "manga"; l.titulo = t; l.grupo = Catalogo.manga(t); }
                        Parte q = new Parte();
                        q.doc = a.id; q.nombre = p.nombre; q.numero = p.numero; q.clave = Nombres.normal(p.numero < 0 ? a.nombre : p.nombre); q.paginas = x.getInt("p");
                        if (p.capitulo) l.uni = "capítulo";
                        if (Pdf.es(a.nombre)) l.pdf = true;
                        String s = Comic.sentido(entera); // se apunta, porque al ordenarlo la carpeta cambia
                        if (s != null && datos.dato(Catalogo.SENTIDO + l.grupo, "").length() == 0) datos.guardarDato(Catalogo.SENTIDO + l.grupo, s);
                        l.partes.add(q);
                    } else {
                        Lec l = new Lec();
                        l.k = "libro"; l.doc = a.id; l.titulo = x.getString("t"); l.autor = x.getString("a"); l.grupo = grupoLibro(l.titulo);
                        JSONArray c = x.getJSONArray("c");
                        for (int i = 0; i < c.length(); i++) l.caps.add(new Object[] { c.getJSONArray(i).getString(0), c.getJSONArray(i).getInt(1) });
                        if (!por.containsKey(l.grupo)) por.put(l.grupo, l);
                    }
                }
            } catch (IOException e) { mal++; }
            catch (JSONException e) { throw new IllegalStateException(e); }
            catch (RuntimeException e) { mal++; } // la carpeta ya no está
        }
        r.addAll(por.values());
        fallos = mal;
        if (!nuevo.toString().equals(indice.toString())) {
            indice = nuevo;
            try { FileOutputStream o = new FileOutputStream(archivo); try { o.write(nuevo.toString().getBytes("UTF-8")); } finally { o.close(); } } catch (IOException e) { /* se volverá a calcular */ }
        }
        hay = r;
        progreso();
    }

    private JSONObject abrir(Uri arbol, Fuentes.Archivo a, boolean manga) throws JSONException {
        JSONObject x = new JSONObject().put("h", Fuentes.huella(a));
        try {
            if (Pdf.es(a.nombre)) {
                Pdf p = new Pdf(descriptor(arbol, a.id));
                try { if (p.paginas() == 0) throw new IOException("no tiene páginas"); x.put("p", p.paginas()); } finally { p.cerrar(); }
                return x;
            }
            Zip z = zip(arbol, a.id);
            try {
                if (manga) {
                    int n = Comic.paginas(z).size();
                    if (n == 0) throw new IOException("no tiene páginas");
                    x.put("p", n);
                } else {
                    Epub e = new Epub(z);
                    JSONArray c = new JSONArray();
                    for (Epub.Cap k : e.caps) c.put(new JSONArray().put(k.titulo).put(k.letras).put(new JSONArray(k.archivos)));
                    String t = e.titulo.length() > 0 ? e.titulo : a.nombre.replaceFirst("\\.[^.]+$", "");
                    x.put("t", t).put("a", e.autor).put("c", c);
                    if (e.portada != null) portada(grupoLibro(t), z.leer(e.portada));
                }
            } finally { z.close(); }
        } catch (IOException e) { x.put("e", String.valueOf(e.getMessage())); }
        return x;
    }

    private ParcelFileDescriptor descriptor(Uri arbol, String doc) throws IOException {
        ParcelFileDescriptor p = ctx.getContentResolver().openFileDescriptor(DocumentsContract.buildDocumentUriUsingTree(arbol, doc), "r");
        if (p == null) throw new IOException("no se puede abrir");
        return p;
    }
    private Zip zip(Uri arbol, String doc) throws IOException { return new Zip(new ParcelFileDescriptor.AutoCloseInputStream(descriptor(arbol, doc)).getChannel()); }

    private void portada(String grupo, byte[] b) {
        File f = Catalogo.imagen(ctx, "portadas", grupo);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = Math.max(1, o.outWidth / 500);
        Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (m == null) return;
        try { FileOutputStream s = new FileOutputStream(f); try { m.compress(Bitmap.CompressFormat.JPEG, 88, s); } finally { s.close(); } } catch (IOException e) { f.delete(); }
    }

    /** Cruza lo que hay con lo que llevas leído y lo deja apuntado para el widget. */
    synchronized void progreso() {
        Map<String, List<Datos.Leido>> l = datos.leidos();
        Map<String, Long> tiempo = datos.porTitulo();
        for (Lec x : hay) {
            List<Datos.Leido> mio = l.containsKey(x.grupo) ? l.get(x.grupo) : new ArrayList<Datos.Leido>();
            x.ultima = 0;
            for (Datos.Leido d : mio) x.ultima = Math.max(x.ultima, d.cuando);
            if (x.k.equals("libro")) { libro(x, mio); continue; }
            for (int i = x.partes.size() - 1; i >= 0; i--) if (x.partes.get(i).doc == null) x.partes.remove(i);
            int leidas = 0, quedan = 0;
            for (Datos.Leido d : mio) {
                Parte p = null;
                for (Parte q : x.partes) if (q.clave.equals(d.parte)) p = q;
                if (p == null) { if (!d.hecho) continue; p = new Parte(); p.clave = d.parte; p.nombre = d.nombre; p.paginas = d.paginas; p.numero = Comic.parte(d.nombre + ".cbz").numero; x.partes.add(p); }
                p.leido = d.hecho; p.pos = d.hecho ? 0 : (int) Math.min(d.pos, Math.max(0, p.paginas - 1));
            }
            Collections.sort(x.partes, new Comparator<Parte>() { @Override public int compare(Parte a, Parte b) { int c = Double.compare(a.numero < 0 ? 1e9 : a.numero, b.numero < 0 ? 1e9 : b.numero); return c != 0 ? c : Comic.NATURAL.compare(a.nombre, b.nombre); } });
            x.hecho = 0; x.detalle = "Al día";
            for (int i = x.partes.size() - 1; i >= 0; i--) {
                Parte p = x.partes.get(i);
                if (p.leido) { x.hecho++; leidas += p.paginas; } else { leidas += p.pos; quedan += p.paginas - p.pos; x.detalle = p.nombre + (p.pos > 0 ? ", página " + (p.pos + 1) : ""); }
            }
            x.total = x.partes.size();
            Long t = tiempo.get("manga|" + x.titulo);
            x.quedaMs = quedan * (t == null || leidas < 20 ? 15000L : t / leidas);
        }
        datos.sincronizar(hay);
        for (Lec x : hay) if (x.k.equals("manga") && !Catalogo.imagen(ctx, "portadas", x.grupo).exists()) for (Parte p : x.partes) if (p.doc != null) {
            try { portada(x.grupo, pagina(Catalogo.nombre(p.doc), 0)); } catch (IOException e) { /* sin portada se ve la inicial */ }
            break;
        }
    }

    private void libro(Lec x, List<Datos.Leido> mio) {
        x.i = 0; x.f = 0; x.total = 100; x.hecho = 0;
        double letras = 0, llevo = 0;
        for (Datos.Leido d : mio) { x.i = (int) Math.min(d.pos, x.caps.size() - 1); x.f = Math.min(.9999, d.pos - x.i); if (d.hecho) x.hecho = 100; }
        for (int i = 0; i < x.caps.size(); i++) { int n = (Integer) x.caps.get(i)[1]; letras += n; if (i < x.i) llevo += n; else if (i == x.i) llevo += n * x.f; }
        if (x.hecho < 100) x.hecho = (int) Math.min(99, Math.round(llevo / letras * 100));
        x.quedaMs = x.hecho == 100 ? 0 : (long) ((letras - llevo) / 1300 * 60000);
        x.detalle = x.hecho == 100 ? "Leído" : x.hecho == 0 && x.ultima == 0 ? "Sin empezar" : x.hecho + " %";
    }

    // ---- Lo que pide el lector

    private Object[] abierto(String id, boolean manga) throws IOException {
        synchronized (abiertos) {
            Object[] o = abiertos.get(id);
            if (o != null) return o;
            String[] d = docs.get(id);
            if (d == null) throw new IOException("ya no está");
            if (Pdf.es(d[2])) o = new Object[] { new Pdf(descriptor(Uri.parse(d[0]), d[1])) };
            else { Zip z = zip(Uri.parse(d[0]), d[1]); o = new Object[] { z, manga ? Comic.paginas(z) : new Epub(z, sabidos(d[1])) }; }
            // Quedan abiertos los tres últimos. No se cierran a mano: puede haber una página leyéndose
            if (abiertos.size() >= 3) abiertos.remove(abiertos.keySet().iterator().next());
            abiertos.put(id, o);
            return o;
        }
    }

    /** Los capítulos de un libro, de cuando se miró la carpeta. Null si no están apuntados. */
    private List<Epub.Cap> sabidos(String doc) {
        JSONObject x = indice.optJSONObject(doc);
        JSONArray c = x == null ? null : x.optJSONArray("c");
        List<Epub.Cap> r = new ArrayList<Epub.Cap>();
        for (int i = 0; c != null && i < c.length(); i++) {
            JSONArray q = c.optJSONArray(i), a = q == null ? null : q.optJSONArray(2);
            if (a == null) return null;
            Epub.Cap k = new Epub.Cap();
            k.titulo = q.optString(0); k.letras = q.optInt(1);
            for (int n = 0; n < a.length(); n++) k.archivos.add(a.optString(n));
            r.add(k);
        }
        return r.isEmpty() ? null : r;
    }

    @SuppressWarnings("unchecked") byte[] pagina(String id, int n) throws IOException {
        Object[] o = abierto(id, true);
        if (o[0] instanceof Pdf) return ((Pdf) o[0]).leer(n);
        List<String> l = (List<String>) o[1];
        if (n < 0 || n >= l.size()) throw new IOException("no hay página " + n);
        return ((Zip) o[0]).leer(l.get(n));
    }

    byte[] imagen(String id, String ruta) throws IOException { return ((Epub) abierto(id, false)[1]).recurso(ruta); }

    /** Para partir bien las palabras al final de la línea. */
    String idioma(String grupo) {
        Lec l = buscar(grupo);
        try { return l == null || l.doc == null ? "" : ((Epub) abierto(Catalogo.nombre(l.doc), false)[1]).idioma; } catch (IOException e) { return ""; }
    }

    String capitulo(String grupo, int i) {
        Lec l = buscar(grupo);
        if (l == null || l.doc == null) return "<p>Este libro ya no está en el móvil.</p>";
        String id = Catalogo.nombre(l.doc);
        try {
            JSONArray r = new JSONArray();
            for (String[] p : ((Epub) abierto(id, false)[1]).partes(i)) { JSONArray x = new JSONArray(); for (String s : p) x.put(s.replace("\"@/", "\"libro/" + id + "/")); r.put(x); }
            return r.toString();
        }
        catch (IOException e) { return "<p>No se puede leer este capítulo: " + e.getMessage() + ".</p>"; }
    }

    JSONArray json(Ritmo ritmo) throws JSONException {
        JSONArray r = new JSONArray();
        Map<String, String> sentidos = datos.datos("sentido|"), solos = datos.datos(Catalogo.SENTIDO), vels = datos.datos("vel|");
        for (Lec l : hay) {
            double[] f = ritmo.estimar(l.k, l.titulo, l.quedaMs);
            JSONObject j = new JSONObject().put("g", l.grupo).put("k", l.k).put("t", l.titulo).put("d", l.detalle).put("autor", l.autor).put("vistos", l.hecho).put("total", l.total).put("quedan", l.total - l.hecho)
                    .put("ult", l.ultima).put("fin", (int) f[0]).put("rec", f[1]).put("nor", f[2]);
            JSONArray c = new JSONArray();
            if (l.k.equals("manga")) {
                for (Parte p : l.partes) c.put(new JSONArray().put(p.doc == null ? "" : Catalogo.nombre(p.doc)).put(p.nombre).put(p.paginas).put(p.pos).put(p.leido ? 1 : 0).put(p.clave));
                j.put("uni", l.uni).put("sen", sentidos.containsKey("sentido|" + l.grupo) ? sentidos.get("sentido|" + l.grupo) : solos.containsKey(Catalogo.SENTIDO + l.grupo) && !solos.get(Catalogo.SENTIDO + l.grupo).equals("?") ? solos.get(Catalogo.SENTIDO + l.grupo) : l.pdf ? "comic" : "manga");
            } else {
                for (Object[] x : l.caps) c.put(new JSONArray().put(x[0]).put(x[1]));
                String v = vels.containsKey("vel|" + l.grupo) ? vels.get("vel|" + l.grupo) : "";
                j.put("i", l.i).put("f", l.f).put("quedaMs", l.quedaMs).put("vels", new JSONArray(v.length() == 0 ? "[]" : "[" + v + "]"));
            }
            r.put(j.put("caps", c));
        }
        return r;
    }
}
