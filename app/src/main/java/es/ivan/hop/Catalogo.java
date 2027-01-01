package es.ivan.hop;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.Map;

/** Portadas y datos: TMDB para series, anime y pelis; AniList para manga. Se guarda todo para verlo sin conexión. */
final class Catalogo {
    private static final String TMDB = "https://api.themoviedb.org/3/";
    private static final long SEMANA = 7 * 86400000L;

    private final Context ctx;
    private final Datos datos;
    private final SharedPreferences ajustes;

    Catalogo(Context c) {
        ctx = c.getApplicationContext();
        datos = Datos.de(ctx);
        ajustes = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
    }

    static File imagen(Context c, String cual, String grupo) {
        File d = new File(c.getFilesDir(), cual);
        d.mkdirs();
        return new File(d, nombre(grupo) + ".jpg");
    }

    /** Nombre de archivo fijo y corto para cada título. */
    static String nombre(String grupo) {
        long h = 1125899906842597L;
        for (int i = 0; i < grupo.length(); i++) h = 31 * h + grupo.charAt(i);
        return Long.toHexString(h);
    }

    String clave() { return ajustes.getString("tmdb", ""); }

    /** Null si la clave vale; si no, qué ha pasado. */
    String comprobar(String clave) {
        if (!clave.matches("[0-9a-fA-F]{32}")) return "Esa no es: la clave tiene 32 letras y números";
        try {
            Red.pedir(TMDB + "configuration?api_key=" + clave, null);
            ajustes.edit().putString("tmdb", clave).remove("catalogo_error").apply();
            return null;
        } catch (IOException e) {
            return "401".equals(e.getMessage()) ? "TMDB dice que esa clave no vale. Si es nueva, espera unos minutos" : "No he podido conectar. Comprueba el wifi";
        }
    }

    /** Busca solo lo nuevo, una vez: lo que ya tiene datos no se vuelve a preguntar si no lo pides. Sin wifi no hace nada. Se para en el primer fallo de red. Devuelve si ha cambiado algo. */
    boolean actualizar(Datos.Foto x) { return actualizar(x, null); }

    /** Con paso, porque lo has pedido tú: mira todo otra vez aunque sea reciente. */
    synchronized boolean actualizar(Datos.Foto x, Subtitulos.Paso paso) {
        if (!ajustes.getBoolean("catalogo", true) || paso == null && !Repaso.wifi(ctx)) return false;
        boolean algo = false;
        long ahora = System.currentTimeMillis();
        boolean todos = paso != null || ajustes.getInt("catalogo_modo", 0) < 3;
        int van = 0; // han cambiado los datos que se piden: se vuelven a mirar una vez
        try {
            algo = sentidos(x, paso != null);
            if (clave().length() > 0) for (Obra o : x.obras) {
                if (o.tipo.equals(Ficha.YOUTUBE)) continue;
                if (paso == null && Subtitulos.pedido) return algo;
                pedida = paso != null;
                if (paso != null) paso.va("Datos: " + o.titulo + " (" + ++van + " de " + x.obras.size() + ")");
                Datos.Entrada e = x.catalogo.get(o.grupo);
                if (!todos && e != null && !conNuevos(o, e.mirado)) continue;
                video(o, e);
                algo = true;
            }
            for (Obra o : x.obras) algo |= miniatura(o, paso);
            for (Datos.Leyendo l : x.leyendo) {
                if (!l.categoria.equals("manga")) continue;
                Datos.Entrada e = x.catalogo.get(manga(l.titulo));
                if (e != null && (paso == null || ahora - e.mirado < 8 * SEMANA)) continue;
                manga(l);
                algo = true;
                try { Thread.sleep(2500); } catch (InterruptedException i) { Thread.currentThread().interrupt(); break; } // AniList limita las peticiones por minuto
            }
            ajustes.edit().putInt("catalogo_modo", 3).remove("catalogo_error").putLong("catalogo_fecha", ahora).apply();
        } catch (IOException e) {
            String m = String.valueOf(e.getMessage());
            // Sin conexión es lo normal fuera de casa: no es un error que haya que enseñar
            if (m.matches("\\d{3}")) ajustes.edit().putString("catalogo_error", m.equals("401") ? "TMDB ya no acepta la clave" : "El catálogo ha respondido con el error " + m).apply();
        } catch (JSONException e) {
            ajustes.edit().putString("catalogo_error", "Respuesta del catálogo que no entiendo").apply();
        }
        return algo;
    }

    /** Si has metido capítulos desde la última vez: entonces sí conviene saber cuántos han salido ya. */
    static boolean conNuevos(Obra o, long mirado) {
        for (Ficha f : o.caps) if (f.archivo >= 0 && f.episodio() && f.anadido > mirado) return true;
        return false;
    }

    static String manga(String titulo) { return "m|" + Nombres.normal(titulo); }

    /** Lo lento va aparte: AniList deja preguntar poco y cada anime son varias preguntas. */
    synchronized boolean temporadas(Datos.Foto x, Subtitulos.Paso paso) {
        if (paso == null && !Repaso.wifi(ctx)) return false;
        boolean algo = false;
        Map<String, String> japones = datos.datos("japones|"); // anime por mirar en AniList: su título original
        int van = 0, son = 0;
        for (String s : japones.values()) if (s.length() > 0) son++;
        for (Obra o : x.obras) {
            String t = japones.get("japones|" + o.grupo);
            if (t == null || t.length() == 0) continue;
            if (paso == null && Subtitulos.pedido || Thread.currentThread().isInterrupted()) return algo;
            if (paso != null) paso.va("Temporadas: " + o.titulo + " (" + ++van + " de " + son + ")");
            String a = porTemporadas(t);
            if (a == null) continue; // no ha contestado: queda para otra vez
            datos.guardarDato("japones|" + o.grupo, "");
            if (a.length() == 0) continue;
            datos.guardarDato("anilist|" + o.grupo, System.currentTimeMillis() + "|" + a);
            datos.temporadas(o.grupo, a);
            algo = true;
        }
        return algo;
    }

    /** De una peli bajada de YouTube que TMDB no conoce, la miniatura que tiene allí. Se busca una vez. */
    private boolean miniatura(Obra o, Subtitulos.Paso paso) {
        if (!o.tipo.equals(Ficha.PELI) || imagen(ctx, "portadas", o.grupo).exists() || imagen(ctx, "fondos", o.grupo).exists()) return false;
        Ficha f = deYoutube(o);
        if (f == null || f.duracion <= 0 || paso == null && datos.dato("miniatura|" + o.grupo, "").length() > 0) return false;
        try {
            for (String u : Youtube.miniaturas(Nombres.youtube(f.ruta).titulo, f.duracion)) {
                try { bajar(u, null, imagen(ctx, "fondos", o.grupo)); return true; }
                catch (IOException e) { if (!"404".equals(e.getMessage())) throw e; } // esa medida no la tiene
            }
            datos.guardarDato("miniatura|" + o.grupo, "no");
        } catch (IOException e) { if (String.valueOf(e.getMessage()).matches("4\\d\\d")) datos.guardarDato("miniatura|" + o.grupo, "no"); } // sin conexión se prueba otro día
        catch (JSONException e) { datos.guardarDato("miniatura|" + o.grupo, "no"); }
        return false;
    }

    private static Ficha deYoutube(Obra o) { for (Ficha f : o.caps) if (f.archivo >= 0 && Nombres.deYoutube(f.ruta)) return f; return null; }

    private void video(Obra o, Datos.Entrada previa) throws IOException, JSONException {
        boolean serie = o.grupo.startsWith("s|");
        String q = TMDB + "search/" + (serie ? "tv" : "movie") + "?language=es-ES&api_key=" + clave() + "&query=" + URLEncoder.encode(o.titulo, "UTF-8");
        JSONArray l = new JSONObject(Red.pedir(q + (o.anio > 0 && !serie ? "&year=" + o.anio : ""), null)).getJSONArray("results");
        if (l.length() == 0) { datos.catalogo(o.grupo, new ContentValues()); return; }
        // El primero que se llame igual; si ninguno, el que TMDB pone primero
        JSONObject r = null;
        String t = Nombres.normal(o.titulo);
        for (int i = 0; i < l.length() && r == null; i++) {
            JSONObject c = l.getJSONObject(i);
            for (String k : new String[] { "name", "title", "original_name", "original_title" }) if (Nombres.normal(c.optString(k)).equals(t)) { r = c; break; }
            if (r != null && o.tipo.equals(Ficha.ANIME) && !anime(r)) r = null;
        }
        if (r == null && o.anio == 0 && deYoutube(o) != null) { datos.catalogo(o.grupo, new ContentValues()); return; } // sin año y con otro nombre sería adivinar
        if (r == null) r = l.getJSONObject(0);

        String[] yt = datos.dato(Datos.SERIE_YT + Nombres.normal(o.titulo), "").split("\\|", 3);
        if (serie && o.tipo.equals(Ficha.SERIE) && anime(r) && yt.length == 3 && yt[0].equals(Ficha.SERIE)) { // de YouTube no se sabe hasta aquí
            datos.serieYoutube(o.titulo, Ficha.ANIME, Long.parseLong(yt[1]));
            datos.otraCategoria(o.titulo, Ficha.SERIE, Ficha.ANIME);
        }
        JSONObject d = new JSONObject(Red.pedir(TMDB + (serie ? "tv/" : "movie/") + r.getLong("id") + "?language=es-ES&append_to_response=recommendations&api_key=" + clave(), null));
        datos.guardarDato("tmdb|" + o.grupo, String.valueOf(r.getLong("id")));
        ContentValues v = new ContentValues();
        v.put("sinopsis", texto(d, "overview"));
        StringBuilder g = new StringBuilder();
        JSONArray gs = d.optJSONArray("genres");
        for (int i = 0; gs != null && i < Math.min(3, gs.length()); i++) g.append(i > 0 ? ", " : "").append(gs.getJSONObject(i).optString("name").toLowerCase(java.util.Locale.ROOT));
        v.put("generos", g.toString());
        String f = texto(d, serie ? "first_air_date" : "release_date");
        v.put("anio", f.matches("\\d{4}.*") ? Integer.parseInt(f.substring(0, 4)) : 0);
        if (serie) {
            String ts = temporadas(d);
            if (anime(r)) {
                String[] a = datos.dato("anilist|" + o.grupo, "").split("\\|"); // "fecha|24,24,12"
                if (a.length < 2 || System.currentTimeMillis() - Long.parseLong(a[0]) > SEMANA) datos.guardarDato("japones|" + o.grupo, d.optString("original_name", o.titulo));
                String m = a.length > 1 ? mejores(ts, a[1]) : ts;
                datos.guardarDato("sigue|" + o.grupo, m.equals(ts) ? "" : "1");
                ts = m;
            }
            v.put("temporadas", ts);
            JSONArray m = d.optJSONArray("episode_run_time");
            v.put("minutos", m == null || m.length() == 0 ? 0 : m.optInt(0));
        } else v.put("minutos", d.optInt("runtime"));
        v.put("recomienda", recomendadas(d).toString());
        bajar(texto(d, "poster_path"), "w780", imagen(ctx, "portadas", o.grupo));
        bajar(texto(d, "backdrop_path"), "w780", imagen(ctx, "fondos", o.grupo));
        datos.catalogo(o.grupo, v);
    }

    /** Número de IMDb y los otros nombres de un título (inglés, original y, en anime, el japonés con nuestras letras): las webs de subtítulos no lo conocen por el español. Se pregunta una vez. */
    void identidad(String grupo) throws IOException, JSONException {
        String id = datos.dato("tmdb|" + grupo, "");
        if (id.length() == 0 || clave().length() == 0 || datos.dato("nombres|" + grupo, "").length() > 0) return;
        boolean serie = grupo.startsWith("s|");
        String[] x = nombres(new JSONObject(Red.pedir(TMDB + (serie ? "tv/" : "movie/") + id + "?append_to_response=external_ids,alternative_titles,translations&api_key=" + clave(), null)));
        datos.guardarDato("imdb|" + grupo, x[0]);
        datos.guardarDato("nombres|" + grupo, x[1]);
    }

    /** {número de IMDb, nombres separados por saltos de línea}. */
    static String[] nombres(JSONObject d) throws JSONException {
        java.util.Set<String> r = new java.util.LinkedHashSet<String>();
        JSONObject t = d.optJSONObject("translations"), a = d.optJSONObject("alternative_titles"), e = d.optJSONObject("external_ids");
        String original = d.optString("original_title", d.optString("original_name"));
        if (d.optString("original_language").equals("en")) r.add(original);
        JSONArray l = t == null ? null : t.optJSONArray("translations");
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject x = l.getJSONObject(i), y = x.optJSONObject("data");
            if (y != null && x.optString("iso_639_1").equals("en")) r.add(y.optString("title", y.optString("name")));
        }
        r.add(d.optString("title", d.optString("name")));
        l = a == null ? null : a.has("titles") ? a.optJSONArray("titles") : a.optJSONArray("results");
        for (int i = 0; l != null && i < l.length(); i++) if (l.getJSONObject(i).optString("iso_3166_1").equals("JP") && l.getJSONObject(i).optString("type").toLowerCase(java.util.Locale.ROOT).contains("roma")) r.add(l.getJSONObject(i).optString("title"));
        r.add(original);
        StringBuilder s = new StringBuilder();
        for (String x : r) if (Nombres.normal(x).matches(".*[a-z0-9].*")) s.append(s.length() > 0 ? "\n" : "").append(x);
        String imdb = e == null || e.isNull("imdb_id") ? d.optString("imdb_id") : e.optString("imdb_id");
        return new String[] { imdb.matches("tt\\d+") ? imdb : "", s.toString() };
    }

    /** Capítulos ya emitidos de cada temporada: los anunciados sin fecha no cuentan como que te faltan. */
    static String temporadas(JSONObject d) throws JSONException {
        JSONObject u = d.optJSONObject("last_episode_to_air");
        int ut = u == null ? 0 : u.optInt("season_number"), uc = u == null ? 0 : u.optInt("episode_number");
        JSONArray l = d.optJSONArray("seasons");
        java.util.TreeMap<Integer, Integer> m = new java.util.TreeMap<Integer, Integer>();
        for (int i = 0; l != null && i < l.length(); i++) {
            int t = l.getJSONObject(i).optInt("season_number"), n = l.getJSONObject(i).optInt("episode_count");
            if (t < 1 || ut > 0 && t > ut) continue;
            m.put(t, t == ut ? Math.min(n, uc) : n);
        }
        StringBuilder s = new StringBuilder();
        for (int t = 1; m.containsKey(t); t++) s.append(t > 1 ? "," : "").append(m.get(t));
        return s.toString();
    }

    private static JSONArray recomendadas(JSONObject d) throws JSONException {
        JSONArray r = new JSONArray(), l = d.optJSONObject("recommendations") == null ? null : d.getJSONObject("recommendations").optJSONArray("results");
        for (int i = 0; l != null && i < l.length() && r.length() < 6; i++) {
            JSONObject c = l.getJSONObject(i);
            boolean peli = c.has("title");
            r.put(new JSONObject().put("t", c.optString(peli ? "title" : "name")).put("k", peli ? Ficha.PELI : anime(c) ? Ficha.ANIME : Ficha.SERIE));
        }
        return r;
    }

    private static boolean anime(JSONObject c) { return "ja".equals(c.optString("original_language")) && (" " + String.valueOf(c.optJSONArray("genre_ids")).replaceAll("\\D+", " ") + " ").contains(" 16 "); }

    private static final String ANILIST = "https://graphql.anilist.co", CAMPOS = "{id status episodes nextAiringEpisode{episode} title{romaji english} relations{edges{relationType node{id type format}}}}}";

    /** TMDB junta a veces todo un anime en una temporada. AniList tiene cada una aparte, enlazada con la anterior y la siguiente. Vacío si no lo tiene; null si no contesta. */
    private static String porTemporadas(String titulo) {
        try {
            JSONObject m = anilist(new JSONObject().put("query", "query($s:String){Media(search:$s,type:ANIME,format_in:[TV,TV_SHORT,ONA])" + CAMPOS).put("variables", new JSONObject().put("s", titulo)));
            java.util.Set<Integer> vistos = new java.util.HashSet<Integer>();
            java.util.LinkedList<JSONObject> l = new java.util.LinkedList<JSONObject>();
            l.add(m); vistos.add(m.getInt("id"));
            for (String hacia : new String[] { "PREQUEL", "SEQUEL" }) for (JSONObject x = m; l.size() < 14; ) {
                int id = vecina(x, hacia);
                if (id < 0 || !vistos.add(id)) break;
                x = anilist(new JSONObject().put("query", "query($i:Int){Media(id:$i)" + CAMPOS).put("variables", new JSONObject().put("i", id)));
                if (hacia.equals("PREQUEL")) l.addFirst(x); else l.addLast(x);
            }
            return juntar(l);
        } catch (IOException e) { return "404".equals(e.getMessage()) ? "" : null; } catch (JSONException e) { return ""; }
    }

    private static JSONObject anilist(JSONObject q) throws IOException, JSONException {
        try { Thread.sleep(2200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("parado"); } // limita las peticiones por minuto
        return new JSONObject(Red.pedir(ANILIST, q.toString())).getJSONObject("data").getJSONObject("Media");
    }

    static int vecina(JSONObject m, String cual) throws JSONException {
        JSONObject r = m.optJSONObject("relations");
        JSONArray l = r == null ? new JSONArray() : r.getJSONArray("edges");
        for (int i = 0; i < l.length(); i++) {
            JSONObject n = l.getJSONObject(i).getJSONObject("node");
            if (l.getJSONObject(i).optString("relationType").equals(cual) && n.optString("type").equals("ANIME") && n.optString("format").matches("TV|TV_SHORT|ONA")) return n.getInt("id");
        }
        return -1;
    }

    /** Capítulos ya emitidos de cada temporada, "24,24,12". Las segundas partes van con la primera. */
    static String juntar(java.util.List<JSONObject> l) {
        java.util.List<Integer> r = new java.util.ArrayList<Integer>();
        for (JSONObject m : l) {
            JSONObject s = m.optJSONObject("nextAiringEpisode"), t = m.optJSONObject("title");
            int n = m.optString("status").equals("NOT_YET_RELEASED") ? 0 : s != null ? s.optInt("episode") - 1 : m.optInt("episodes");
            if (n <= 0) continue;
            String nombre = t == null ? "" : (t.optString("romaji") + " " + t.optString("english")).toLowerCase(java.util.Locale.ROOT);
            if (!r.isEmpty() && nombre.matches(".*(part|cour) ?[2-9].*|.*(2nd|second|3rd) (part|cour).*")) r.set(r.size() - 1, r.get(r.size() - 1) + n); else r.add(n);
        }
        StringBuilder x = new StringBuilder();
        for (int n : r) x.append(x.length() > 0 ? "," : "").append(n);
        return x.toString();
    }

    /** Las de AniList solo valen si separan más y no se dejan capítulos por el camino. */
    static String mejores(String tmdb, String anilist) {
        int a = 0, b = 0;
        for (String x : tmdb.split(",")) if (x.length() > 0) a += Integer.parseInt(x);
        for (String x : anilist.split(",")) if (x.length() > 0) b += Integer.parseInt(x);
        return anilist.split(",").length > tmdb.split(",").length && b >= a * .8 ? anilist : tmdb;
    }

    /** Hacia dónde se lee cada cómic: se averigua una vez, cuando llega. Lo que elijas tú en el lector manda siempre. */
    private boolean sentidos(Datos.Foto x, boolean otra) throws JSONException {
        Map<String, String> ya = datos.datos(SENTIDO);
        boolean algo = false;
        for (Datos.Leyendo l : x.leyendo) {
            if (!l.categoria.equals("manga")) continue;
            String g = SENTIDO + manga(l.titulo), t = Nombres.normal(l.titulo), s = null;
            if (ya.containsKey(g) && !(otra && ya.get(g).equals("?"))) continue;
            for (Obra o : x.obras) if (o.tipo.equals(Ficha.ANIME) && Nombres.normal(o.titulo).equals(t)) s = "manga"; // tienes su anime
            try {
                if (s == null) s = Comic.sentido(mangas(l.titulo), l.titulo);
                String[] p = l.titulo.trim().split("\\s+"); // con un nombre muy largo no encuentra nada
                if (s == null && p.length > 3) s = Comic.sentido(mangas(p[0] + " " + p[1] + " " + p[2]), l.titulo);
                if (s == null && clave().length() > 0) { // los títulos en español los conoce TMDB, por su anime
                    JSONArray r = new JSONObject(Red.pedir(TMDB + "search/tv?language=es-ES&api_key=" + clave() + "&query=" + URLEncoder.encode(l.titulo, "UTF-8"), null)).getJSONArray("results");
                    for (int i = 0; i < r.length() && s == null; i++) if (anime(r.getJSONObject(i))) for (String k : new String[] { "name", "original_name" }) if (Nombres.normal(r.getJSONObject(i).optString(k)).equals(t)) s = "manga";
                }
            } catch (IOException e) { return algo; } // sin conexión se prueba otro día
            datos.guardarDato(g, s != null ? s : l.ultima > 0 ? "?" : "comic"); // a lo que ya estás leyendo no se le da la vuelta sin estar seguro
            algo = true;
        }
        return algo;
    }
    static final String SENTIDO = "haciadonde|";

    private static JSONArray mangas(String titulo) throws IOException, JSONException {
        try { Thread.sleep(2200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("parado"); }
        return new JSONObject(Red.pedir(ANILIST, new JSONObject().put("query", "query($s:String){Page(perPage:10){media(search:$s,type:MANGA){title{romaji english native} synonyms format countryOfOrigin}}}").put("variables", new JSONObject().put("s", titulo)).toString())).getJSONObject("data").getJSONObject("Page").optJSONArray("media");
    }

    private void manga(Datos.Leyendo l) throws IOException, JSONException {
        JSONObject c = new JSONObject().put("query", "query($s:String){Media(search:$s,type:MANGA){startDate{year} coverImage{extraLarge large}}}").put("variables", new JSONObject().put("s", l.titulo));
        ContentValues v = new ContentValues();
        try {
            JSONObject m = new JSONObject(Red.pedir("https://graphql.anilist.co", c.toString())).getJSONObject("data").getJSONObject("Media");
            v.put("anio", m.getJSONObject("startDate").optInt("year"));
            bajar(m.getJSONObject("coverImage").optString("extraLarge", m.getJSONObject("coverImage").optString("large")), null, imagen(ctx, "portadas", manga(l.titulo)));
        } catch (IOException e) { if (!"404".equals(e.getMessage())) throw e; } // no lo tiene: se apunta para no insistir
        datos.catalogo(manga(l.titulo), v);
    }

    private static String texto(JSONObject d, String k) { return d.isNull(k) ? "" : d.optString(k); }

    private boolean pedida; // las portadas que ya están solo se cambian si lo pides y son viejas
    private void bajar(String ruta, String ancho, File f) throws IOException {
        if (ruta.length() == 0 || f.exists() && (!pedida || System.currentTimeMillis() - f.lastModified() < 4 * SEMANA)) return;
        byte[] b = Red.leer(ancho == null ? ruta : "https://image.tmdb.org/t/p/" + ancho + ruta, null);
        File t = new File(f.getPath() + ".tmp"); // si se corta a medias, la anterior sigue entera
        FileOutputStream o = new FileOutputStream(t);
        try { o.write(b); } finally { o.close(); }
        if (!t.renameTo(f)) t.delete();
    }
}
