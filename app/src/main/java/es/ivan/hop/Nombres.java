package es.ivan.hop;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Saca serie, temporada, capítulo o peli del nombre del archivo y de sus carpetas. */
final class Nombres {
    private Nombres() { }

    private static final int I = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern SXE = Pattern.compile("(?<![a-z0-9])[st](\\d{1,2})[ ._-]*(?:e|ep|cap)[ ._]*(\\d{1,4})(?!\\d)", I);
    private static final Pattern NXN = Pattern.compile("(?<!\\d)(\\d{1,2})x(\\d{2,3})(?!\\d)", I);
    private static final Pattern LARGO = Pattern.compile("(?:temporada|temp|season)[ ._]*(\\d{1,2})\\D{1,12}?(?:episodio|episode|cap[ií]tulo|cap|ep)[ ._]*(\\d{1,4})", I);
    private static final Pattern SOLO_CAP = Pattern.compile("(?<![a-z])(?:episodio|episode|cap[ií]tulo|cap|ep|e)[ ._]*(\\d{1,4})(?!\\d)", I);
    private static final Pattern GUION = Pattern.compile("\\s-\\s*(\\d{1,4})(?:v\\d)?(?=\\s|$)");
    private static final Pattern CARPETA_T = Pattern.compile("^(?:temporada|temp|season|s|t)[ ._]*(\\d{1,2})$", I);
    private static final Pattern ANIO = Pattern.compile("[(\\[]?\\b((?:19|20)\\d{2})\\b[)\\]]?");
    private static final Pattern ANIO_PAR = Pattern.compile("[(\\[]((?:19|20)\\d{2})[)\\]]");
    private static final Pattern BASURA = Pattern.compile("(?<![a-z0-9])(?:\\d{3,4}[pi]|4k|uhd|hdr10?|bluray|blu-ray|bdrip|brrip|web-?dl|web-?rip|hdtv|dvdrip|x26[45]|h\\.?26[45]|hevc|avc|av1|"
            + "10bits?|aac|ac3|e-?ac3|dts|flac|multi|dual|castellano|latino|vose|spanish|remux|proper|repack|amzn|nf|dsnp)(?![a-z0-9]).*$", I);
    private static final Pattern GENERICA = Pattern.compile("^(?:movies|pel[ií]culas|pelis|series?|anime|v[ií]deos?|downloads?|descargas?|dcim|camera|storage|emulated|0|hop|entrada|tv|tv shows|shows)$", I);

    private static final Pattern TEMP_TITULO = Pattern.compile("^(.{2,}?)[ ._-]+(?:(\\d)(?:st|nd|rd|th|ª|a) (?:season|temporada|temp)|(?:season|temporada|temp|s|t)[ ._]?(\\d{1,2})|(ii|iii|iv))$", I);
    /** "Mob Psycho 100 II", "Dr. Stone 2nd Season": {título, temporada}. Null si el título no la lleva. */
    static String[] conTemporada(String t) {
        Matcher m = TEMP_TITULO.matcher(t.trim());
        if (!m.matches()) return null;
        String n = m.group(4) == null ? m.group(2) != null ? m.group(2) : m.group(3) : String.valueOf(m.group(4).equalsIgnoreCase("iv") ? 4 : m.group(4).length());
        return Integer.parseInt(n) < 1 ? null : new String[] { titulo(m.group(1)), String.valueOf(Integer.parseInt(n)) };
    }

    static Ficha leer(String ruta) { return leer(ruta, false); }

    /** Con peli=true no busca capítulos: es lo que se hace en la carpeta de pelis. */
    static Ficha leer(String ruta, boolean peli) {
        String k = (peli ? "p" : "v") + ruta;
        Ficha s = LEIDAS.get(k), f = new Ficha();
        if (s == null) LEIDAS.put(k, s = descifrar(ruta, peli));
        f.ruta = s.ruta; f.tipo = s.tipo; f.titulo = s.titulo; f.temporada = s.temporada; f.capitulo = s.capitulo; f.anio = s.anio;
        return f;
    }

    /** Descifrar un nombre es lo que más tarda al preparar la pantalla y siempre da lo mismo: se recuerdan los últimos. */
    private static <T> java.util.Map<String, T> recuerdo(final int n) {
        return java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, T>(256, .75f, true) { @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, T> e) { return size() > n; } });
    }
    private static final java.util.Map<String, Ficha> LEIDAS = recuerdo(3000);
    private static final java.util.Map<String, String> NORMALES = recuerdo(4000);

    private static Ficha descifrar(String ruta, boolean peli) {
        String[] p = ruta.split("/");
        String nombre = p[p.length - 1].replaceFirst("\\.[A-Za-z0-9]{2,4}$", "");
        Ficha f = new Ficha();
        f.ruta = ruta;

        // Carpetas: la de temporada, y la primera por encima que no sea genérica
        String carpeta = null;
        int temporadaCarpeta = -1;
        boolean anime = false;
        for (int i = p.length - 2; i >= 0; i--) {
            String c = p[i].trim();
            if (c.equalsIgnoreCase("anime")) anime = true;
            Matcher t = CARPETA_T.matcher(c);
            if (t.matches()) { if (temporadaCarpeta < 0) temporadaCarpeta = Integer.parseInt(t.group(1)); }
            else if (carpeta == null && c.length() > 0 && !GENERICA.matcher(c).matches()) carpeta = c;
        }

        String limpio = nombre;
        if (nombre.startsWith("[") && nombre.indexOf(']') > 0 && nombre.indexOf(']') < nombre.length() - 3) {
            limpio = nombre.substring(nombre.indexOf(']') + 1).trim(); // "[Grupo] Serie - 05 [1080p]"
        }

        int corte = -1;
        Matcher m;
        if (peli) corte = 0;
        else if ((m = SXE.matcher(limpio)).find() || (m = LARGO.matcher(limpio)).find() || (m = NXN.matcher(limpio)).find()) {
            f.temporada = Integer.parseInt(m.group(1));
            f.capitulo = Integer.parseInt(m.group(2));
            corte = m.start();
        } else if ((m = SOLO_CAP.matcher(limpio)).find() || (m = GUION.matcher(sinPuntos(limpio))).find()) {
            f.capitulo = Integer.parseInt(m.group(1));
            if (temporadaCarpeta >= 0) f.temporada = temporadaCarpeta;
            corte = m.start();
        } else if (temporadaCarpeta >= 0 && (m = Pattern.compile("^(\\d{1,4})(?!\\d)").matcher(limpio)).find()) {
            f.temporada = temporadaCarpeta; // "Dark/Temporada 1/03.mkv"
            f.capitulo = Integer.parseInt(m.group(1));
            corte = 0;
        }

        if (f.episodio()) {
            String t = titulo(limpio.substring(0, corte));
            Matcher a = ANIO_PAR.matcher(t);
            if (a.find()) t = titulo(t.substring(0, a.start()));
            if (t.isEmpty() && carpeta != null) t = titulo(ANIO_PAR.matcher(carpeta).replaceAll(""));
            String[] dos = f.temporada == 1 && (anime || nombre.startsWith("[") || !SXE.matcher(limpio).find()) ? conTemporada(t) : null;
            if (dos != null) { t = dos[0]; f.temporada = Integer.parseInt(dos[1]); }
            f.titulo = t.isEmpty() ? "Sin nombre" : t;
            f.tipo = anime || nombre.startsWith("[") ? Ficha.ANIME : Ficha.SERIE;
        } else {
            String t = limpio;
            // El año bueno es el que va entre paréntesis o, si no, el último: "Blade Runner 2049 (2017)"
            Matcher a = ANIO_PAR.matcher(t);
            int desde = -1;
            if (a.find() && a.start() > 0) { desde = a.start(); f.anio = Integer.parseInt(a.group(1)); }
            else {
                a = ANIO.matcher(BASURA.matcher(t).replaceFirst(""));
                while (a.find()) if (a.start() > 0) { desde = a.start(); f.anio = Integer.parseInt(a.group(1)); }
                // Un año suelto solo cuenta si detrás venía calidad o códec: "Blade Runner 2049" es título
                if (desde > 0 && !BASURA.matcher(t).find()) { desde = -1; f.anio = 0; }
            }
            f.titulo = titulo(desde > 0 ? t.substring(0, desde) : t);
            if (f.titulo.isEmpty()) f.titulo = nombre;
        }
        return f;
    }

    private static String sinPuntos(String s) { return s.replace('_', ' ').replace('.', ' '); }

    private static String titulo(String s) {
        s = BASURA.matcher(s).replaceFirst("");
        // Los puntos hacen de espacio solo si no hay espacios de verdad ("Dr. Stone" se queda igual)
        s = s.replace('_', ' ');
        if (!s.trim().contains(" ")) s = s.replace('.', ' ');
        s = s.replaceAll("[\\[{(][^\\])}]*$", "").replaceAll("\\s+", " ");
        return s.replaceAll("^[\\s\\-–.]+|[\\s\\-–]+$", "").trim();
    }

    static boolean esVideo(String n) { return n.toLowerCase(Locale.ROOT).matches(".*\\.(mkv|mp4|m4v|avi|webm|mov|ts)"); }
    /**
     * Si al borrar este vídeo sobra este subtítulo de su carpeta. Los que se llaman como él, salvo que sean de otro con el nombre más largo
     * ("Heat 2.srt" no es de "Heat.mkv"). Si es una peli sola en su propia carpeta, todos.
     */
    static boolean sobraCon(String video, String sub, java.util.List<String> videos, boolean suCarpeta) {
        if (!esSubtitulo(sub)) return false;
        String v = video.replaceFirst("\\.[^.]+$", "").toLowerCase(Locale.ROOT), s = sub.toLowerCase(Locale.ROOT);
        for (String o : videos) {
            String x = o.replaceFirst("\\.[^.]+$", "").toLowerCase(Locale.ROOT);
            if (x.length() > v.length() && s.startsWith(x) || !o.equals(video) && x.equals(v)) return false; // de otro, o de los dos
        }
        return suCarpeta && videos.size() == 1 || s.startsWith(v) && !s.substring(v.length()).matches("[\\p{L}\\p{N}].*|\\s+[\\p{L}\\p{N}].*");
    }

    static boolean esSubtitulo(String n) { return n.toLowerCase(Locale.ROOT).matches(".*\\.(srt|ass|ssa|vtt|ttml)"); }
    static boolean carpetaDeSubtitulos(String n) { return normal(n).matches("(subs?|subtitles?|subtitulos?)( .*)?"); }

    /**
     * Cuánto encaja un subtítulo con un vídeo: 4 se llaman igual, 3 mismo título y capítulo, 2 mismo capítulo en la carpeta de esa serie,
     * 1 no hay otro vídeo con el que confundirse, 0 no es suyo.
     * solo: es el único vídeo de la carpeta. misma: todos los vídeos de la carpeta son de la misma serie.
     */
    static int encaja(String video, String sub, boolean solo, boolean misma) {
        String dir = video.substring(0, video.lastIndexOf('/') + 1);
        String v = video.substring(dir.length()).replaceFirst("\\.[^.]+$", "").toLowerCase(Locale.ROOT), b = sub.toLowerCase(Locale.ROOT);
        if (b.startsWith(v) && !b.substring(v.length()).matches("[a-z0-9].*")) return 4;
        Ficha f = leer(video), s = leer(dir + sub);
        String t = normal(f.titulo), u = normal(s.titulo);
        boolean titulo = !u.isEmpty() && ((" " + u + " ").contains(" " + t + " ") || (" " + t + " ").contains(" " + u + " "));
        if (f.episodio()) {
            if (s.episodio()) return s.capitulo != f.capitulo || s.temporada != f.temporada ? 0 : titulo ? 3 : misma ? 2 : 0;
            Matcher m = Pattern.compile("(?<!\\d)\\d{1,3}(?!\\d)").matcher(sub.replaceFirst("\\.[^.]+$", "")); // "03.srt", "Capitulo tres 03 castellano.srt"
            if (m.find()) return misma && Integer.parseInt(m.group()) == f.capitulo ? 2 : 0;
        } else {
            if (s.episodio()) return 0;
            if (titulo && (s.anio == 0 || f.anio == 0 || s.anio == f.anio)) return 3;
        }
        return solo ? 1 : 0;
    }

    /** Qué guarda una de las carpetas que hay dentro de la de Hop: serie, anime, peli, leer o copias. Null si no es ninguna de esas. */
    static String categoria(String carpeta) {
        String n = normal(carpeta);
        return n.matches("series?") ? "serie" : n.equals("anime") ? "anime" : n.matches("pelis?|peliculas?|movies") ? "peli" : n.matches("libros?|lectura|manga|mangas|comics?|novelas?") ? "leer" : n.equals("copias") ? "copias" : n.equals("youtube") ? Ficha.YOUTUBE : null;
    }

    /** Los vídeos descargados de YouTube van en una carpeta que se llame así, esté donde esté, o en la que crea NewPipe. */
    static boolean deYoutube(String ruta) { return ruta.toLowerCase(Locale.ROOT).matches(".*/(youtube|newpipe)/.*"); }

    /** Un vídeo de YouTube tal como se llama: ni temporadas, ni años, ni nada que adivinar. */
    static Ficha youtube(String ruta) {
        Ficha f = new Ficha();
        f.ruta = ruta; f.tipo = Ficha.YOUTUBE;
        f.titulo = ruta.substring(ruta.lastIndexOf('/') + 1).replaceFirst("\\.[A-Za-z0-9]{2,4}$", "").replace(" _ ", " | ").replaceAll("(?<=\\p{L})_(?=(?:s|t|re|ll|ve|d|m)\\b)", "'").replace('_', ' ').replaceAll("\\s+", " ").trim();
        return f;
    }

    private static final String Y = "(?<![\\p{L}\\d])", Z = "(?![\\p{L}\\d])";
    private static final int IU = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern
        YT_DOS = Pattern.compile(Y + "(?:s|t|temporada|season|temp\\.?)\\s*(\\d{1,2})\\s*[-:.,|]?\\s*(?:e|ep|eps|cap|c|cap[ií]tulo|episodio|episode)\\.?\\s*#?(\\d{1,4})" + Z + "|" + Y + "(\\d{1,2})x(\\d{1,3})" + Z, IU),
        YT_CAP = Pattern.compile(Y + "(?:cap[ií]tulo|cap|episodio|episode|epis|eps|ep)\\.?\\s*(?:n[º°o]\\.?\\s*)?#?\\s*(\\d{1,4})" + Z + "|#\\s*(\\d{1,4})" + Z + "|\\s[-–—]\\s(\\d{1,3})(?=\\s*(?:$|[-–—|\\[(]))", IU),
        YT_TEMP = Pattern.compile(Y + "(?:temporada|season|temp\\.?|t|s)\\s*(\\d{1,2})" + Z + "|" + Y + "(\\d{1,2})\\s*(?:ª|º|a|st|nd|rd|th)?\\s+(?:temporada|season)" + Z, IU),
        YT_TITULO = Pattern.compile("[《『「]\\s*([^》』」]{2,}?)\\s*[》』」]"),
        YT_RUIDO = Pattern.compile("(?:^|(?<=\\s))(?:completos?|completas?|hd|full hd|uhd|4k|2160p|1080p|720p|(?:sub(?:titulad[ao]|s)?|audio|doblad[ao]|en)\\s+(?:al?\\s+)?(?:español|castellano|latino|ingl[eé]s|english)(?:\\s+latino)?|(?:english|eng|spanish|multi)[ -]?subs?|gratis|oficial|official|estreno|anime|serie)(?=\\s|$|[.,:!|])", IU);

    /** Un vídeo de YouTube que es un capítulo: de qué serie, temporada y número, según su título. Null si no lo dice. */
    static Ficha capituloYoutube(String ruta) {
        String t = youtube(ruta).titulo;
        Matcher en = YT_TITULO.matcher(t), dos = YT_DOS.matcher(t), cap = YT_CAP.matcher(t), temp = YT_TEMP.matcher(t);
        int desde, numero, temporada = 1;
        if (dos.find()) {
            desde = dos.start();
            boolean x = dos.group(1) == null;
            temporada = Integer.parseInt(dos.group(x ? 3 : 1)); numero = Integer.parseInt(dos.group(x ? 4 : 2));
        } else if (cap.find()) {
            desde = cap.start();
            numero = Integer.parseInt(cap.group(1) != null ? cap.group(1) : cap.group(2) != null ? cap.group(2) : cap.group(3));
            if (temp.find()) {
                temporada = Integer.parseInt(temp.group(1) != null ? temp.group(1) : temp.group(2));
                desde = Math.min(desde, temp.start());
            }
        } else return null;
        String n = en.find() ? en.group(1) : nombreYoutube(t.substring(0, desde));
        if (n.length() < 2) for (String p : YT_TEMP.matcher(YT_CAP.matcher(t.substring(desde)).replaceAll(" | ")).replaceAll(" | ").split("\\s*[|]\\s*|\\s+[-–—]\\s+|^\\s*[:.,]")) { n = nombreYoutube(p); if (n.length() > 1) break; } // "Capítulo 3 | Serie"
        if (normal(n).length() < 2) return null;
        Ficha f = new Ficha();
        f.ruta = ruta; f.tipo = Ficha.SERIE; f.titulo = n; f.temporada = Math.max(0, temporada); f.capitulo = numero;
        return f;
    }

    /** "Serie S01E05", como lo guarda Hop: el nombre va tal cual. */
    static Ficha capituloEscrito(String s) {
        Matcher m = Pattern.compile("(.*) S(\\d{2,})E(\\d{2,})").matcher(s);
        if (!m.matches()) return null;
        Ficha f = new Ficha();
        f.tipo = Ficha.SERIE; f.titulo = m.group(1); f.temporada = Integer.parseInt(m.group(2)); f.capitulo = Integer.parseInt(m.group(3));
        return f;
    }

    private static final Pattern YT_OTRA_COSA = Pattern.compile(Y + "(?:reacci[oó]n|reaccion\\p{L}*|react\\p{L}*|rese[ñn]a|review|tr[aá]iler|avances?|preview|teaser|promo|resumen|resumid[oa]|recap|summary|explicad[oa]|explained|an[aá]lisis|analysis|breakdown|clips?|escenas?|scenes?|mejores momentos|best moments|highlights?|ost|opening|ending|amv|soundtrack|entrevista|interview|making of|detr[aá]s de|behind the scenes|teor[ií]as?|theory|curiosidades|parodia|parody|cover|gameplay|directo|podcast|shorts?|vs)" + Z, IU);

    /**
     * Si este vídeo se puede meter en la serie sin preguntar: dice capítulo, se llama exactamente igual, dura parecido al que marcaste tú
     * y no es un tráiler, un resumen, una reacción o algo así. Ante la duda se queda en YouTube.
     */
    static boolean seguroDe(Ficha capitulo, String serie, long duracion, long referencia) {
        if (capitulo == null || !normal(capitulo.titulo).equals(normal(serie)) || duracion <= 0 || referencia <= 0) return false;
        if (duracion < referencia * 6 / 10 || duracion > referencia * 22 / 10) return false; // los especiales dobles sí
        String t = normal(youtube(capitulo.ruta).titulo), n = normal(serie);
        return !YT_OTRA_COSA.matcher((" " + t + " ").replace(" " + n + " ", " ")).find();
    }

    /** Lo que queda de un trozo de título sin corchetes, calidades ni idiomas. */
    private static String nombreYoutube(String s) {
        s = s.replaceAll("\\[[^\\]]*(?:\\]|$)|【[^】]*(?:】|$)|\\([^)]*(?:\\)|$)", " ");
        String r = "";
        for (String p : s.split("\\|")) { // "Canal | Serie" o "Serie | Título": vale el último que diga algo
            p = YT_RUIDO.matcher(p).replaceAll(" ").replaceAll("\\s+", " ").replaceAll("^[\\s:.,!|–—-]+|[\\s:.,|–—-]+$", "");
            if (normal(p).length() > 1) r = p;
        }
        return r;
    }

    /** La categoría de un archivo por la primera carpeta de su ruta dentro de la de Hop. */
    static String dentro(String ruta) { int i = ruta.indexOf('/'); return i < 0 ? null : categoria(ruta.substring(0, i)); }

    /** Para proponer, no para decidir: palabras del título que salen en el subtítulo, y el año. Sirve cuando uno está en español y el otro en inglés. */
    static int parecido(String video, String sub) {
        Ficha f = leer(video);
        String n = " " + normal(sub.replaceFirst("\\.[^.]+$", "")) + " ";
        int p = f.anio > 0 && n.contains(" " + f.anio + " ") ? 2 : 0;
        for (String x : normal(f.titulo).split(" ")) if (x.length() > 2 && !x.matches("the|and|los|las|del|una|por|con|que") && n.contains(" " + x + " ")) p++;
        return p;
    }

    /** Los que Hop no sabe abrir, para decirlo en vez de callar. */
    static boolean ajeno(String n) { return n.toLowerCase(Locale.ROOT).matches(".*\\.(cbr|rar|cb7|7z|mobi|azw|azw3|kfx|djvu|docx?|sub|idx|sup|cbt)"); }

    /** Para poner antes los que están en español. */
    static boolean carteles(String n) { return (" " + normal(n) + " ").matches(".* (forced|forzados?|forzosos?|carteles|signs|songs) .*"); }

    /** Lo que dice de su español el nombre de un subtítulo o de una pista: 1 de España, -1 latino, 0 nada. */
    static int region(String n) {
        String s = " " + normal(n) + " ";
        return s.matches(".* (latin|latino|latinoamerica\\p{L}*|latam|latinoamerican\\p{L}*|es la|es lat|es 419|spa 419|es mx|es ar|mexic\\p{L}*|argentin\\p{L}*|hispanoamerica) .*") || s.contains(" latin america") ? -1
            : s.matches(".* (castellano|castilian|espana|spain|es es|european spanish|spanish european|spanish eu|iberian|iberico|europeo) .*") ? 1 : 0;
    }

    static boolean espanol(String n) { return (" " + normal(n) + " ").matches(".* (es|esp|spa|spanish|espanol|castellano|latino|es es|es la) .*"); }

    static String normal(String s) {
        String r = NORMALES.get(s);
        if (r == null) { r = normalizar(s); if (s.length() < 300) NORMALES.put(s, r); }
        return r;
    }

    private static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
