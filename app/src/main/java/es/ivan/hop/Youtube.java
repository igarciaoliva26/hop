package es.ivan.hop;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * La miniatura de un vídeo descargado de YouTube. El archivo no dice de qué vídeo es, así que se busca por el título y se comprueba con la duración.
 * No hay una forma oficial sin clave: se pregunta como lo hace la propia web. Si un día cambia, se queda el fotograma.
 */
final class Youtube {
    private Youtube() { }

    private static final String VERSION = "2.20261019.01.00";

    /** Las direcciones de su miniatura, de mejor a peor. Vacío si no aparece. */
    static String[] miniaturas(String titulo, long duracion) throws IOException, JSONException {
        JSONObject c = new JSONObject().put("hl", "es").put("gl", "ES").put("clientName", "WEB").put("clientVersion", VERSION);
        String r = Red.pedir("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", new JSONObject().put("context", new JSONObject().put("client", c)).put("query", titulo).toString(),
                "Origin", "https://www.youtube.com", "Referer", "https://www.youtube.com", "Cookie", "SOCS=CAE=", "X-YouTube-Client-Name", "1", "X-YouTube-Client-Version", VERSION);
        String id = elegir(new JSONObject(r), titulo, duracion);
        if (id == null) return new String[0];
        String b = "https://i.ytimg.com/vi/" + id + "/";
        return new String[] { b + "maxresdefault.jpg", b + "hq720.jpg", b + "mqdefault.jpg" };
    }

    /** El vídeo que dura lo mismo y se llama igual o casi. Null si ninguno. */
    static String elegir(JSONObject respuesta, String titulo, long duracion) {
        List<JSONObject> l = new ArrayList<JSONObject>();
        recoger(respuesta, l);
        String t = Nombres.normal(titulo), mejor = null;
        double puntos = .6; // de las palabras, cuántas coinciden
        for (JSONObject v : l) {
            String id = v.optString("videoId");
            long d = segundos(v.optJSONObject("lengthText"));
            if (!id.matches("[A-Za-z0-9_-]{11}") || d < 0 || Math.abs(d * 1000 - duracion) > 3000) continue;
            double p = parecido(t, Nombres.normal(texto(v.optJSONObject("title"))));
            if (p > puntos) { puntos = p; mejor = id; }
        }
        return mejor;
    }

    private static void recoger(Object x, List<JSONObject> l) {
        if (x instanceof JSONObject) {
            JSONObject o = (JSONObject) x;
            for (Iterator<String> i = o.keys(); i.hasNext(); ) {
                String k = i.next();
                if (k.equals("videoRenderer") && o.opt(k) instanceof JSONObject) l.add(o.optJSONObject(k)); else recoger(o.opt(k), l);
            }
        } else if (x instanceof JSONArray) for (int i = 0; i < ((JSONArray) x).length(); i++) recoger(((JSONArray) x).opt(i), l);
    }

    private static String texto(JSONObject o) {
        if (o == null) return "";
        JSONArray r = o.optJSONArray("runs");
        if (r == null) return o.optString("simpleText");
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < r.length(); i++) if (r.optJSONObject(i) != null) s.append(r.optJSONObject(i).optString("text"));
        return s.toString();
    }

    private static long segundos(JSONObject o) {
        String s = texto(o);
        if (!s.matches("\\d+(:\\d{2}){1,2}")) return -1; // en directo no dice cuánto dura
        long r = 0;
        for (String p : s.split(":")) r = r * 60 + Long.parseLong(p);
        return r;
    }

    private static double parecido(String a, String b) {
        java.util.Set<String> x = new java.util.HashSet<String>(java.util.Arrays.asList(a.split(" "))), y = new java.util.HashSet<String>(java.util.Arrays.asList(b.split(" "))), dos = new java.util.HashSet<String>(x);
        dos.retainAll(y);
        return dos.size() / (double) Math.max(x.size(), y.size());
    }
}
