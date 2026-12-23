package es.ivan.hop;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.tukaani.xz.XZInputStream;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Subtítulos en español que vienen dentro de las versiones de anime que hay publicadas, sacados por AnimeTosho. No pide cuenta ni clave. */
final class Anime {
    private Anime() { }

    private static final String FUENTE = "https://feed.animetosho.net/json?";

    /**
     * El anime se numera de dos formas: por temporadas o de corrido. Devuelve la otra, o null si es la misma.
     * temporadas: capítulos de cada una, según TMDB.
     */
    static Ficha otra(Ficha f, int[] temporadas) {
        int t = f.temporada, c = f.capitulo;
        if (t == 1) { while (t <= temporadas.length && c > temporadas[t - 1]) c -= temporadas[t++ - 1]; if (t == 1 || t > temporadas.length) return null; }
        else { if (t > temporadas.length + 1) return null; for (int i = 0; i < t - 1; i++) c += temporadas[i]; t = 1; }
        Ficha r = new Ficha();
        r.tipo = f.tipo; r.titulo = f.titulo; r.anio = f.anio; r.archivo = f.archivo; r.ruta = f.ruta; r.duracion = f.duracion; r.temporada = t; r.capitulo = c;
        return r;
    }

    static JSONArray buscar(Ficha f, Ficha otra) throws IOException, JSONException {
        JSONArray r = new JSONArray();
        for (Ficha x : new Ficha[] { f, otra }) {
            if (x == null || r.length() > 0) continue;
            String q = x.titulo + " " + (x.temporada > 1 ? String.format(java.util.Locale.ROOT, "S%02dE%02d", x.temporada, x.capitulo) : String.format(java.util.Locale.ROOT, "%02d", x.capitulo));
            JSONArray l = new JSONArray(Red.pedir(FUENTE + "q=" + URLEncoder.encode(q, "UTF-8"), null, "User-Agent", "Hop", "Accept", "application/json"));
            for (long id : elegir(l, x)) {
                JSONArray s = espanol(new JSONObject(Red.pedir(FUENTE + "show=torrent&id=" + id, null, "User-Agent", "Hop", "Accept", "application/json")), x);
                for (int i = 0; i < s.length(); i++) r.put(s.getJSONObject(i));
                if (r.length() >= 3) break;
            }
        }
        return r;
    }

    /** De lo que ha encontrado, lo que es ese capítulo. Antes la misma versión que tienes y las que suelen llevar varios idiomas. */
    static List<Long> elegir(JSONArray l, Ficha f) throws JSONException {
        String mio = " " + Nombres.normal(f.ruta.substring(f.ruta.lastIndexOf('/') + 1)) + " ", titulo = Nombres.normal(f.titulo);
        List<long[]> v = new ArrayList<long[]>();
        for (int i = 0; i < l.length(); i++) {
            JSONObject e = l.getJSONObject(i);
            String t = e.optString("title"), n = " " + Nombres.normal(t) + " ";
            if (!n.contains(" " + titulo + " ")) continue;
            Ficha x = Nombres.leer("/x/" + (t.matches(".*\\.[a-z0-9]{3}") ? t : t + ".mkv"));
            if (x.episodio() && (x.capitulo != f.capitulo || x.temporada != f.temporada)) continue;
            long p = x.episodio() ? 5 : 0; // una temporada entera también vale, pero después
            if (n.matches(".* (erai raws|multi ?subs?|multiple subtitles?|varyg|toonshub) .*")) p += 20;
            for (String w : n.trim().split(" ")) if (w.length() > 2 && mio.contains(" " + w + " ")) p++;
            v.add(new long[] { p, e.getLong("id") });
        }
        Collections.sort(v, new Comparator<long[]>() { @Override public int compare(long[] a, long[] b) { return Long.compare(b[0], a[0]); } });
        List<Long> r = new ArrayList<Long>();
        for (int i = 0; i < Math.min(5, v.size()); i++) r.add(v.get(i)[1]);
        return r;
    }

    /** Los subtítulos en español de ese capítulo; antes el de España que el latino, y sin los que solo traducen carteles. */
    static JSONArray espanol(JSONObject d, Ficha f) throws JSONException {
        List<Object[]> v = new ArrayList<Object[]>();
        JSONArray fs = d.optJSONArray("files");
        for (int i = 0; fs != null && i < fs.length(); i++) {
            JSONObject a = fs.getJSONObject(i);
            JSONArray s = a.optJSONArray("attachments");
            String n = a.optString("filename");
            Ficha x = Nombres.leer("/x/" + n);
            if (s == null || (fs.length() > 1 || x.episodio()) && (x.capitulo != f.capitulo || x.temporada != f.temporada)) continue;
            for (int k = 0; k < s.length(); k++) {
                JSONObject t = s.getJSONObject(k), c = t.optJSONObject("info");
                if (c == null || !t.optString("type").matches("subtitle|1")) continue;
                String que = " " + Nombres.normal(c.optString("lang") + " " + c.optString("language_code") + " " + c.optString("name")) + " ", u = t.optString("url");
                if (!que.matches(".* (spa|es|esp|spanish|espanol|castellano|castilian) .*") || que.matches(".* (signs?|songs?|forced|carteles) .*") || c.optInt("forced") == 1 || !vale(u)) continue;
                if (!c.optString("codec").toUpperCase(java.util.Locale.ROOT).matches("ASS|SSA|SRT|SUBRIP|VTT|WEBVTT|")) continue; // los que son imágenes no se pueden leer
                boolean latino = que.matches(".* (419|mx|la|latin|latino|latinoamerica|america) .*");
                v.add(new Object[] { latino ? 0 : 1, new JSONObject().put("u", u).put("v", (latino ? "Latino · " : "") + n).put("sordos", false) });
            }
        }
        Collections.sort(v, new Comparator<Object[]>() { @Override public int compare(Object[] a, Object[] b) { return (Integer) b[0] - (Integer) a[0]; } });
        JSONArray r = new JSONArray();
        for (Object[] x : v) r.put(x[1]);
        return r;
    }

    static boolean vale(String u) { return u.matches("https://([\\w-]+\\.)?animetosho\\.(net|org)/[^@\\s#]+"); }

    static byte[] abrir(byte[] b) throws IOException {
        if (b.length < 6 || (b[0] & 0xff) != 0xfd || b[1] != '7' || b[2] != 'z') return b;
        XZInputStream x = new XZInputStream(new ByteArrayInputStream(b), 65536); // como mucho 64 MB de memoria
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] t = new byte[16384];
        int n;
        while ((n = x.read(t)) > 0) { o.write(t, 0, n); if (o.size() > 8 << 20) throw new IOException("vacío"); }
        return o.toByteArray();
    }
}
