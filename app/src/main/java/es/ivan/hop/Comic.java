package es.ivan.hop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Manga y cómic: de qué título y tomo es cada archivo, y sus páginas en orden. */
final class Comic {
    private Comic() { }

    private static final int I = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern TOMO = Pattern.compile("(?<![\\p{L}])(?:tomo|volumen|volume|vol|v|t)[ ._]*(\\d{1,4}(?:[.,]\\d+)?)(?!\\d)", I);
    private static final Pattern CAP = Pattern.compile("(?<![\\p{L}])(?:cap[ií]tulo|chapter|cap|ch|c)[ ._]*(\\d{1,4}(?:[.,]\\d+)?)(?!\\d)", I);
    private static final Pattern NUM = Pattern.compile("(?<![\\p{L}\\d])#?(\\d{1,4}(?:[.,]\\d+)?)(?!\\d)");

    /** Lo que se sabe de un archivo por su nombre. numero es -1 si no lleva. */
    static final class Parte { String titulo, nombre; double numero = -1; boolean capitulo; }

    static boolean es(String n) { return n.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(cbz|zip|pdf)"); }

    private static final Pattern DE_AQUI = Pattern.compile("(?:^|.* )(?:batman|superman|spider ?man|wonder woman|x men|x force|avengers|vengadores|iron man|lobezno|wolverine|deadpool|hulk|daredevil|punisher|star wars|watchmen|hellboy|spawn|sandman|the walking dead|los muertos vivientes|asterix|tintin|mortadelo|blacksad|lucky luke|superlopez|zipi y zape|marvel|dc comics)(?: .*|$)");

    /** "manga" o "comic" si lo dicen la carpeta o el nombre del archivo, o si es de los de toda la vida. Null si no se sabe. ruta: con sus carpetas. */
    static String sentido(String ruta) {
        String s = Nombres.normal(ruta);
        if (s.matches("(?:.* )?mangas?(?: .*)?")) return "manga"; // manda sobre el título: hay manga de Batman
        if (s.matches("(?:.* )?(?:comics?|tebeos?)(?: .*)?") || DE_AQUI.matcher(s).matches()) return "comic";
        return null;
    }

    /** De lo que contesta AniList, si está ese título y cómo se lee. El manga es japonés; lo coreano y lo chino va de izquierda a derecha. Null si no está. */
    static String sentido(org.json.JSONArray l, String titulo) {
        String t = Nombres.normal(titulo), r = null;
        for (int i = 0; l != null && i < l.length(); i++) {
            org.json.JSONObject m = l.optJSONObject(i), n = m == null ? null : m.optJSONObject("title");
            if (n == null || m.optString("format").equals("NOVEL")) continue;
            List<String> q = new ArrayList<String>();
            for (String k : new String[] { "romaji", "english", "native" }) if (!n.isNull(k)) q.add(n.optString(k));
            org.json.JSONArray o = m.optJSONArray("synonyms");
            for (int j = 0; o != null && j < o.length(); j++) q.add(o.optString(j));
            for (String x : q) {
                String y = Nombres.normal(x), de = m.optString("countryOfOrigin").equals("JP") ? "manga" : "comic";
                if (y.length() == 0) continue;
                if (y.equals(t) || y.replace(" ", "").equals(t.replace(" ", ""))) return de;
                // "Vagabond edición de lujo", o "Frieren" a secas
                if (r == null && (y.length() > 4 && t.startsWith(y + " ") || t.length() > 4 && y.startsWith(t + " "))) r = de;
            }
        }
        return r;
    }

    static Parte parte(String archivo) {
        String s = archivo.replaceFirst("\\.[A-Za-z0-9]{2,4}$", "").replaceAll("\\[[^\\]]*\\]|\\([^)]*\\)", " ").replace('_', ' ').replaceAll("\\s+", " ").trim();
        Parte p = new Parte();
        Matcher t = TOMO.matcher(s), c = CAP.matcher(s), n = NUM.matcher(s);
        boolean ht = t.find(), hc = c.find();
        int corte = s.length();
        if (hc) { p.numero = num(c.group(1)); p.capitulo = true; corte = ht ? Math.min(t.start(), c.start()) : c.start(); }
        else if (ht) { p.numero = num(t.group(1)); corte = t.start(); }
        else { while (n.find()) { p.numero = num(n.group(1)); corte = n.start(); } }
        p.nombre = p.numero < 0 ? s : (p.capitulo ? "Capítulo " : "Tomo ") + (p.numero == Math.rint(p.numero) ? String.valueOf((long) p.numero) : String.valueOf(p.numero).replace('.', ','));
        p.titulo = s.substring(0, corte).replaceAll("[\\s\\-–.,#]+$", "").trim();
        return p;
    }

    private static double num(String s) { return Double.parseDouble(s.replace(',', '.')); }

    static List<String> paginas(Zip z) {
        List<String> r = new ArrayList<String>();
        for (String n : z.entradas.keySet()) if (n.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(jpe?g|png|webp|gif|avif|bmp)") && !n.startsWith("__MACOSX") && !n.substring(n.lastIndexOf('/') + 1).startsWith(".")) r.add(n);
        Collections.sort(r, NATURAL);
        return r;
    }

    /** "2.jpg" antes que "10.jpg". */
    static final Comparator<String> NATURAL = new Comparator<String>() {
        @Override public int compare(String a, String b) {
            int i = 0, j = 0;
            while (i < a.length() && j < b.length()) {
                char x = a.charAt(i), y = b.charAt(j);
                if (Character.isDigit(x) && Character.isDigit(y)) {
                    int p = i, q = j;
                    while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                    while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                    String m = a.substring(p, i).replaceFirst("^0+(?=.)", ""), n = b.substring(q, j).replaceFirst("^0+(?=.)", "");
                    int c = m.length() != n.length() ? m.length() - n.length() : m.compareTo(n);
                    if (c != 0) return c;
                } else {
                    int c = Character.toLowerCase(x) - Character.toLowerCase(y);
                    if (c != 0) return c;
                    i++; j++;
                }
            }
            int c = (a.length() - i) - (b.length() - j);
            return c != 0 ? c : a.compareTo(b);
        }
    };
}
