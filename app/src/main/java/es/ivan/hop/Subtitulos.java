package es.ivan.hop;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.FileInputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Subtítulos en español de SubDL, con tu clave gratuita. Se bajan con wifi, se colocan en su sitio y quedan junto al vídeo. */
final class Subtitulos {
    private Subtitulos() { }

    private static final String API = "https://api.subdl.com/api/v1/subtitles?", BAJAR = "https://dl.subdl.com";

    private static SharedPreferences ajustes(Context c) { return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE); }
    static String clave(Context c) { return ajustes(c).getString("subdl", ""); }

    /** Con el número de TMDB no hay dudas de título, algo que en anime falla mucho. */
    static String consulta(Ficha f, String clave, String tmdb) {
        try {
            return API + "api_key=" + clave + (tmdb.length() > 0 ? "&tmdb_id=" + tmdb : "&film_name=" + URLEncoder.encode(f.titulo, "UTF-8")) + "&type=" + (f.episodio() ? "tv&season_number=" + f.temporada + "&episode_number=" + f.capitulo : "movie" + (f.anio > 0 && tmdb.length() == 0 ? "&year=" + f.anio : ""))
                    + "&languages=ES&subs_per_page=30&unpack=1&client=custom_integration";
        } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    static JSONArray buscar(Context c, Ficha f, Datos datos) throws IOException, JSONException {
        Datos.Entrada e = f.episodio() ? datos.catalogo().get(f.grupo()) : null;
        Ficha otra = e == null ? null : Anime.otra(f, e.info.temporadas);
        String tmdb = datos.dato("tmdb|" + f.grupo(), "");
        JSONArray r = new JSONArray();
        IOException fallo = null;
        if (f.tipo.equals(Ficha.ANIME)) try { r = Anime.buscar(f, otra); } catch (IOException x) { fallo = x; } catch (JSONException x) { fallo = null; } // si esa web falla, queda la otra
        if (clave(c).length() == 0) { if (r.length() == 0 && fallo != null) throw new IOException("sin conexión"); return r; }
        JSONArray s = subdl(c, f, tmdb);
        if (s.length() == 0 && otra != null) s = subdl(c, otra, tmdb);
        for (int i = 0; i < s.length() && r.length() < 12; i++) r.put(s.getJSONObject(i));
        return r;
    }

    private static JSONArray subdl(Context c, Ficha f, String tmdb) throws IOException, JSONException {
        JSONObject r = new JSONObject(Red.pedir(consulta(f, clave(c), tmdb), null, "User-Agent", "Hop", "Accept", "application/json"));
        if (!r.optBoolean("status")) { String e = r.optString("error").toLowerCase(java.util.Locale.ROOT); if (e.contains("key")) throw new IOException("401"); return new JSONArray(); } // también contesta así cuando no conoce el título
        return ordenar(r, f, tmdb.length() > 0);
    }

    /** Delante los de la misma versión que tu archivo. Cada uno: {u: dirección, v: versión, sordos}. */
    static JSONArray ordenar(JSONObject r, Ficha f, boolean seguro) throws JSONException {
        String mio = " " + Nombres.normal(f.ruta.substring(f.ruta.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "")) + " ";
        // Si ninguno de los títulos que ha encontrado se llama así, es que ha entendido otra cosa
        JSONArray t = r.optJSONArray("results"), l = r.optJSONArray("subtitles");
        boolean es = seguro || t == null || t.length() == 0;
        for (int i = 0; !es && i < t.length(); i++) { String a = Nombres.normal(t.getJSONObject(i).optString("name")), b = Nombres.normal(f.titulo); es = a.equals(b) || (" " + a + " ").contains(" " + b + " ") || (" " + b + " ").contains(" " + a + " "); }
        final List<Object[]> o = new ArrayList<Object[]>();
        java.util.Set<String> ya = new java.util.HashSet<String>();
        for (int i = 0; es && l != null && i < l.length(); i++) {
            JSONObject s = l.getJSONObject(i);
            JSONArray d = s.optJSONArray("unpack_files");
            if (d == null || d.length() == 0) { if (f.episodio() && s.optInt("episode", f.capitulo) != f.capitulo) continue; meter(o, ya, mio, s.optString("url"), s, s); continue; }
            for (int k = 0; k < d.length(); k++) {
                JSONObject x = d.getJSONObject(k);
                if (f.episodio() && x.optInt("episode", -1) != f.capitulo && Nombres.leer("/x/" + x.optString("name")).capitulo != f.capitulo) continue;
                if (x.optString("language", "ES").toUpperCase(java.util.Locale.ROOT).matches("ES|SPA|SPANISH|")) meter(o, ya, mio, x.optString("url"), x, s);
            }
        }
        Collections.sort(o, new Comparator<Object[]>() { @Override public int compare(Object[] a, Object[] b) { return (Integer) b[0] - (Integer) a[0]; } });
        JSONArray s = new JSONArray();
        for (int i = 0; i < Math.min(12, o.size()); i++) s.put(o.get(i)[1]);
        return s;
    }

    private static void meter(List<Object[]> o, java.util.Set<String> ya, String mio, String u, JSONObject x, JSONObject s) throws JSONException {
        if (!u.matches("/?subtitle/[\\w./-]+") || u.contains("..") || !ya.add(u)) return;
        String v = x.optString("release_name", ""); if (v.length() == 0) v = s.optString("release_name", ""); if (v.length() == 0) v = x.optString("name", "");
        int comun = 0;
        for (String p : Nombres.normal(v).split(" ")) if (p.length() > 1 && mio.contains(" " + p + " ")) comun++;
        boolean sordos = x.optBoolean("hi") || s.optBoolean("hi");
        o.add(new Object[] { comun * 10 - (sordos ? 5 : 0) - o.size() / 10, new JSONObject().put("u", u.startsWith("/") ? u : "/" + u).put("v", v).put("sordos", sordos) });
    }

    /** Baja uno y saca el texto. Puede venir suelto o en un .zip con toda la temporada. */
    static List<Srt.Frase> bajar(String u, Ficha f) throws IOException {
        boolean anime = Anime.vale(u);
        if (!anime && (!u.matches("/subtitle/[\\w./-]+") || u.contains(".."))) throw new IOException("dirección rara");
        byte[] b = Red.leer(anime ? u : BAJAR + u, null, "User-Agent", "Hop");
        if (anime) b = Anime.abrir(b);
        if (b.length > 4 && b[0] == 'P' && b[1] == 'K') b = delZip(b, f);
        List<Srt.Frase> l = Srt.leer(Srt.texto(b));
        if (l.size() < 5) throw new IOException("vacío");
        return l;
    }

    static byte[] delZip(byte[] b, Ficha f) throws IOException {
        java.io.File t = java.io.File.createTempFile("sub", ".zip");
        try {
            java.io.FileOutputStream o = new java.io.FileOutputStream(t);
            try { o.write(b); } finally { o.close(); }
            Zip z = new Zip(new FileInputStream(t).getChannel());
            try {
                String mejor = null;
                for (Zip.Entrada e : z.entradas.values()) {
                    if (!Nombres.esSubtitulo(e.nombre)) continue;
                    if (f.episodio()) { Ficha x = Nombres.leer("/x/" + e.nombre.substring(e.nombre.lastIndexOf('/') + 1)); if (z.entradas.size() > 1 && x.capitulo != f.capitulo) continue; }
                    if (mejor == null || e.tam > z.entradas.get(mejor).tam) mejor = e.nombre;
                }
                if (mejor == null) throw new IOException("vacío");
                return z.leer(mejor);
            } finally { z.close(); }
        } finally { t.delete(); }
    }

    static String comprobar(Context c, String clave) {
        if (!clave.matches("[A-Za-z0-9_-]{16,80}")) return "Eso no parece la clave: son letras y números seguidos";
        try {
            JSONObject r = new JSONObject(Red.pedir(API + "api_key=" + clave + "&film_name=dune&type=movie&languages=ES", null, "User-Agent", "Hop", "Accept", "application/json"));
            if (!r.optBoolean("status") && r.optString("error").toLowerCase(java.util.Locale.ROOT).contains("key")) return "SubDL no acepta esa clave";
            ajustes(c).edit().putString("subdl", clave).putLong("subs_desde", System.currentTimeMillis()).remove("subs_espera").apply();
            return null;
        } catch (IOException e) { return error(e); }
        catch (JSONException e) { return "Respuesta de SubDL que no entiendo"; }
    }

    static String error(IOException e) {
        String m = String.valueOf(e.getMessage());
        return m.equals("401") || m.equals("403") ? "SubDL no acepta la clave" : m.equals("429") ? "Has llegado al límite de SubDL por hoy" : m.equals("vacío") ? "Ese archivo no trae subtítulos que se puedan leer" : m.matches("\\d{3}") ? "SubDL ha respondido con el error " + m : "No he podido conectar. Comprueba el wifi";
    }

    /** El subtítulo que ya tiene este vídeo vale si es tuyo, si está en español o si no dice en qué idioma está. */
    static boolean vale(String sub) {
        if (sub == null) return false;
        String n = sub.substring(sub.lastIndexOf('/') + 1);
        return n.contains(".hop.") || Nombres.espanol(n) || !(" " + Nombres.normal(n) + " ").matches(".* (en|eng|english|ingles|fr|fre|french|pt|por|br|portuguese|it|ita|italian|de|ger|german|ja|jpn|japanese) (sdh |cc |forced )?(srt|ass|ssa|vtt|ttml) ");
    }

    // ---- Colocarlo en su sitio

    /** Con qué comparar: los subtítulos que trae el vídeo y, si no hay, su sonido. Null si no se puede. */
    static boolean[] referencia(Context c, Ficha f, boolean sonido) {
        for (Mkv.Pista p : Dentro.pistas(c, f.archivo, true)) if (p.deTexto() && !p.forzados && p.frases.size() > 40) return Sincro.habla(p.frases);
        return sonido ? Dentro.oir(c, f.archivo) : null;
    }

    /** Baja el mejor. Con referencia prueba hasta tres y se queda el primero que encaje de verdad. Devuelve cómo ha quedado, o null si no hay ninguno. */
    private static String poner(Context c, Ficha f, JSONArray l, Fuentes fuentes, boolean[] ref) throws IOException, JSONException {
        List<Srt.Frase> primero = null;
        for (int i = 0; i < Math.min(ref == null ? 1 : 3, l.length()); i++) {
            List<Srt.Frase> s;
            try { s = bajar(l.getJSONObject(i).getString("u"), f); } catch (IOException e) { if ("vacío".equals(e.getMessage())) continue; throw e; }
            if (primero == null) primero = s;
            Sincro.Ajuste a = ref == null ? null : Sincro.buscar(ref, s);
            if (a != null) { guardar(fuentes, f, Srt.mover(s, a.escala, a.ms)); return "encaja"; }
        }
        if (primero == null) return null;
        guardar(fuentes, f, primero);
        return "sin comprobar";
    }

    static void guardar(Fuentes fuentes, Ficha f, List<Srt.Frase> l) throws IOException {
        String e = fuentes.ponerSubtitulo(f.ruta, Srt.escribir(l).getBytes("UTF-8"), "srt");
        if (e != null) throw new IOException(e);
    }

    static String elegido(Context c, Ficha f, String u, Fuentes fuentes, Datos datos) throws IOException, JSONException {
        String r = poner(c, f, new JSONArray().put(new JSONObject().put("u", u)), fuentes, referencia(c, f, true));
        if (r != null) datos.guardarDato("sub|" + f.clave(), r);
        return r;
    }

    /** Si el propio vídeo ya lleva español, hablado o escrito, no hace falta bajar nada. */
    private static boolean enEspanol(Context c, Ficha f) {
        if ((" " + Nombres.normal(f.ruta.substring(f.ruta.lastIndexOf('/') + 1)) + " ").matches(".* (castellano|spanish|espanol|latino|esp|spa) .*")) return true;
        for (Mkv.Pista p : Dentro.pistas(c, f.archivo, false)) if (p.espanol() && (p.tipo == 2 || p.deTexto() && !p.forzados)) return true;
        return Dentro.audioEspanol(c, f.archivo);
    }

    /**
     * Con wifi, baja lo que falta para que luego esté sin conexión. Primero lo siguiente de lo que tienes a medias y después el resto.
     * Se para si llega al límite del día y sigue al siguiente; lo que no encuentra lo vuelve a buscar a la semana.
     */
    static synchronized boolean repasar(Context c, Datos datos, Fuentes fuentes) {
        SharedPreferences a = ajustes(c);
        long ahora = System.currentTimeMillis();
        if (!a.getBoolean("subs_auto", true) || ahora < a.getLong("subs_espera", 0) || !Repaso.wifi(c)) return false;
        int puestos = 0, quedan = 0, sin = 0;
        String error = null;
        for (Ficha f : pendientes(datos.todo())) {
            if (!fuentes.alcanza(f.ruta)) continue;
            String antes = datos.dato("sub|" + f.clave(), "");
            if (antes.equals("no hace falta") || vale(fuentes.subtitulo(f.ruta))) continue;
            if (antes.startsWith("no|") && Long.parseLong(antes.substring(3)) > a.getLong("subs_desde", 0) && ahora - Long.parseLong(antes.substring(3)) < 7 * 86400000L) // lo que no apareció antes de tener clave se vuelve a buscar
                { sin++; continue; }
            if (error != null) { quedan++; continue; }
            if (clave(c).length() == 0 && !f.tipo.equals(Ficha.ANIME)) continue; // sin clave solo se puede buscar anime
            if (enEspanol(c, f)) { datos.guardarDato("sub|" + f.clave(), "no hace falta"); continue; }
            try {
                JSONArray l = buscar(c, f, datos);
                String r = l.length() == 0 ? null : poner(c, f, l, fuentes, referencia(c, f, true));
                datos.guardarDato("sub|" + f.clave(), r == null ? "no|" + ahora : r);
                if (r == null) sin++; else puestos++;
                Thread.sleep(1500); // sin prisa: su servicio limita las peticiones seguidas
            } catch (IOException e) {
                error = error(e); quedan++;
                if ("429".equals(e.getMessage())) a.edit().putLong("subs_espera", ahora + 20 * 3600000L).apply();
            } catch (JSONException e) { error = "Respuesta de SubDL que no entiendo"; quedan++; }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        a.edit().putString("subs_estado", quedan > 0 ? (quedan == 1 ? "Queda 1 vídeo" : "Quedan " + quedan + " vídeos") + " sin subtítulos. " + error : sin > 0 ? "Listo. " + sin + (sin == 1 ? " no está" : " no están") + " en español" : "Listo, no falta ninguno").apply();
        return puestos > 0;
    }

    /** Lo que no has visto, con lo que tienes entre manos delante y cada serie en su orden. */
    static List<Ficha> pendientes(List<Ficha> todas) {
        final java.util.Map<String, Long> ultima = new java.util.HashMap<String, Long>();
        for (Ficha f : todas) { Long u = ultima.get(f.grupo()); if (u == null || f.ultima > u) ultima.put(f.grupo(), f.ultima); }
        List<Ficha> l = new ArrayList<Ficha>();
        for (Ficha f : todas) if (f.archivo >= 0 && !f.visto) l.add(f);
        Collections.sort(l, new Comparator<Ficha>() {
            @Override public int compare(Ficha a, Ficha b) {
                int c = Long.compare(ultima.get(b.grupo()), ultima.get(a.grupo()));
                if (c == 0) c = a.grupo().compareTo(b.grupo());
                return c != 0 ? c : a.temporada != b.temporada ? a.temporada - b.temporada : a.capitulo - b.capitulo;
            }
        });
        return l;
    }
}
