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
    static String respaldo(Context c) { return ajustes(c).getString("opensubs", ""); }
    /** Qué se ha preguntado y qué han contestado en la última búsqueda, para saber por qué no sale uno. */
    static volatile String rastro = "";

    private static String consulta(String clave, String cual, Ficha f, boolean entera) {
        return API + "api_key=" + clave + cual + "&type=" + (f.episodio() ? "tv&season_number=" + f.temporada + (entera ? "&full_season=1" : "&episode_number=" + f.capitulo) : "movie") + "&languages=ES&subs_per_page=30&unpack=1&client=custom_integration";
    }

    /**
     * Las formas de preguntar por un vídeo, de la más segura a la menos: por su número de TMDB, por el de IMDb, con la otra numeración si es anime,
     * por sus nombres en otros idiomas y, si es un capítulo, dentro de la temporada entera. Cada una: {dirección, "si" es segura, "otra" numeración}.
     */
    static List<String[]> consultas(Ficha f, Ficha otra, String clave, String tmdb, String imdb, List<String> nombres) {
        List<String[]> r = new ArrayList<String[]>();
        String t = "&tmdb_id=" + tmdb, i = "&imdb_id=" + imdb;
        for (Ficha x : new Ficha[] { f, otra }) {
            if (x == null) continue;
            if (tmdb.length() > 0) r.add(new String[] { consulta(clave, t, x, false), "si", x == f ? "" : "otra" });
            if (imdb.length() > 0) r.add(new String[] { consulta(clave, i, x, false), "si", x == f ? "" : "otra" });
        }
        if (f.episodio() && tmdb.length() > 0) r.add(new String[] { consulta(clave, t, f, true), "si", "" });
        try {
            for (int n = 0; n < Math.min(3, nombres.size()); n++) {
                String q = "&film_name=" + URLEncoder.encode(nombres.get(n), "UTF-8") + (f.episodio() || f.anio == 0 ? "" : "&year=" + f.anio);
                r.add(new String[] { consulta(clave, q, f, false), "", "" });
                if (n == 0 && !f.episodio()) try { r.add(new String[] { consulta(clave, "&file_name=" + URLEncoder.encode(f.ruta.substring(f.ruta.lastIndexOf('/') + 1), "UTF-8"), f, false), "", "" }); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
                if (n == 0 && f.episodio() && tmdb.length() == 0) r.add(new String[] { consulta(clave, q, f, true), "", "" });
            }
        } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
        return r;
    }

    static JSONArray buscar(Context c, Ficha f, Datos datos) throws IOException, JSONException { return buscar(c, f, datos, false); }

    /** solo: nada más que en OpenSubtitles, que sí separa el español de España del latino. */
    private static JSONArray buscar(Context c, Ficha f, Datos datos, boolean solo) throws IOException, JSONException {
        if (clave(c).length() + respaldo(c).length() == 0) return new JSONArray();
        String g = f.grupo();
        Datos.Entrada e = f.episodio() ? datos.catalogo().get(g) : null;
        try { new Catalogo(c).identidad(g); } catch (IOException x) { /* se busca con lo que hay */ } catch (JSONException x) { /* igual */ }
        java.util.Set<String> n = new java.util.LinkedHashSet<String>();
        for (String x : datos.dato("nombres|" + g, "").split("\n")) if (x.length() > 0) n.add(x);
        n.add(f.titulo);
        List<String> nombres = new ArrayList<String>(n);
        Ficha otra = e == null ? null : Anime.otra(f, e.info.temporadas);
        String tmdb = datos.dato("tmdb|" + g, ""), imdb = datos.dato("imdb|" + g, "");
        StringBuilder cuenta = new StringBuilder("Buscado como " + nombres.get(0) + (f.anio > 0 ? " (" + f.anio + ")" : "") + (f.episodio() ? " " + f.etiqueta() : "") + (tmdb.length() > 0 ? ", TMDB " + tmdb : ", sin ficha en TMDB") + (imdb.length() > 0 ? ", " + imdb : "") + ". ");
        JSONArray r = new JSONArray();
        IOException fallo = null;
        try { if (!solo && clave(c).length() > 0) r = subdl(c, f, otra, tmdb, imdb, nombres, cuenta); }
        catch (IOException x) { fallo = x; cuenta.append("SubDL: ").append(error(x)).append(". "); }
        long ahora = System.currentTimeMillis();
        if (r.length() == 0 && respaldo(c).length() > 0 && ahora > ajustes(c).getLong("os_espera", 0)) {
            try {
                r = Opensubs.buscar(respaldo(c), f, tmdb, imdb, nombres, cuenta);
                if (r.length() == 0 && otra != null) r = Opensubs.buscar(respaldo(c), otra, tmdb, imdb, nombres, cuenta);
            } catch (IOException x) { // un respaldo que falla no puede parar lo demás
                boolean clave = String.valueOf(x.getMessage()).matches("401|403");
                cuenta.append("OpenSubtitles: ").append(clave ? "no acepta la clave" : "no contesta").append(". ");
                if (clave) ajustes(c).edit().putLong("os_espera", ahora + 20 * 3600000L).apply(); else if (fallo == null) fallo = new IOException("503");
            }
        }
        rastro = cuenta.toString().trim();
        if (r.length() == 0 && fallo != null) throw fallo;
        return r;
    }

    /** Cómo es lo que manda SubDL, para verlo si no se entiende. */
    static String muestra(JSONObject s) {
        JSONArray d = s.optJSONArray("unpack_files");
        JSONObject x = d == null ? null : d.optJSONObject(0);
        return s.optString("url", "sin dirección") + (x == null ? "" : " · " + x.optString("language") + " " + x.optString("url", "sin dirección"));
    }

    private static JSONArray subdl(Context c, Ficha f, Ficha otra, String tmdb, String imdb, List<String> nombres, StringBuilder cuenta) throws IOException, JSONException {
        JSONArray r = new JSONArray();
        int vistos = 0;
        String muestra = "";
        java.util.Set<String> pedidas = new java.util.HashSet<String>();
        for (String[] q : consultas(f, otra, clave(c), tmdb, imdb, nombres)) {
            if (r.length() > 0) break;
            JSONObject d = new JSONObject(Red.pedir(q[0], null, "User-Agent", "Hop", "Accept", "application/json"));
            if (!d.optBoolean("status")) { if (d.optString("error").toLowerCase(java.util.Locale.ROOT).contains("key")) throw new IOException("401"); continue; } // también contesta así cuando no conoce el título
            vistos += d.optJSONArray("subtitles") == null ? 0 : d.getJSONArray("subtitles").length();
            if (muestra.length() == 0 && d.optJSONArray("subtitles") != null && d.getJSONArray("subtitles").length() > 0) muestra = muestra(d.getJSONArray("subtitles").getJSONObject(0));
            r = ordenar(d, q[2].length() > 0 ? otra : f, q[1].length() > 0 ? null : nombres);
            // Solo contesta con los del primer título que se llama así. Si el tuyo es otro, se le pregunta por su número
            JSONArray t = d.optJSONArray("results");
            for (int i = 0; q[1].length() == 0 && r.length() == 0 && t != null && i < t.length() && pedidas.size() < 4; i++) {
                JSONObject x = t.getJSONObject(i);
                String sd = x.optString("sd_id").replaceAll("\\D", "");
                int anio = x.optInt("year");
                boolean es = false;
                for (String n : nombres) if (Nombres.normal(n).equals(Nombres.normal(x.optString("name")))) es = true;
                if (!es || sd.length() == 0 || f.anio > 0 && anio > 0 && Math.abs(anio - f.anio) > 1 || !pedidas.add(sd)) continue;
                JSONObject y = new JSONObject(Red.pedir(consulta(clave(c), "&sd_id=" + sd, f, false), null, "User-Agent", "Hop", "Accept", "application/json"));
                vistos += y.optJSONArray("subtitles") == null ? 0 : y.getJSONArray("subtitles").length();
                r = ordenar(y, f, null);
            }
        }
        cuenta.append("SubDL: ").append(vistos == 0 ? "ninguno en español" : vistos + " en español" + (r.length() == 0 ? ", ninguno vale para este [" + muestra + "]" : "")).append(". ");
        return r;
    }

    /** Delante los de la misma versión que tu archivo. Cada uno: {u: dirección, v: versión, sordos}. Nombres: con qué comparar el título, o null si se ha preguntado por su número. */
    static JSONArray ordenar(JSONObject r, Ficha f, List<String> nombres) throws JSONException {
        String mio = " " + Nombres.normal(f.ruta.substring(f.ruta.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "")) + " ";
        // Si ninguno de los títulos que ha encontrado se llama así, es que ha entendido otra cosa
        JSONArray t = r.optJSONArray("results"), l = r.optJSONArray("subtitles");
        boolean es = nombres == null || t == null || t.length() == 0;
        for (int i = 0; !es && i < t.length(); i++) for (String x : nombres) { String a = Nombres.normal(t.getJSONObject(i).optString("name")), b = Nombres.normal(x); if (b.length() > 0 && (a.equals(b) || (" " + a + " ").contains(" " + b + " ") || (" " + b + " ").contains(" " + a + " "))) es = true; }
        final List<Object[]> o = new ArrayList<Object[]>();
        java.util.Set<String> ya = new java.util.HashSet<String>();
        for (int i = 0; es && l != null && i < l.length(); i++) {
            JSONObject s = l.getJSONObject(i);
            JSONArray d = s.optJSONArray("unpack_files");
            int antes = o.size();
            if (d == null || d.length() == 0) { if (f.episodio() && s.optInt("episode", f.capitulo) != f.capitulo) continue; meter(o, ya, mio, s.optString("url"), s, s); continue; }
            for (int k = 0; k < d.length(); k++) {
                JSONObject x = d.getJSONObject(k);
                if (f.episodio() && x.optInt("episode", -1) != f.capitulo && Nombres.leer("/x/" + x.optString("name")).capitulo != f.capitulo) continue;
                if (x.optString("language", "ES").toUpperCase(java.util.Locale.ROOT).matches("(ES|SPA|SPANISH|LA|LAT)([-_ ].*)?|")) meter(o, ya, mio, x.optString("url"), x, s);
            }
            if (o.size() == antes && !f.episodio()) meter(o, ya, mio, s.optString("url"), s, s); // si los sueltos no se entienden, el paquete entero
        }
        Collections.sort(o, new Comparator<Object[]>() { @Override public int compare(Object[] a, Object[] b) { return (Integer) b[0] - (Integer) a[0]; } });
        JSONArray s = new JSONArray();
        for (int i = 0; i < Math.min(12, o.size()); i++) s.put(o.get(i)[1]);
        return s;
    }

    /**
     * La dirección de descarga, venga como venga: entera, a medias, con espacios o sin ella pero con el número del subtítulo. Null si no es de SubDL.
     * Las de siempre se quedan cortas, "/subtitle/1-1.zip".
     */
    static String direccion(String u) {
        u = u == null ? "" : u.trim().replaceFirst("^//", "https://").replaceFirst("(?i)^http://", "https://");
        if (u.length() == 0 || u.equals("null") || u.contains("..") || u.contains("\\")) return null;
        if (!u.matches("(?i)[a-z][a-z0-9+.-]*:.*")) u = BAJAR + (u.startsWith("/") ? "" : "/") + u;
        if (!u.matches("(?i)https://([a-z0-9-]+\\.)*subdl\\.com/[^@]+")) return null;
        StringBuilder r = new StringBuilder();
        for (char c : u.toCharArray()) {
            if (c > 32 && c < 127 && "\"<>^`{|}[]".indexOf(c) < 0) { r.append(c); continue; }
            try { r.append(URLEncoder.encode(String.valueOf(c), "UTF-8").replace("+", "%20")); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
        }
        return r.toString().startsWith(BAJAR + "/") ? r.substring(BAJAR.length()) : r.toString();
    }

    private static void meter(List<Object[]> o, java.util.Set<String> ya, String mio, String cual, JSONObject x, JSONObject s) throws JSONException {
        String u = direccion(cual), n = s.optString("n_id");
        if (u == null && x == s && n.matches("[\\w-]+") && !n.equals("null")) u = "https://api.subdl.com/api/v2/subtitles/" + n + "/download";
        if (u == null || !ya.add(u)) return;
        String v = x.optString("release_name", ""); if (v.length() == 0) v = s.optString("release_name", ""); if (v.length() == 0) v = x.optString("name", "");
        int comun = 0;
        for (String p : Nombres.normal(v).split(" ")) if (p.length() > 1 && mio.contains(" " + p + " ")) comun++;
        boolean sordos = x.optBoolean("hi") || s.optBoolean("hi");
        o.add(new Object[] { comun * 10 - (sordos ? 5 : 0) - o.size() / 10 + (x.optString("language").toUpperCase(java.util.Locale.ROOT).matches("LAT?([-_ ].*)?") ? -60 : Nombres.region(v + " " + x.optString("name")) * 30), new JSONObject().put("u", u).put("v", v).put("sordos", sordos) });
    }

    /** Baja uno y saca el texto. Puede venir suelto o en un .zip con toda la temporada. */
    static List<Srt.Frase> bajar(Context c, String u, Ficha f) throws IOException {
        boolean os = u.matches("os:\\d+");
        String d = os ? u : direccion(u);
        if (d == null) throw new IOException("dirección rara");
        if (d.startsWith("/")) d = BAJAR + d;
        byte[] b = os ? Opensubs.bajar(respaldo(c), u) : d.startsWith("https://api.") ? Red.leer(d, null, "User-Agent", "Hop", "x-api-key", clave(c)) : Red.leer(d, null, "User-Agent", "Hop");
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

    static String ponerRespaldo(Context c, String clave) {
        String e = Opensubs.comprobar(clave);
        if (e == null) ajustes(c).edit().putString("opensubs", clave).putLong("subs_desde", System.currentTimeMillis()).remove("os_espera").apply();
        return e;
    }

    static String error(IOException e) {
        String m = String.valueOf(e.getMessage());
        return m.equals("401") || m.equals("403") ? "SubDL no acepta la clave" : m.equals("406") ? "Has llegado al límite de OpenSubtitles por hoy" : m.equals("429") ? "Has llegado al límite de SubDL por hoy" : m.equals("vacío") ? "Ese archivo no trae subtítulos que se puedan leer" : m.matches("\\d{3}") ? "SubDL ha respondido con el error " + m : "No he podido conectar. Comprueba el wifi";
    }

    /** El subtítulo que ya tiene este vídeo vale si lo ha puesto Hop o si lo que dice está en español. */
    static boolean vale(String sub, Fuentes fuentes) {
        if (sub == null) return false;
        String n = sub.substring(sub.lastIndexOf('/') + 1);
        if (n.contains(".hop.")) return true;
        if (Nombres.carteles(n)) return false;
        try { return Srt.espanol(Srt.leer(Srt.texto(fuentes.leer(sub)))); }
        catch (IOException e) { return Nombres.espanol(n); }
        catch (RuntimeException e) { return false; } // ni siquiera se puede leer
    }

    // ---- Colocarlo en su sitio

    /** Está puesto, pero no se sabe si va a tiempo: se mira la primera vez que abres el vídeo. */
    private static final String DUDA = "por comprobar";

    /** Baja el primero que se pueda leer y lo pone ya. Si encaja se mira después, que hay que escuchar la peli entera. Devuelve cómo ha quedado, o null si no hay ninguno. */
    private static String poner(Context c, Ficha f, JSONArray l, Fuentes fuentes, Datos datos) throws IOException, JSONException { return poner(c, f, l, fuentes, datos, -1); }

    /** Casi ninguno dice si es latino, así que se leen varios y se queda el primero que sea de España. minimo: lo menos que vale, como en Srt.region. */
    private static String poner(Context c, Ficha f, JSONArray l, Fuentes fuentes, Datos datos, int minimo) throws IOException, JSONException {
        IOException fallo = null;
        List<Srt.Frase> mejor = null;
        int es = -2, cual = 0;
        for (int vuelta = 0; vuelta < 2 && es < 1; vuelta++) {
            JSONArray q = l;
            if (vuelta == 1) {
                if (minimo < -1 || l.length() > 0 && l.getJSONObject(0).getString("u").startsWith("os:") || respaldo(c).length() == 0 || System.currentTimeMillis() < ajustes(c).getLong("os_espera", 0)) break;
                try { q = buscar(c, f, datos, true); } catch (IOException e) { break; } // ya hay con qué seguir
            }
            for (int i = 0, leidos = 0; i < q.length() && leidos < (vuelta == 0 ? 6 : 2) && es < 1; i++) {
                if (vuelta == 1 && q.getJSONObject(i).optString("v").contains("Latino")) continue;
                List<Srt.Frase> s;
                try { s = bajar(c, q.getJSONObject(i).getString("u"), f); leidos++; }
                catch (IOException e) {
                    if ("406".equals(e.getMessage())) ajustes(c).edit().putLong("os_espera", System.currentTimeMillis() + 20 * 3600000L).apply();
                    if (mejor != null || vuelta == 1) break; // el que ya se ha leído vale
                    if (e.getMessage() == null || !e.getMessage().matches("vacío|40[34]|410|5\\d\\d")) throw e;
                    if (!e.getMessage().equals("vacío")) fallo = e;
                    continue; // ese archivo falla: el siguiente
                }
                int r = Srt.espanol(s) ? Srt.region(s) : -2;
                if (mejor == null || r > es) { mejor = s; es = r; cual = vuelta == 0 ? i : l.length(); }
            }
        }
        if (mejor != null && es >= minimo || mejor != null && minimo < 0) {
            guardar(fuentes, f, mejor);
            JSONArray otros = new JSONArray();
            for (int k = cual + 1; k < Math.min(cual + 3, l.length()); k++) otros.put(l.get(k));
            datos.guardarDato("otros|" + f.clave(), otros.toString());
            return DUDA;
        }
        if (mejor != null) return null;
        if (fallo != null) throw fallo; // no se ha podido bajar, que no es lo mismo que no haberlo
        return null;
    }

    private static final String REVISAR = "revisar", REGION = "region|";

    private static boolean latino(String sub, Fuentes fuentes) {
        try { return Srt.region(Srt.leer(Srt.texto(fuentes.leer(sub)))) < 0; } catch (IOException e) { return false; } catch (RuntimeException e) { return false; }
    }
    private static boolean latinoDentro(Context c, Ficha f) {
        boolean r = false;
        for (Mkv.Pista p : Dentro.pistas(c, f.archivo, false)) if (p.espanol() && p.deTexto() && !p.carteles()) { if (p.region() >= 0) return false; r = true; }
        return r;
    }

    /** Si Hop había movido este subtítulo más de unos segundos, vuelve a poner el original. */
    private static boolean comoVenia(Context c, Ficha f, JSONArray l, Fuentes fuentes, Datos datos) throws IOException, JSONException {
        String k = "sub|" + f.clave(), sub = fuentes.subtitulo(f.ruta);
        List<Srt.Frase> esta = Srt.leer(Srt.texto(fuentes.leer(sub)));
        for (int i = 0; i < Math.min(4, l.length()); i++) {
            List<Srt.Frase> s;
            try { s = bajar(c, l.getJSONObject(i).getString("u"), f); } catch (IOException e) { if (String.valueOf(e.getMessage()).matches("vacío|40[34]|410|5\\d\\d")) continue; throw e; }
            long m = Sincro.movido(s, esta);
            if (m < 0) continue;
            if (!datos.dato(k, "").equals(REVISAR)) return false; // lo has cambiado tú mientras tanto
            if (m > Sincro.POCO) guardar(fuentes, f, s);
            datos.guardarDato(k, m > Sincro.POCO ? DUDA : "encaja");
            return m > Sincro.POCO;
        }
        datos.guardarDato(k, "encaja"); // no aparece el original: se queda
        return false;
    }

    /**
     * Compara el subtítulo con unos trozos del vídeo, en menos de cinco segundos, y si va desfasado unos pocos segundos lo deja recolocado para siempre. Si parece que es más, no lo toca. Si no es de tu versión prueba los otros que había.
     * Se hace una sola vez, al empezar a verlo. Devuelve si ha cambiado algo; si se interrumpe, queda para la próxima.
     */
    static boolean comprobar(Context c, Ficha f, Datos datos, Fuentes fuentes) {
        String k = "sub|" + f.clave(), sub = fuentes.subtitulo(f.ruta), como = "sin comprobar";
        if (sub == null || !datos.dato(k, "").equals(DUDA)) return false;
        boolean cambia = false;
        long desde = System.currentTimeMillis();
        List<Sincro.Muestra> vistas = new ArrayList<Sincro.Muestra>();
        try {
            JSONArray otros = new JSONArray(datos.dato("otros|" + f.clave(), "[]"));
            int region = -2;
            for (int i = -1; i < otros.length() && (i < 0 || System.currentTimeMillis() - desde < Dentro.PRISA); i++) {
                List<Srt.Frase> s = i < 0 ? Srt.leer(Srt.texto(fuentes.leer(sub))) : bajar(c, otros.getJSONObject(i).getString("u"), f);
                if (i < 0) region = Srt.region(s); else if (Srt.region(s) < region) continue; // no se cambia uno de España por uno latino
                Sincro.Ajuste a = Dentro.deprisa(c, f.archivo, s, -1, vistas);
                if (Thread.currentThread().isInterrupted()) return false;
                if (a == null || !Sincro.poco(a, s)) continue; // ni idea, o tanto que no es de fiar: se queda como venía
                if (!datos.dato(k, "").equals(DUDA)) return false; // lo has movido tú mientras tanto
                como = "encaja";
                cambia = i >= 0 || a.escala != 1 || Math.abs(a.ms) >= 100;
                if (cambia) guardar(fuentes, f, Srt.mover(s, a.escala, a.ms));
                break;
            }
        } catch (IOException e) { if (Thread.currentThread().isInterrupted()) return false; } catch (JSONException e) { /* se queda el que estaba */ }
        if (datos.dato(k, "").equals(DUDA)) datos.guardarDato(k, como);
        return cambia;
    }

    static void guardar(Fuentes fuentes, Ficha f, List<Srt.Frase> l) throws IOException {
        String e = fuentes.ponerSubtitulo(f.ruta, Srt.escribir(l).getBytes("UTF-8"), "srt");
        if (e != null) throw new IOException(e);
    }

    static String elegido(Context c, Ficha f, String u, Fuentes fuentes, Datos datos) throws IOException, JSONException {
        String r = poner(c, f, new JSONArray().put(new JSONObject().put("u", u)), fuentes, datos, -2); // lo has elegido tú: vale el que sea
        if (r != null) datos.guardarDato("sub|" + f.clave(), r);
        return r;
    }

    /** "sub" si ya tiene subtítulos en español, sueltos o dentro del vídeo; "audio" si lo que está en español es el sonido; vacío si nada. */
    static String tiene(Context c, Ficha f, Fuentes fuentes) {
        if (vale(fuentes.subtitulo(f.ruta), fuentes)) return "sub";
        for (Mkv.Pista p : Dentro.pistas(c, f.archivo, false)) if (p.espanol() && p.deTexto() && !p.carteles()) return "sub";
        return enEspanol(c, f) ? "audio" : "";
    }

    /** Si el propio vídeo ya lleva español no hace falta bajar nada: subtítulos enteros, o el audio que suena al abrirlo. Un doblaje en la segunda pista no cuenta. */
    private static boolean enEspanol(Context c, Ficha f) {
        for (Mkv.Pista p : Dentro.pistas(c, f.archivo, false)) if (p.espanol() && p.deTexto() && !p.carteles()) return true;
        String a = Dentro.primerAudio(c, f.archivo).toLowerCase(java.util.Locale.ROOT);
        if (a.matches("(es|spa|esp)([-_].*)?")) return true;
        if (!a.matches("|und|eng?")) return false; // sin idioma puesto, muchos salen como inglés: ahí manda el nombre
        return (" " + Nombres.normal(f.ruta.substring(f.ruta.lastIndexOf('/') + 1)) + " ").matches(".* (castellano|spanish|espanol|latino|esp|spa) .*");
    }

    /**
     * Con wifi, baja lo que falta para que luego esté sin conexión. Primero lo siguiente de lo que tienes a medias y después el resto.
     * Se para si llega al límite del día y sigue al siguiente; cada vídeo se busca una sola vez: lo que no apareció, solo si lo pides.
     */
    interface Paso { void va(String s); }
    /** Has pulsado Actualizar información: lo automático se aparta. */
    static volatile boolean pedido;

    /** Olvida las esperas: lo que no apareció o quedó a medias se busca otra vez ahora. */
    static void yaMismo(Context c) { ajustes(c).edit().putLong("subs_desde", System.currentTimeMillis()).remove("subs_espera").remove("os_espera").apply(); }

    static boolean repasar(Context c, Datos datos, Fuentes fuentes) { return repasar(c, datos, fuentes, null); }

    /** Con paso, porque lo has pedido tú: busca aunque lo automático esté apagado. */
    static synchronized boolean repasar(Context c, Datos datos, Fuentes fuentes, Paso paso) {
        SharedPreferences a = ajustes(c);
        long ahora = System.currentTimeMillis();
        if (paso == null && !a.getBoolean("subs_auto", true) || ahora < a.getLong("subs_espera", 0) || !Repaso.wifi(c)) return false;
        // La búsqueda ha mejorado: lo que no apareció con la de antes se vuelve a buscar
        if (a.getInt("subs_modo", 0) < 4) a.edit().putInt("subs_modo", 4).putLong("subs_desde", ahora).apply();
        // Hasta la 1.21 se movían solos por mucho que fuera: esos se comparan con el original
        if (a.getInt("subs_modo", 0) < 5) {
            for (java.util.Map.Entry<String, String> e : datos.datos("sub|").entrySet()) if (e.getValue().equals("encaja")) datos.guardarDato(e.getKey(), REVISAR);
            a.edit().putInt("subs_modo", 5).apply();
        }
        // Hasta la 1.26 cualquier subtítulo que no dijera su idioma se daba por bueno
        if (a.getInt("subs_modo", 0) < 6) {
            for (java.util.Map.Entry<String, String> e : datos.datos("sub|").entrySet()) if (e.getValue().equals("ya estaba") || e.getValue().equals("no hace falta")) datos.guardarDato(e.getKey(), "");
            a.edit().putInt("subs_modo", 6).apply();
        }
        // Hasta la 1.37 no distinguía el español latino: se miran los que puso
        if (a.getInt("subs_modo", 0) < 7) {
            for (java.util.Map.Entry<String, String> e : datos.datos("sub|").entrySet()) if (e.getValue().equals("no hace falta")) datos.guardarDato(e.getKey(), ""); else if (e.getValue().length() > 0 && !e.getValue().startsWith("no|") && !e.getValue().equals(REVISAR) && !e.getValue().startsWith(REGION)) datos.guardarDato(e.getKey(), REGION + e.getValue());
            a.edit().putInt("subs_modo", 7).apply();
        }
        int puestos = 0, quedan = 0, sin = 0, seguidos = 0;
        boolean para = false;
        String error = null;
        List<Ficha> l0 = pendientes(datos.todo());
        if (paso == null && !hayNuevos(l0, datos.datos("sub|"), a.getLong("subs_desde", 0))) return false;
        int van = 0;
        for (Ficha f : l0) {
            if (paso == null && pedido) return puestos > 0;
            van++;
            if (!fuentes.alcanza(f.ruta)) continue;
            String antes = datos.dato("sub|" + f.clave(), "");
            if (paso == null && antes.equals("no hace falta")) continue;
            boolean revisa = antes.equals(REVISAR);
            if (antes.startsWith(REGION) || paso != null && antes.length() > 0 && !antes.startsWith("no") && !revisa) {
                String era = antes.startsWith(REGION) ? antes.substring(REGION.length()) : antes, suyo = fuentes.subtitulo(f.ruta);
                if (suyo == null || !suyo.contains(".hop.") || !latino(suyo, fuentes)) {
                    if (!era.equals(antes)) datos.guardarDato("sub|" + f.clave(), era);
                    if (paso == null || vale(suyo, fuentes)) continue;
                    antes = era; revisa = antes.equals(REVISAR);
                } else {
                if (para || clave(c).length() + respaldo(c).length() == 0) continue;
                if (paso != null) paso.va("Subtítulos de España: " + f.titulo + (f.episodio() ? " " + f.etiqueta() : ""));
                try {
                    String r = poner(c, f, buscar(c, f, datos), fuentes, datos, 1);
                    datos.guardarDato("sub|" + f.clave(), r == null ? era : r);
                    if (r != null) puestos++;
                    seguidos = 0;
                    Thread.sleep(paso == null ? 1500 : 400);
                } catch (IOException e) {
                    para = String.valueOf(e.getMessage()).matches("401|403|429") || ++seguidos >= 3;
                    if ("429".equals(e.getMessage())) a.edit().putLong("subs_espera", ahora + 20 * 3600000L).apply();
                } catch (JSONException e) { datos.guardarDato("sub|" + f.clave(), era); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
                continue;
                }
            }
            if (paso == null && antes.length() > 0 && !revisa && !antes.startsWith("no|")) continue; // ya se hizo
            if (vale(fuentes.subtitulo(f.ruta), fuentes)) { if (antes.length() == 0) datos.guardarDato("sub|" + f.clave(), "ya estaba"); if (!revisa || para) continue; } else revisa = false;
            if (antes.startsWith("no|") && Long.parseLong(antes.substring(3)) > a.getLong("subs_desde", 0)) // lo que no apareció antes de tener clave se vuelve a buscar
                { sin++; continue; }
            if (para) { quedan++; continue; }
            if (clave(c).length() + respaldo(c).length() == 0) continue;
            if (paso != null) paso.va("Subtítulos: " + f.titulo + (f.episodio() ? " " + f.etiqueta() : "") + " (" + van + " de " + l0.size() + ")");
            boolean suyos = !revisa && latinoDentro(c, f); // lleva subtítulos, pero latinos: solo se cambian por unos de España
            if (!revisa && !suyos && enEspanol(c, f)) { datos.guardarDato("sub|" + f.clave(), "no hace falta"); continue; }
            try {
                JSONArray l = buscar(c, f, datos);
                if (revisa) { if (comoVenia(c, f, l, fuentes, datos)) puestos++; seguidos = 0; Thread.sleep(paso == null ? 1500 : 400); continue; }
                String r = l.length() == 0 ? null : poner(c, f, l, fuentes, datos, suyos ? 1 : -1);
                datos.guardarDato("sub|" + f.clave(), r != null ? r : suyos ? "no hace falta" : "no|" + ahora);
                seguidos = 0;
                if (r == null && suyos) { } else if (r == null) sin++; else puestos++;
                Thread.sleep(paso == null ? 1500 : 400); // sin prisa: su servicio limita las peticiones seguidas
            } catch (IOException e) {
                error = error(e); if (!revisa) quedan++;
                if ("406".equals(e.getMessage())) { a.edit().putLong("os_espera", ahora + 20 * 3600000L).apply(); continue; } // se acabó el respaldo por hoy; SubDL sigue
                // Un vídeo que falla no puede dejar sin buscar a los demás. Se para solo si el fallo es de la clave, del límite o de la conexión
                para = String.valueOf(e.getMessage()).matches("401|403|429") || ++seguidos >= 3;
                if ("429".equals(e.getMessage())) a.edit().putLong("subs_espera", ahora + 20 * 3600000L).apply();
            } catch (JSONException e) { error = "Respuesta de SubDL que no entiendo"; quedan++; }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        a.edit().putString("subs_estado", quedan > 0 ? (quedan == 1 ? "Queda 1 vídeo" : "Quedan " + quedan + " vídeos") + " sin subtítulos. " + error : sin > 0 ? "Listo. " + sin + (sin == 1 ? " no está" : " no están") + " en español" : "Listo, no falta ninguno").apply();
        return puestos > 0;
    }

    /** Si hay algún vídeo por el que aún no se ha preguntado. */
    static boolean hayNuevos(List<Ficha> l, java.util.Map<String, String> sabido, long desde) {
        for (Ficha f : l) {
            String s = sabido.get("sub|" + f.clave());
            if (s == null || s.length() == 0 || s.equals(REVISAR) || s.startsWith(REGION) || s.startsWith("no|") && Long.parseLong(s.substring(3)) <= desde) return true;
        }
        return false;
    }

    /** Lo que no has visto, con lo que tienes entre manos delante y cada serie en su orden. */
    static List<Ficha> pendientes(List<Ficha> todas) {
        final java.util.Map<String, Long> ultima = new java.util.HashMap<String, Long>();
        for (Ficha f : todas) { Long u = ultima.get(f.grupo()); if (u == null || f.ultima > u) ultima.put(f.grupo(), f.ultima); }
        List<Ficha> l = new ArrayList<Ficha>();
        for (Ficha f : todas) if (f.archivo >= 0 && !f.visto && !f.tipo.equals(Ficha.YOUTUBE)) l.add(f);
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
