package es.ivan.hop;

import java.io.IOException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Un libro .epub: título, autor, capítulos y su texto limpio. Sin nada de Android para poder probarlo en el PC. */
final class Epub {
    static final class Cap { String titulo; int letras; final List<String> archivos = new ArrayList<String>(); }

    String titulo = "", autor = "", idioma = "", portada;
    final List<Cap> caps = new ArrayList<Cap>();
    private final Zip z;

    Epub(Zip z) throws IOException {
        this.z = z;
        String c = texto("META-INF/container.xml");
        Matcher m = etiqueta("rootfile").matcher(c);
        if (!m.find()) throw new IOException("no es un .epub válido");
        String opf = attr(m.group(1), "full-path"), base = opf.contains("/") ? opf.substring(0, opf.lastIndexOf('/') + 1) : "";
        if (z.entradas.containsKey("META-INF/rights.xml") || z.entradas.containsKey("META-INF/encryption.xml") && texto("META-INF/encryption.xml").matches("(?s).*CipherReference[^>]*URI=\"[^\"]*\\.(x?html?|xml)\".*"))
            throw new IOException("lleva protección anticopia");
        String o = texto(opf);
        titulo = dentro(o, "title"); autor = dentro(o, "creator"); idioma = dentro(o, "language").toLowerCase(Locale.ROOT); if (!idioma.matches("[a-z]{2,3}(-[a-z0-9]+)*")) idioma = "";
        // El manifiesto: identificador, archivo y tipo
        Map<String, String> ruta = new HashMap<String, String>(), tipo = new HashMap<String, String>();
        String toc = null, nav = null, cubierta = null;
        m = etiqueta("item").matcher(o);
        while (m.find()) {
            String a = m.group(1), id = attr(a, "id"), r = resolver(base, attr(a, "href")), p = " " + attr(a, "properties") + " ", t = attr(a, "media-type");
            ruta.put(id, r); tipo.put(id, t);
            if (t.contains("dtbncx")) toc = r;
            if (p.contains(" nav ")) nav = r;
            if (p.contains(" cover-image ")) cubierta = r;
        }
        m = etiqueta("meta").matcher(o);
        while (cubierta == null && m.find()) if (attr(m.group(1), "name").equals("cover")) { String id = attr(m.group(1), "content"); if (tipo.containsKey(id) && tipo.get(id).startsWith("image/")) cubierta = ruta.get(id); }
        if (cubierta != null && z.entradas.containsKey(cubierta)) portada = cubierta;

        Map<String, String> titulos = new LinkedHashMap<String, String>();
        if (nav != null && z.entradas.containsKey(nav)) {
            String n = texto(nav);
            Matcher x = Pattern.compile("(?s)<nav\\b[^>]*type=[\"'][^\"']*toc[^\"']*[\"'][^>]*>(.*?)</nav>").matcher(n);
            Matcher y = Pattern.compile("(?s)<a\\b([^>]*)>(.*?)</a>").matcher(x.find() ? x.group(1) : n);
            while (y.find()) poner(titulos, resolver(dir(nav), attr(y.group(1), "href")), plano(y.group(2)));
        }
        if (titulos.isEmpty() && toc != null && z.entradas.containsKey(toc)) {
            Matcher y = Pattern.compile("(?s)<(?:\\w+:)?navLabel\\b[^>]*>\\s*<(?:\\w+:)?text\\b[^>]*>(.*?)</(?:\\w+:)?text>.*?<(?:\\w+:)?content\\b([^>]*)>").matcher(texto(toc));
            while (y.find()) poner(titulos, resolver(dir(toc), attr(y.group(2), "src")), plano(y.group(1)));
        }

        // El orden de lectura. Un archivo que no sale en el índice es continuación del capítulo anterior
        Cap actual = null;
        m = etiqueta("itemref").matcher(o);
        while (m.find()) {
            String r = ruta.get(attr(m.group(1), "idref"));
            if (r == null || r.equals(nav) || attr(m.group(1), "linear").equals("no") || !z.entradas.containsKey(r)) continue;
            String h = limpiar(r);
            int n = plano(h).length();
            if (n == 0 && (!h.contains("<img") || caps.isEmpty())) continue; // la cubierta ya se ve en la ficha
            String t = titulos.get(r);
            if (titulos.isEmpty()) {
                Matcher x = Pattern.compile("(?s)<h[1-3]>(.*?)</h[1-3]>").matcher(h);
                if (x.find()) t = plano(x.group(1)); else if (n > 400 || actual == null) t = "Capítulo " + (caps.size() + 1);
            }
            if (t != null && t.length() > 0 || actual == null) { actual = new Cap(); actual.titulo = t == null || t.length() == 0 ? "Inicio" : t; caps.add(actual); }
            actual.archivos.add(r);
            actual.letras += n;
        }
        for (Cap k : caps) k.letras = Math.max(1, k.letras);
        if (caps.isEmpty()) throw new IOException("no tiene texto");
    }

    String capitulo(int i) throws IOException {
        StringBuilder s = new StringBuilder();
        for (String a : caps.get(i).archivos) s.append(limpiar(a));
        return s.toString();
    }

    private static void poner(Map<String, String> m, String r, String t) { if (t.length() > 0 && !m.containsKey(r)) m.put(r, t); }
    private String texto(String n) throws IOException { return new String(z.leer(n), "UTF-8").replaceAll("(?s)<!--.*?-->", ""); }
    private static Pattern etiqueta(String n) { return Pattern.compile("<(?:\\w+:)?" + n + "\\b([^>]*)>"); }
    private static String dir(String r) { return r.substring(0, r.lastIndexOf('/') + 1); }

    private static String attr(String a, String n) {
        Matcher m = Pattern.compile("(?<![\\w:-])" + n + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')").matcher(a);
        return m.find() ? entidades(m.group(1) != null ? m.group(1) : m.group(2)) : "";
    }

    private static String dentro(String s, String n) {
        Matcher m = Pattern.compile("(?s)<dc:" + n + "\\b[^>]*>(.*?)</dc:" + n + ">").matcher(s);
        return m.find() ? plano(m.group(1)) : "";
    }

    static String resolver(String base, String h) {
        h = h.replaceFirst("#.*", "");
        try { h = URLDecoder.decode(h.replace("+", "%2B"), "UTF-8"); } catch (Exception e) { /* se queda como está */ }
        List<String> l = new ArrayList<String>();
        for (String p : (h.startsWith("/") ? h : base + h).split("/")) {
            if (p.equals("..")) { if (!l.isEmpty()) l.remove(l.size() - 1); }
            else if (p.length() > 0 && !p.equals(".")) l.add(p);
        }
        StringBuilder r = new StringBuilder();
        for (String p : l) r.append(r.length() > 0 ? "/" : "").append(p);
        return r.toString();
    }

    private static String entidades(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'").replace("&nbsp;", " ").replace("&#160;", " ").replace("&amp;", "&");
    }

    static String plano(String h) { return entidades(h.replaceAll("<[^>]*>", " ")).replaceAll("[\\s\\u00a0]+", " ").trim(); }

    private static final Pattern TROZO = Pattern.compile("(?s)<\\s*(/?)\\s*([A-Za-z][\\w:-]*)((?:[^>\"']|\"[^\"]*\"|'[^']*')*)>|<[!?][^>]*>|[^<]+|<");
    private static final String FUERA = "script|style|head|title|iframe|object|noscript|template|math";
    private static final String VALEN = "p|br|em|i|b|strong|u|s|small|h1|h2|h3|h4|h5|h6|blockquote|ul|ol|li|div|span|sup|sub|hr|table|tr|td|th|tbody|thead|pre|dl|dt|dd|figure|figcaption|section|article";

    /** Solo pasan etiquetas de texto sin atributos y las imágenes del propio libro. Así nada de lo que traiga el archivo puede ejecutarse en la app. */
    String limpiar(String archivo) throws IOException {
        StringBuilder s = new StringBuilder();
        Matcher m = TROZO.matcher(texto(archivo));
        String salta = null;
        while (m.find()) {
            String t = m.group(2);
            if (t == null) { if (salta == null && !m.group().startsWith("<!") && !m.group().startsWith("<?")) s.append(m.group().replace("<", "&lt;").replace(">", "&gt;")); continue; }
            t = t.toLowerCase(Locale.ROOT);
            boolean cierra = m.group(1).length() > 0, sola = m.group(3).trim().endsWith("/");
            if (salta != null) { if (cierra && t.equals(salta)) salta = null; continue; }
            if (t.matches(FUERA)) { if (!cierra && !sola) salta = t; continue; }
            if (t.equals("img") || t.equals("image")) {
                String r = attr(m.group(3), t.equals("img") ? "src" : "xlink:href");
                if (r.length() == 0) r = attr(m.group(3), "href");
                if (r.length() > 0 && !r.matches("[a-zA-Z]+:.*")) { r = resolver(dir(archivo), r); if (z.entradas.containsKey(r)) s.append("<img src=\"").append(url(r)).append("\" alt=\"\">"); }
            } else if (t.matches(VALEN)) {
                if (t.equals("br") || t.equals("hr")) s.append('<').append(t).append('>');
                else if (sola) s.append('<').append(t).append("></").append(t).append('>');
                else s.append(cierra ? "</" : "<").append(t).append('>');
            }
        }
        return s.toString();
    }

    /** La página cambia este principio por la dirección del libro. */
    private static String url(String r) {
        try { return "@/" + java.net.URLEncoder.encode(r, "UTF-8").replace("+", "%20").replace("%2F", "/"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }
}
