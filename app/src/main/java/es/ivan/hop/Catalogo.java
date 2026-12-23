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
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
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
            pedir(TMDB + "configuration?api_key=" + clave, null);
            ajustes.edit().putString("tmdb", clave).remove("catalogo_error").apply();
            return null;
        } catch (IOException e) {
            return "401".equals(e.getMessage()) ? "TMDB dice que esa clave no vale. Si es nueva, espera unos minutos" : "No he podido conectar. Comprueba la wifi";
        }
    }

    /** Busca lo nuevo y repasa cada semana lo que ya estaba. Se para en el primer fallo de red. Devuelve si ha cambiado algo. */
    synchronized boolean actualizar(Datos.Foto x) {
        if (!ajustes.getBoolean("catalogo", true)) return false;
        boolean algo = false;
        long ahora = System.currentTimeMillis();
        try {
            if (clave().length() > 0) for (Obra o : x.obras) {
                Datos.Entrada e = x.catalogo.get(o.grupo);
                if (e != null && ahora - e.mirado < SEMANA) continue;
                video(o, e);
                algo = true;
            }
            for (Datos.Leyendo l : x.leyendo) {
                Datos.Entrada e = x.catalogo.get(manga(l.titulo));
                if (e != null && ahora - e.mirado < 8 * SEMANA) continue;
                manga(l);
                algo = true;
                try { Thread.sleep(2500); } catch (InterruptedException i) { Thread.currentThread().interrupt(); break; } // AniList limita las peticiones por minuto
            }
            ajustes.edit().remove("catalogo_error").putLong("catalogo_fecha", ahora).apply();
        } catch (IOException e) {
            String m = String.valueOf(e.getMessage());
            // Sin conexión es lo normal fuera de casa: no es un error que haya que enseñar
            if (m.matches("\\d{3}")) ajustes.edit().putString("catalogo_error", m.equals("401") ? "TMDB ya no acepta la clave" : "El catálogo ha respondido con el error " + m).apply();
        } catch (JSONException e) {
            ajustes.edit().putString("catalogo_error", "Respuesta del catálogo que no entiendo").apply();
        }
        return algo;
    }

    static String manga(String titulo) { return "m|" + Nombres.normal(titulo); }

    private void video(Obra o, Datos.Entrada previa) throws IOException, JSONException {
        boolean serie = o.grupo.startsWith("s|");
        String q = TMDB + "search/" + (serie ? "tv" : "movie") + "?language=es-ES&api_key=" + clave() + "&query=" + URLEncoder.encode(o.titulo, "UTF-8");
        JSONArray l = new JSONObject(pedir(q + (o.anio > 0 && !serie ? "&year=" + o.anio : ""), null)).getJSONArray("results");
        if (l.length() == 0) { datos.catalogo(o.grupo, new ContentValues()); return; }
        // El primero que se llame igual; si ninguno, el que TMDB pone primero
        JSONObject r = null;
        String t = Nombres.normal(o.titulo);
        for (int i = 0; i < l.length() && r == null; i++) {
            JSONObject c = l.getJSONObject(i);
            for (String k : new String[] { "name", "title", "original_name", "original_title" }) if (Nombres.normal(c.optString(k)).equals(t)) { r = c; break; }
            if (r != null && o.tipo.equals(Ficha.ANIME) && !anime(r)) r = null;
        }
        if (r == null) r = l.getJSONObject(0);

        JSONObject d = new JSONObject(pedir(TMDB + (serie ? "tv/" : "movie/") + r.getLong("id") + "?language=es-ES&append_to_response=recommendations&api_key=" + clave(), null));
        ContentValues v = new ContentValues();
        v.put("sinopsis", texto(d, "overview"));
        StringBuilder g = new StringBuilder();
        JSONArray gs = d.optJSONArray("genres");
        for (int i = 0; gs != null && i < Math.min(3, gs.length()); i++) g.append(i > 0 ? ", " : "").append(gs.getJSONObject(i).optString("name").toLowerCase(java.util.Locale.ROOT));
        v.put("generos", g.toString());
        String f = texto(d, serie ? "first_air_date" : "release_date");
        v.put("anio", f.matches("\\d{4}.*") ? Integer.parseInt(f.substring(0, 4)) : 0);
        if (serie) {
            v.put("temporadas", temporadas(d));
            JSONArray m = d.optJSONArray("episode_run_time");
            v.put("minutos", m == null || m.length() == 0 ? 0 : m.optInt(0));
        } else v.put("minutos", d.optInt("runtime"));
        v.put("recomienda", recomendadas(d).toString());
        bajar(texto(d, "poster_path"), "w342", imagen(ctx, "portadas", o.grupo));
        bajar(texto(d, "backdrop_path"), "w780", imagen(ctx, "fondos", o.grupo));
        datos.catalogo(o.grupo, v);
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

    private void manga(Datos.Leyendo l) throws IOException, JSONException {
        JSONObject c = new JSONObject().put("query", "query($s:String){Media(search:$s,type:MANGA){startDate{year} coverImage{large}}}").put("variables", new JSONObject().put("s", l.titulo));
        ContentValues v = new ContentValues();
        try {
            JSONObject m = new JSONObject(pedir("https://graphql.anilist.co", c.toString())).getJSONObject("data").getJSONObject("Media");
            v.put("anio", m.getJSONObject("startDate").optInt("year"));
            bajar(m.getJSONObject("coverImage").optString("large"), null, imagen(ctx, "portadas", manga(l.titulo)));
        } catch (IOException e) { if (!"404".equals(e.getMessage())) throw e; } // no lo tiene: se apunta para no insistir
        datos.catalogo(manga(l.titulo), v);
    }

    private static String texto(JSONObject d, String k) { return d.isNull(k) ? "" : d.optString(k); }

    private void bajar(String ruta, String ancho, File f) throws IOException {
        if (ruta.length() == 0) return;
        byte[] b = leer(ancho == null ? ruta : "https://image.tmdb.org/t/p/" + ancho + ruta, null);
        File t = new File(f.getPath() + ".tmp"); // si se corta a medias, la anterior sigue entera
        FileOutputStream o = new FileOutputStream(t);
        try { o.write(b); } finally { o.close(); }
        if (!t.renameTo(f)) t.delete();
    }

    private static String pedir(String url, String cuerpo) throws IOException { return new String(leer(url, cuerpo), "UTF-8"); }

    private static byte[] leer(String url, String cuerpo) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(8000);
            h.setReadTimeout(15000);
            h.setRequestProperty("Accept", cuerpo == null ? "*/*" : "application/json");
            if (cuerpo != null) {
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                h.getOutputStream().write(cuerpo.getBytes("UTF-8"));
            }
            if (h.getResponseCode() != 200) throw new IOException(String.valueOf(h.getResponseCode()));
            InputStream i = h.getInputStream();
            try { return Mihon.todo(i); } finally { i.close(); }
        } finally { h.disconnect(); }
    }
}
