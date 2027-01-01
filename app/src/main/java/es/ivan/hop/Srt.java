package es.ivan.hop;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Subtítulos de texto: lee .srt, .vtt, .ass y .ssa, los mueve y los guarda como .srt. */
final class Srt {
    private Srt() { }

    static final class Frase {
        long de, a; String texto;
        Frase(long de, long a, String texto) { this.de = de; this.a = a; this.texto = texto; }
    }

    private static final Pattern TIEMPOS = Pattern.compile("(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})\\s*-->\\s*(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})");

    /** Muchos subtítulos en español antiguos no vienen en UTF-8. */
    static String texto(byte[] b) {
        if (b.length > 2 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xfe) return new String(b, 2, b.length - 2, Charset.forName("UTF-16LE"));
        if (b.length > 2 && (b[0] & 0xff) == 0xfe && (b[1] & 0xff) == 0xff) return new String(b, 2, b.length - 2, Charset.forName("UTF-16BE"));
        try { return Charset.forName("UTF-8").newDecoder().decode(ByteBuffer.wrap(b)).toString().replace("\ufeff", ""); }
        catch (CharacterCodingException e) { return new String(b, Charset.forName("windows-1252")); }
    }

    private static final String[] COMUNES = { // las palabras que más salen en unos subtítulos; la primera lista es la de español
        " que de no la el y es en lo un por qué me una te los se con para mi está pero yo eso las su tu aquí del al como más esto ya todo esta muy hay ahora estoy tengo cuando este así puedo cómo quiero gracias señor ",
        " the to and of is it that in you i a what we for me on this he do are not my no be have your with was know don't it's i'm ",
        " não uma você o os do da em um é isso eu ele com está bem mas muito aqui foi que de para se ela meu sim vou estou por quê obrigado ",
        " il di che non la è un per sono mi si ho una ma cosa lo ti hai con questo sei qui bene come del ci della così perché ",
        " je vous de le la les est pas et un une que il tu ne à ça des on en ce c'est qui nous mais pour dans j'ai oui moi ",
        " ich sie das ist du nicht die und es der wir zu ein in mir mit was wie ja auf so haben hier den er eine für " };

    /** Si están en español, mirando lo que dicen: el nombre del archivo muchas veces no lo cuenta o engaña. */
    static boolean espanol(List<Frase> l) {
        int[] n = new int[COMUNES.length];
        int todas = 0, signos = 0;
        for (Frase f : l) {
            if (f.texto.indexOf('¿') >= 0 || f.texto.indexOf('¡') >= 0) signos++;
            for (String p : f.texto.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}'’]+")) if (p.length() > 0) {
                todas++;
                for (int i = 0; i < n.length; i++) if (COMUNES[i].contains(" " + p.replace('’', '\'') + " ")) n[i]++;
            }
            if (todas > 6000) break;
        }
        if (l.size() < 10 || n[0] < todas * .15) return false; // cuatro carteles no son unos subtítulos
        if (signos >= 5 && signos * 50 > l.size()) return true;
        for (int i = 1; i < n.length; i++) if (n[i] >= n[0]) return false;
        return true;
    }

    private static final java.util.regex.Pattern AQUI = java.util.regex.Pattern.compile("os|vosotr[oa]s|vuestr[oa]s?|sois|\\p{L}+(?:áis|éis)|(?:mirad|venid|dejad|callad|esperad|escuchad|decid|marchaos|callaos|daos)\\p{L}*"),
        AQUI2 = Pattern.compile("coches?|móvil(?:es)?|ordenador(?:es)?|gilipollas|joder|hostias?|cog(?:er|ido|es|ed|emos|eré)|cojo|enfad(?:ad[oa]s?|ar|es)|conducir|conduc(?:es|ía)|conduzco|aparca(?:r|do|miento)?|zumo|chaval(?:es|a)?|patatas|follar|cabre(?:ad[oa]s?|ar)|capullo|guay|cabrón|piso|vale"),
        ALLI = Pattern.compile("carros?|celular(?:es)?|computadoras?|ahorita|enoj(?:ad[oa]s?|ar|es|o|a)|apúr(?:ate|ense|ese)|jal(?:ar|a|e)|platicar|güey|wey|pendej[oa]s?|carajo|acá|jugo|estacionamiento|refrigerador|cobijas?|checar|rentar|boletos?|chequear|demonios|rayos|manej(?:ar|as|o|aba)|papas|lentes|ustedes|(?:vengan|miren|esperen|escuchen|cállense|váyanse|siéntense|déjenme|díganme|oigan)");

    /** 1 si es español de España, -1 si es latino, 0 si no está claro. Se nota en el vosotros, que allí no existe, y en palabras como coche o carro. */
    static int region(List<Frase> l) {
        int si = 0, otras = 0, no = 0;
        for (Frase f : l) for (String p : f.texto.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}]+")) {
            if (p.length() < 2) continue;
            if (AQUI.matcher(p).matches()) si++; else if (AQUI2.matcher(p).matches()) otras++; else if (ALLI.matcher(p).matches()) no++;
        }
        if (si >= 3 && si * 4 > no) return 1;
        int d = si * 3 + otras - no;
        return d >= 4 && d > no ? 1 : d <= -4 && no > (si * 3 + otras) * 2 ? -1 : 0;
    }

    static List<Frase> leer(String s) {
        List<Frase> r = new ArrayList<Frase>();
        if (s.contains("[Events]")) {
            String[] campos = {};
            for (String l : s.split("\\r?\\n")) {
                if (l.startsWith("Format:") && s.indexOf(l) > s.indexOf("[Events]")) campos = l.substring(7).toLowerCase(java.util.Locale.ROOT).replace(" ", "").split(",");
                if (!l.startsWith("Dialogue:") || campos.length == 0) continue;
                String[] c = l.substring(9).trim().split(",", campos.length);
                long a = -1, b = -1; String t = "";
                for (int i = 0; i < c.length; i++) { if (campos[i].equals("start")) a = ass(c[i]); else if (campos[i].equals("end")) b = ass(c[i]); else if (campos[i].equals("text")) t = limpioAss(c[i]); }
                if (a >= 0 && b > a && t.length() > 0) r.add(new Frase(a, b, t));
            }
        } else for (String bloque : s.replace("\r", "").split("\\n[ \\t]*\\n+")) {
            Matcher m = TIEMPOS.matcher(bloque);
            if (!m.find()) continue;
            int fin = bloque.indexOf('\n', m.end());
            String t = fin < 0 ? "" : bloque.substring(fin + 1).trim();
            if (t.length() > 0) r.add(new Frase(ms(m, 1), ms(m, 5), limpio(t)));
        }
        ordenar(r);
        // Los efectos de los .ass repiten la misma frase a trozos: se junta en una
        List<Frase> j = new ArrayList<Frase>();
        for (Frase f : r) { Frase u = null; for (int i = j.size() - 1; i >= Math.max(0, j.size() - 4) && u == null; i--) if (j.get(i).texto.equals(f.texto) && f.de <= j.get(i).a + 60) u = j.get(i); if (u == null) j.add(f); else u.a = Math.max(u.a, f.a); }
        return j;
    }

    static void ordenar(List<Frase> l) { Collections.sort(l, new Comparator<Frase>() { @Override public int compare(Frase x, Frase y) { return Long.compare(x.de, y.de); } }); }

    private static long ms(Matcher m, int i) {
        String f = (m.group(i + 3) + "00").substring(0, 3);
        return (m.group(i) == null ? 0 : Long.parseLong(m.group(i)) * 3600000) + Long.parseLong(m.group(i + 1)) * 60000 + Long.parseLong(m.group(i + 2)) * 1000 + Long.parseLong(f);
    }

    private static long ass(String s) {
        Matcher m = Pattern.compile("(\\d+):(\\d+):(\\d+)[.,](\\d{1,3})").matcher(s);
        return m.find() ? Long.parseLong(m.group(1)) * 3600000 + Long.parseLong(m.group(2)) * 60000 + Long.parseLong(m.group(3)) * 1000 + Long.parseLong((m.group(4) + "00").substring(0, 3)) : -1;
    }

    /** Se queda solo la cursiva. */
    static String limpio(String t) { return t.replaceAll("\\{[^}]*\\}", "").replaceAll("(?i)<(?!/?i>)[^>]*>", "").replace("&nbsp;", " ").replace("&lrm;", "").trim(); }
    static String limpioAss(String t) { return t.matches(".*\\{[^}]*\\\\p[1-9].*") ? "" : t.replaceAll("\\{[^}]*\\\\i1[^}]*\\}", "<i>").replaceAll("\\{[^}]*\\\\i0[^}]*\\}", "</i>").replaceAll("\\{[^}]*\\}", "").replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ").trim(); }

    static String escribir(List<Frase> l) {
        StringBuilder s = new StringBuilder();
        int n = 0;
        for (Frase f : l) if (f.a > 0) s.append(++n).append('\n').append(hora(Math.max(0, f.de))).append(" --> ").append(hora(f.a)).append('\n').append(f.texto).append("\n\n");
        return s.toString();
    }

    /** Para la tele. Las líneas vacías partirían la frase, y los signos de HTML la romperían. */
    static String vtt(List<Frase> l) {
        StringBuilder s = new StringBuilder("WEBVTT\n\n");
        for (Frase f : l) {
            String t = f.texto.replaceAll("[“”„‟″]", "\"").replaceAll("[‘’]", "'").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replaceAll("(?i)&lt;(/?)i&gt;", "<$1i>").replaceAll("\\s*\n\\s*", "\n").trim();
            if (f.a > 0 && f.a > f.de && t.length() > 0) s.append(hora(Math.max(0, f.de)).replace(',', '.')).append(" --> ").append(hora(f.a).replace(',', '.')).append('\n').append(t).append("\n\n");
        }
        return s.toString();
    }

    private static String hora(long t) { return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d,%03d", t / 3600000, t / 60000 % 60, t / 1000 % 60, t % 1000); }

    static List<Frase> mover(List<Frase> l, double escala, long ms) {
        List<Frase> r = new ArrayList<Frase>();
        for (Frase f : l) r.add(new Frase(Math.round(f.de * escala) + ms, Math.round(f.a * escala) + ms, f.texto));
        return r;
    }
}
