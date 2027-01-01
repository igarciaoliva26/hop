package es.ivan.hop;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** OpenSubtitles.com, de respaldo: solo se le pregunta por lo que SubDL no tiene, porque deja bajar pocos al día. */
final class Opensubs {
    private Opensubs() { }

    private static final String API = "https://api.opensubtitles.com/api/v1/";

    private static String[] cabeceras(String clave) { return new String[] { "Api-Key", clave, "User-Agent", "Hop v1.0", "Accept", "application/json" }; }

    /** Los datos van por orden alfabético y en minúsculas, que es como los pide. En español de aquí, de allí o sin decir cuál. */
    static List<String> consultas(Ficha f, String tmdb, String imdb, List<String> nombres) {
        List<String> r = new ArrayList<String>();
        String ep = f.episodio() ? "&season_number=" + f.temporada : "", b = API + "subtitles?" + (f.episodio() ? "episode_number=" + f.capitulo + "&" : ""), l = "languages=ea,es,sp", pa = f.episodio() ? "parent_" : "";
        if (tmdb.length() > 0) r.add(b + l + "&" + pa + "tmdb_id=" + tmdb + ep);
        if (imdb.length() > 2) r.add(f.episodio() ? b + l + "&parent_imdb_id=" + imdb.substring(2).replaceFirst("^0+", "") + ep : b + "imdb_id=" + imdb.substring(2).replaceFirst("^0+", "") + "&" + l);
        try {
            for (int i = 0; i < Math.min(2, nombres.size()); i++) r.add(b + l + "&query=" + URLEncoder.encode(nombres.get(i).toLowerCase(java.util.Locale.ROOT), "UTF-8") + ep + (f.episodio() || f.anio == 0 ? "" : "&year=" + f.anio));
        } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
        return r;
    }

    static JSONArray buscar(String clave, Ficha f, String tmdb, String imdb, List<String> nombres, StringBuilder rastro) throws IOException, JSONException {
        List<String> l = consultas(f, tmdb, imdb, nombres);
        int seguras = (tmdb.length() > 0 ? 1 : 0) + (imdb.length() > 2 ? 1 : 0), total = 0;
        JSONArray r = new JSONArray();
        for (int i = 0; i < l.size() && r.length() == 0; i++) {
            JSONObject d = new JSONObject(Red.pedir(l.get(i), null, cabeceras(clave)));
            total += d.optInt("total_count");
            r = ordenar(d, f, i < seguras ? null : nombres);
        }
        rastro.append("OpenSubtitles: ").append(total == 0 ? "ninguno" : total + " encontrados").append(". ");
        return r;
    }

    /** Delante los que se parecen a tu archivo y los más bajados; al final, los traducidos por una máquina. */
    static JSONArray ordenar(JSONObject d, Ficha f, List<String> nombres) throws JSONException {
        String mio = " " + Nombres.normal(f.ruta.substring(f.ruta.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "")) + " ";
        JSONArray l = d.optJSONArray("data");
        List<Object[]> o = new ArrayList<Object[]>();
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject a = l.getJSONObject(i).optJSONObject("attributes");
            JSONArray fs = a == null ? null : a.optJSONArray("files");
            if (fs == null || fs.length() != 1) continue; // en varios trozos, uno por disco: no sirve
            JSONObject t = a.optJSONObject("feature_details");
            if (nombres != null && t != null) {
                String x = Nombres.normal(t.optString("parent_title").length() > 0 && !t.isNull("parent_title") ? t.optString("parent_title") : t.optString("title"));
                boolean es = false;
                for (String n : nombres) if (Nombres.normal(n).equals(x)) es = true;
                if (!es || f.anio > 0 && t.optInt("year") > 0 && Math.abs(t.optInt("year") - f.anio) > 1) continue;
            }
            String v = a.optString("release", "");
            if (v.length() == 0) v = fs.getJSONObject(0).optString("file_name");
            boolean maquina = a.optBoolean("ai_translated") || a.optBoolean("machine_translated"), latino = a.optString("language").equalsIgnoreCase("ea"), sordos = a.optBoolean("hearing_impaired");
            int p = 0;
            for (String w : Nombres.normal(v).split(" ")) if (w.length() > 1 && mio.contains(" " + w + " ")) p += 10;
            p += (int) Math.min(9, Math.log10(1 + a.optInt("download_count")) * 2) - (sordos ? 5 : 0) - (latino ? 60 : 0) + (a.optString("language").equalsIgnoreCase("sp") ? 20 : 0) + Nombres.region(v) * 30 - (maquina ? 1000 : 0);
            o.add(new Object[] { p, new JSONObject().put("u", "os:" + fs.getJSONObject(0).getLong("file_id")).put("v", "OpenSubtitles · " + (latino ? "Latino · " : "") + (maquina ? "Traducido por una máquina · " : "") + v).put("sordos", sordos) });
        }
        Collections.sort(o, new Comparator<Object[]>() { @Override public int compare(Object[] a, Object[] b) { return (Integer) b[0] - (Integer) a[0]; } });
        JSONArray r = new JSONArray();
        for (int i = 0; i < Math.min(8, o.size()); i++) r.put(o.get(i)[1]);
        return r;
    }

    static byte[] bajar(String clave, String u) throws IOException {
        try {
            String e = new JSONObject(Red.pedir(API + "download", new JSONObject().put("file_id", Long.parseLong(u.substring(3))).put("sub_format", "srt").toString(), cabeceras(clave))).getString("link");
            return Red.leer(e, null, "User-Agent", "Hop v1.0");
        } catch (JSONException e) { throw new IOException("vacío"); }
    }

    /** Null si la clave vale. */
    static String comprobar(String clave) {
        if (!clave.matches("[A-Za-z0-9]{20,64}")) return "Eso no parece la clave: son letras y números seguidos";
        try { Red.pedir(API + "subtitles?languages=es&tmdb_id=438631", null, cabeceras(clave)); return null; }
        catch (IOException e) { return String.valueOf(e.getMessage()).matches("401|403") ? "OpenSubtitles no acepta esa clave" : "No he podido conectar. Comprueba el wifi"; }
    }
}
