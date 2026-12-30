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
    private final Map<String, String> revueltas = new HashMap<String, String>(); // letra: con qué está cifrada
    private String id = "", uuid = "";

    Epub(Zip z) throws IOException { this(z, null); }

    /** Con los capítulos ya sabidos no hay que leer el libro entero para abrirlo. */
    Epub(Zip z, List<Cap> sabidos) throws IOException {
        this.z = z;
        String c = texto("META-INF/container.xml");
        Matcher m = etiqueta("rootfile").matcher(c);
        if (!m.find()) throw new IOException("no es un .epub válido");
        String opf = attr(m.group(1), "full-path"), base = opf.contains("/") ? opf.substring(0, opf.lastIndexOf('/') + 1) : "";
        if (z.entradas.containsKey("META-INF/rights.xml") || z.entradas.containsKey("META-INF/encryption.xml") && texto("META-INF/encryption.xml").matches("(?s).*CipherReference[^>]*URI=\"[^\"]*\\.(x?html?|xml)\".*"))
            throw new IOException("lleva protección anticopia");
        String o = texto(opf);
        titulo = dentro(o, "title"); autor = dentro(o, "creator"); idioma = dentro(o, "language").toLowerCase(Locale.ROOT); if (!idioma.matches("[a-z]{2,3}(-[a-z0-9]+)*")) idioma = "";
        m = Pattern.compile("(?s)<dc:identifier\\b([^>]*)>(.*?)</dc:identifier>").matcher(o);
        Matcher q = etiqueta("package").matcher(o);
        String cual = q.find() ? attr(q.group(1), "unique-identifier") : "";
        while (m.find()) {
            String v = entidades(m.group(2)).trim(), u = v.replaceFirst("(?i)^urn:uuid:", "").replace("-", "");
            if (id.length() == 0 || attr(m.group(1), "id").equals(cual)) id = v;
            if (u.matches("[0-9a-fA-F]{32}") && uuid.length() == 0) uuid = u;
        }
        if (z.entradas.containsKey("META-INF/encryption.xml")) {
            m = Pattern.compile("(?s)EncryptionMethod\\b([^>]*)>.*?CipherReference\\b([^>]*)>").matcher(texto("META-INF/encryption.xml"));
            while (m.find()) revueltas.put(resolver("", attr(m.group(2), "URI")), attr(m.group(1), "Algorithm"));
        }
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
        if (sabidos != null) { caps.addAll(sabidos); return; }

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
                Matcher x = Pattern.compile("(?s)<h[1-3]\\b[^>]*>(.*?)</h[1-3]>").matcher(h);
                if (x.find()) t = plano(x.group(1)); else if (n > 400 || actual == null) t = "Capítulo " + (caps.size() + 1);
            }
            if (t != null && t.length() > 0 || actual == null) { actual = new Cap(); actual.titulo = t == null || t.length() == 0 ? "Inicio" : t; caps.add(actual); }
            actual.archivos.add(r);
            actual.letras += n;
        }
        for (Cap k : caps) k.letras = Math.max(1, k.letras);
        if (caps.isEmpty()) throw new IOException("no tiene texto");
    }

    /** Cada archivo del capítulo: {hoja de estilos, clase y estilo del cuerpo, texto}. La página mide con ella cómo se ve cada párrafo; no la aplica tal cual. */
    List<String[]> partes(int i) throws IOException {
        List<String[]> l = new ArrayList<String[]>();
        for (String a : caps.get(i).archivos) {
            String t = texto(a);
            StringBuilder c = new StringBuilder();
            Matcher m = Pattern.compile("(?si)<(?:\\w+:)?link\\b([^>]*)>|<(?:\\w+:)?style\\b[^>]*>(.*?)</(?:\\w+:)?style>").matcher(t);
            while (m.find()) {
                if (m.group(2) != null) c.append(hoja(m.group(2).replace("<![CDATA[", "").replace("]]>", ""), dir(a), 0));
                else if (attr(m.group(1), "rel").toLowerCase(Locale.ROOT).equals("stylesheet")) c.append(css(resolver(dir(a), attr(m.group(1), "href")), 0));
            }
            m = Pattern.compile("(?si)<(?:\\w+:)?body\\b((?:[^>\"']|\"[^\"]*\"|'[^']*')*)>").matcher(t);
            boolean b = m.find();
            l.add(new String[] { c.toString(), b ? attr(m.group(1), "class") : "", b ? attr(m.group(1), "style") : "", limpiar(a) });
        }
        return l;
    }

    /** Una imagen o una letra del libro. Algunas editoriales cifran el principio de sus letras con el identificador del libro: no es una protección del texto y todos los lectores lo deshacen. */
    byte[] recurso(String r) throws IOException {
        byte[] b = z.leer(r);
        String como = revueltas.get(r);
        if (como == null) return b;
        byte[] k = null;
        if (como.contains("idpf")) try { k = java.security.MessageDigest.getInstance("SHA-1").digest(id.replaceAll("[ \t\r\n]", "").getBytes("UTF-8")); } catch (java.security.NoSuchAlgorithmException e) { return b; }
        else if (uuid.length() == 32) { k = new byte[16]; for (int i = 0; i < 16; i++) k[i] = (byte) Integer.parseInt(uuid.substring(i * 2, i * 2 + 2), 16); }
        if (k != null) for (int i = 0; i < Math.min(b.length, como.contains("idpf") ? 1040 : 1024); i++) b[i] ^= k[i % k.length];
        return b;
    }

    private String css(String r, int hondo) throws IOException {
        Zip.Entrada e = z.entradas.get(r);
        return e == null || e.tam > 1 << 20 || hondo > 3 ? "" : hoja(texto(r), dir(r), hondo);
    }

    private static final Pattern LLAMA = Pattern.compile("(?i)@import\\s+(?:url\\(\\s*)?[\"']?([^\"');]+)[^;]*;|url\\(\\s*[\"']?([^\"')]*)[\"']?\\s*\\)");
    /** Junta las hojas que llama y deja las direcciones como las de las imágenes. Lo que no sea del libro se queda sin dirección. */
    private String hoja(String s, String base, int hondo) throws IOException {
        StringBuffer r = new StringBuffer();
        Matcher m = LLAMA.matcher(s.replaceAll("(?s)/\\*.*?\\*/", ""));
        while (m.find()) {
            String u = m.group(1) != null ? m.group(1) : m.group(2), x = u.matches("(?i)[a-z][a-z0-9+.-]*:.*") ? "" : resolver(base, u.trim());
            m.appendReplacement(r, Matcher.quoteReplacement(m.group(1) != null ? css(x, hondo + 1) : z.entradas.containsKey(x) ? "url(\"" + url(x) + "\")" : "url(\"\")"));
        }
        m.appendTail(r);
        return r.append('\n').toString();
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
    private static final String VALEN = "p|br|em|i|b|strong|u|s|small|h1|h2|h3|h4|h5|h6|blockquote|ul|ol|li|div|span|sup|sub|hr|table|tr|td|th|tbody|thead|caption|pre|dl|dt|dd|figure|figcaption|section|article|center|cite|code|big|del|ins|address";

    /** Lo que hace falta para saber qué estilo le toca. La página lo usa para medir y luego lo quita. */
    private static String pinta(String a) {
        StringBuilder s = new StringBuilder();
        for (String n : new String[] { "class", "id", "style", "align" }) { String v = attr(a, n); if (v.length() > 0) s.append(' ').append(n).append("=\"").append(segura(v)).append('"'); }
        return s.toString();
    }
    private static String segura(String v) { return v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    /** Solo pasan etiquetas de texto, con su clase y su estilo, y las imágenes del propio libro. Así nada de lo que traiga el archivo puede ejecutarse en la app. */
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
                if (r.length() > 0 && !r.matches("[a-zA-Z]+:.*")) { r = resolver(dir(archivo), r); if (z.entradas.containsKey(r)) s.append("<img src=\"").append(url(r)).append("\" alt=\"").append(segura(attr(m.group(3), "alt"))).append('"').append(pinta(m.group(3))).append('>'); }
            } else {
                if (t.equals("a") || t.equals("font")) t = "span"; else if (t.matches("header|footer|main|aside|nav")) t = "div";
                if (!t.matches(VALEN)) continue;
                if (t.equals("br") || t.equals("hr")) { if (!cierra) s.append('<').append(t).append('>'); }
                else if (sola) s.append('<').append(t).append(pinta(m.group(3))).append("></").append(t).append('>');
                else s.append(cierra ? "</" : "<").append(t).append(cierra ? "" : pinta(m.group(3))).append('>');
            }
        }
        return s.toString();
    }

    /** La página cambia este principio por la dirección del libro. */
    private static String url(String r) {
        try { return "@/" + java.net.URLEncoder.encode(r, "UTF-8").replace("+", "%20").replace("%2F", "/"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }
}
