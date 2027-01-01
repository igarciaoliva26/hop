package es.ivan.hop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Se ejecuta en el PC, sin móvil. */
public final class Pruebas {
    static int fallos, total;
    static void igual(Object e, Object r, String que) {
        total++;
        if (!String.valueOf(e).equals(String.valueOf(r))) { fallos++; System.out.println("FALLO " + que + ": esperaba [" + e + "], sale [" + r + "]"); }
    }
    static void nombre(String ruta, String esperado) {
        Ficha f = Nombres.leer(ruta);
        igual(esperado, f.tipo + " | " + f.titulo + " | " + f.etiqueta(), ruta);
    }
    static Ficha cap(String t, int s, int e, boolean visto, long pos, long ultima) {
        Ficha f = new Ficha(); f.tipo = "serie"; f.titulo = t; f.temporada = s; f.capitulo = e; f.visto = visto; f.posicion = pos; f.ultima = ultima;
        f.duracion = 45 * 60000L; f.archivo = s * 100 + e; return f;
    }
    static String toca(Ficha... g) { Motor.Propuesta p = Motor.siguiente(Arrays.asList(g)); return p == null ? "nada" : p.f.etiqueta() + (p.falta ? " (hueco)" : ""); }

    static final java.util.Map<String, Integer> VUELTAS = new java.util.HashMap<String, Integer>();
    /** "sD9": una serie que empieza por D y se vio en el momento 9; 0 es sin empezar. Los puntos bajan según el orden. */
    static String llenar(String q, String... fuera) {
        String n = "Dark Fargo Lost Monk Nip Heat Frieren Vagabond Olmos"; List<Obra> o = new ArrayList<Obra>(); List<Datos.Leyendo> l = new ArrayList<Datos.Leyendo>(); List<String[]> f = new ArrayList<String[]>();
        for (String x : fuera) f.add(new String[] { x, "peli", null });
        int i = 100;
        for (String x : q.split(" ")) if (x.length() > 0) {
            String t = ""; for (String y : n.split(" ")) if (x.charAt(1) == 'R' ? y.equals("Frieren") : y.charAt(0) == x.charAt(1) && !y.equals("Frieren")) t = y;
            long u = Long.parseLong(x.substring(2)); char k = x.charAt(0);
            if (k == 'l' || k == 'm') { Datos.Leyendo d = new Datos.Leyendo(); d.titulo = t; d.categoria = k == 'l' ? "libro" : "manga"; d.total = 9; d.ultima = u; l.add(d); }
            else { Obra b = new Obra(); b.titulo = t; b.tipo = k == 's' ? "serie" : k == 'a' ? "anime" : "peli"; b.ultima = u; b.puntos = i--; b.sig = new Motor.Propuesta(); o.add(b); }
        }
        String r = "";
        for (Huecos.Hueco h : Huecos.elegir(o, l, VUELTAS, f)) r += " " + "sapl".charAt(h.cual) + ":" + (h.obra != null ? h.obra.titulo : h.leo != null ? h.leo.titulo : "-" + h.titulo) + (h.propuesta && h.titulo == null ? "*" : "") + (h.otra ? "+" : "");
        return r.trim();
    }

    static java.io.File zip(String... x) throws Exception {
        java.io.File f = java.io.File.createTempFile("hop", ".zip"); java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(f));
        for (int i = 0; i < x.length; i += 2) {
            byte[] d = x[i + 1].getBytes("UTF-8"); java.util.zip.ZipEntry e = new java.util.zip.ZipEntry(x[i]);
            if (i % 4 == 0) { e.setMethod(java.util.zip.ZipEntry.STORED); e.setSize(d.length); java.util.zip.CRC32 c = new java.util.zip.CRC32(); c.update(d); e.setCrc(c.getValue()); }
            z.putNextEntry(e); z.write(d); z.closeEntry();
        }
        z.close(); return f;
    }
    static Zip abrir(java.io.File f) throws Exception { return new Zip(new java.io.FileInputStream(f).getChannel()); }
    static String orden(String r, String obliga) { java.util.Map<String, String> t = new java.util.HashMap<String, String>(); t.put("s|dr stone", "anime"); Orden.Destino d = Orden.de(r, t, obliga); return d == null ? "nada" : d.k + " | " + d.titulo + " | " + d.etiqueta + " | " + d.carpeta; }


    /** Positivos con archivo (1 y 2 vistos), negativo a medias. */
    static Obra obra(String t, int n, int[] temps, int... caps) {
        List<Ficha> l = new ArrayList<Ficha>();
        for (int c : caps) { Ficha f = cap(t, 1, Math.abs(c), c == 1 || c == 2, c < 0 ? 26 * 60000L : 0, c <= 2 ? 1000 + Math.abs(c) : 0); f.bytes = 1L << 30; l.add(f); }
        java.util.Map<String, Obra.Info> m = new java.util.HashMap<String, Obra.Info>();
        Obra.Info i = new Obra.Info(); i.temporadas = temps != null ? temps : n > 0 ? new int[] {n} : new int[0];
        if (i.temporadas.length > 0) m.put(l.get(0).grupo(), i);
        return Calculo.obras(l, m, new java.util.HashMap<String, Long>(), Motor.proponer(l, 5000, new double[3])).get(0);
    }
    static Datos.Rato rato(String k, String t, long i, int min) { Datos.Rato r = new Datos.Rato(); r.categoria = k; r.titulo = t; r.detalle = ""; r.inicio = i; r.duro = min * 60000L; return r; }

    static void nuevas() throws Exception {
        // Manga
        for (String[] x : new String[][] { { "Vagabond - Tomo 05.cbz", "Vagabond | Tomo 5" }, { "Vagabond v12 (2004) [Digital].cbz", "Vagabond | Tomo 12" }, { "Tomo 01.cbz", " | Tomo 1" }, { "Berserk Cap 12.5.zip", "Berserk | Capítulo 12,5" },
                { "One Piece 1044.cbz", "One Piece | Tomo 1044" }, { "Akira.cbz", "Akira | Akira" }, { "20th Century Boys 03.cbz", "20th Century Boys | Tomo 3" }, { "Saga_Vol.2_Ch.7.cbz", "Saga | Capítulo 7" } }) { Comic.Parte p = Comic.parte(x[0]); igual(x[1], p.titulo + " | " + p.nombre, x[0]); }
        Zip z = abrir(zip("b/10.jpg", "diez", "b/2.jpg", "dos", "b/1.PNG", "uno", "ComicInfo.xml", "<x/>", "__MACOSX/b/._1.jpg", "no", "b/.oculta.jpg", "no"));
        igual("[b/1.PNG, b/2.jpg, b/10.jpg]", Comic.paginas(z), "páginas en orden"); igual("diez dos uno", new String(z.leer("b/10.jpg")) + " " + new String(z.leer("b/2.jpg")) + " " + new String(z.leer("b/1.PNG")), "se lee cada página, comprimida o no");
        String e = ""; java.io.File roto = zip("a.jpg", new String(new char[5000]).replace("\0", "abc"), "b.jpg", new String(new char[5000]).replace("\0", "xyz")); java.io.RandomAccessFile ra = new java.io.RandomAccessFile(roto, "rw"); ra.setLength(roto.length() - 200); ra.close();
        try { abrir(roto); } catch (java.io.IOException x) { e = x.getMessage(); } igual("no es un .zip o está cortado", e, "archivo cortado");
        // Libros
        String opf = "<package xmlns:dc='x'><metadata><dc:title>El  tranv&#237;a &amp; yo</dc:title><dc:creator opf:role='aut'>Ana Ruiz</dc:creator><meta name=\"cover\" content=\"cub\"/></metadata><manifest><item id=\"cub\" href=\"img/cubierta%201.jpg\" media-type=\"image/jpeg\"/><item id=\"n\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>"
                + "<item id=\"c0\" href=\"t/cub.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"c1\" href=\"t/1.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"c1b\" href=\"t/1b.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"c2\" href=\"t/2.xhtml\" media-type=\"application/xhtml+xml\"/></manifest>"
                + "<spine toc=\"n\"><itemref idref=\"c0\"/><itemref idref=\"c1\"/><itemref idref=\"c1b\"/><itemref idref=\"c2\"/></spine></package>";
        String ncx = "<ncx><navMap><navPoint id='a'><navLabel><text>Uno &amp; medio</text></navLabel><content src=\"t/1.xhtml#x\"/><navPoint id='b'><navLabel><text>Dentro</text></navLabel><content src=\"t/1.xhtml#y\"/></navPoint></navPoint><navPoint><navLabel><text>Dos</text></navLabel><content src='t/2.xhtml'/></navPoint></navMap></ncx>";
        String malo = "<html><head><title>x</title><style>p{}</style></head><body onload=\"P.borrar('1')\"><!-- c --><h1 class='a' style='color:\"red'>Uno</h1><p onclick='P.x()'>Hola <i>t&uacute;</i> 3 < 4</p><script>P.borrar('1')</script><script src='a'/><a href='javascript:P.x()'>enlace</a><img src='../img/cubierta%201.jpg' onerror='P.x()'/><img src='https://mal.com/a.png'/><img src='data:x'/><svg><image xlink:href=\"../img/cubierta 1.jpg\"/></svg><p/><iframe src='x'>f</iframe></body></html>";
        String[] libro = { "mimetype", "application/epub+zip", "META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"OPS/c.opf\"/></rootfiles></container>", "OPS/c.opf", opf, "OPS/toc.ncx", ncx, "OPS/img/cubierta 1.jpg", "JPG", "OPS/t/cub.xhtml", "<html><body><img src='../img/cubierta 1.jpg'/></body></html>", "OPS/t/1.xhtml", malo, "OPS/t/1b.xhtml", "<html><body><p>Sigue el uno.</p></body></html>", "OPS/t/2.xhtml", "<html><body><p>Segundo.</p></body></html>" };
        Epub b = new Epub(abrir(zip(libro)));
        igual("Ana Ruiz | OPS/img/cubierta 1.jpg | Uno & medio 2, Dos 1", b.autor + " | " + b.portada + " | " + b.caps.get(0).titulo + " " + b.caps.get(0).archivos.size() + ", " + b.caps.get(1).titulo + " " + b.caps.get(1).archivos.size(), "libro: portada, capítulos y los partidos en dos archivos");
        String im = "<img src=\"@/OPS/img/cubierta%201.jpg\" alt=\"\">";
        igual("<h1 class=\"a\" style=\"color:&quot;red\">Uno</h1><p>Hola <i>t&uacute;</i> 3 &lt; 4</p><span>enlace</span>" + im + im + "<p></p><p>Sigue el uno.</p>", b.partes(0).get(0)[3] + b.partes(0).get(1)[3], "libro: solo pasa texto e imágenes suyas");
        String[] con = { "OPS/c.css", "@import 'd.css'; /* x */ @font-face{src:url(f/a%20b.ttf)} p{background:url(https://mal.com/x)}", "OPS/d.css", "i{color:red}", "OPS/f/a b.ttf", "x", "OPS/t/2.xhtml", "<html><head><link rel='stylesheet' href='../c.css'/><style>b{margin:0}</style></head><body class='k'><p class='z'>Segundo.</p></body></html>" };
        String[] est = new String[libro.length - 2 + con.length]; System.arraycopy(libro, 0, est, 0, libro.length - 2); System.arraycopy(con, 0, est, libro.length - 2, con.length);
        Epub rap = new Epub(abrir(zip(libro)), b.caps); igual(b.partes(0).get(1)[3] + b.titulo, rap.partes(0).get(1)[3] + rap.titulo, "libro: abrirlo con los capítulos ya sabidos");
        String[] pa = new Epub(abrir(zip(est))).partes(1).get(0); igual("i{color:red} @font-face{src:url(\"@/OPS/f/a%20b.ttf\")} p{background:url(\"\")} b{margin:0} | k | <p class=\"z\">Segundo.</p>", pa[0].replaceAll("\\s+", " ").trim() + " | " + pa[1] + " | " + pa[3], "libro: sus estilos y sus letras");
        String[] drm = Arrays.copyOf(libro, libro.length + 2); drm[drm.length - 2] = "META-INF/encryption.xml"; drm[drm.length - 1] = "<e><CipherReference URI=\"OPS/t/1.xhtml\"/></e>"; e = "";
        try { new Epub(abrir(zip(drm))); } catch (java.io.IOException x) { e = x.getMessage(); } igual("lleva protección anticopia", e, "libro protegido");
        drm[drm.length - 1] = "<e><CipherReference URI=\"OPS/f/letra.otf\"/></e>"; igual("2", new Epub(abrir(zip(drm))).caps.size(), "letras incrustadas no es protección");
        String[] rev = Arrays.copyOf(libro, libro.length + 4); rev[5] = opf.replace("<package ", "<package unique-identifier='bid' ").replace("<dc:title>", "<dc:identifier id='bid'>urn:uuid:00000000-0000-0000-0000-000000000000</dc:identifier><dc:title>");
        rev[libro.length] = "META-INF/encryption.xml"; rev[libro.length + 1] = "<e><EncryptionMethod Algorithm=\"http://ns.adobe.com/pdf/enc#RC\"/><CipherReference URI=\"OPS/f/a.ttf\"/><EncryptionMethod Algorithm=\"http://www.idpf.org/2008/embedding\"/><CipherReference URI=\"OPS/f/b.ttf\"/></e>";
        rev[libro.length + 2] = "OPS/f/a.ttf"; rev[libro.length + 3] = "hola"; rev = Arrays.copyOf(rev, rev.length + 2); rev[rev.length - 2] = "OPS/f/b.ttf"; rev[rev.length - 1] = "hola";
        Epub er = new Epub(abrir(zip(rev))); byte[] sh = java.security.MessageDigest.getInstance("SHA-1").digest("urn:uuid:00000000-0000-0000-0000-000000000000".getBytes("UTF-8")), br = er.recurso("OPS/f/b.ttf");
        igual("hola true", new String(er.recurso("OPS/f/a.ttf")) + " " + ((byte) (br[0] ^ sh[0]) == 'h' && (byte) (br[3] ^ sh[3]) == 'a'), "libro: letras cifradas por la editorial");
        // Reparto
        igual("serie | Dark | T1 E6 | Dark", orden("Dark.S01E06.1080p.mkv", null), "serie"); igual("anime | Dr. Stone | T1 E6 | Dr. Stone", orden("Dr. Stone S01E06.mkv", null), "si ya la tienes en anime, va a anime");
        igual("anime | Frieren | T1 E5 | Frieren", orden("[Grupo] Frieren - 05 [1080p].mkv", null), "anime por el nombre"); igual("peli | Dune | 2021 | Dune (2021)", orden("Dune.2021.1080p.BluRay.x264.mkv", null), "peli");
        igual("serie | Dark | T2 E3 | Dark/Temporada 2", orden("Dark/Temporada 2/03.mkv", null), "si el nombre no basta, conserva la temporada"); igual("manga | Vagabond | Tomo 5 | Vagabond", orden("Vagabond/Tomo 05.cbz", null), "manga en su carpeta");
        igual("libro | Libro | ", orden("Mi libro.epub", null).replace("Mi libro | ", ""), "libro"); igual("nada", orden("leeme.txt", null), "lo que no conoce no se toca"); igual("anime | Dark | T1 E6 | Dark", orden("Dark.S01E06.mkv", "anime"), "manda lo que elijas"); igual("a b c", Orden.limpia("a/b:c. "), "nombre de carpeta válido");
        // Subtítulos de SubDL
        Ficha f = Nombres.leer("/m/Dark.S01E06.1080p.WEB.mkv"); igual(true, Subtitulos.consultas(f, null, "k", "", "", Arrays.asList("Dark")).get(0)[0].endsWith("api_key=k&film_name=Dark&type=tv&season_number=1&episode_number=6&languages=ES&subs_per_page=30&unpack=1&client=custom_integration"), "búsqueda de un capítulo");
        String pre = "{\"status\":true,\"results\":[{\"name\":\"%s\"}],\"subtitles\":[", s1 = "{\"release_name\":\"%s\",\"url\":\"%s\",\"episode\":%d,\"hi\":%b}";
        String todos = String.format(s1, "Dark.S01E06.HDTV", "/subtitle/1-1.zip", 6, false) + "," + String.format(s1, "Dark.S01E06.1080p.WEB", "/subtitle/2-2.zip", 6, false) + "," + String.format(s1, "Dark.S01E07.1080p.WEB", "/subtitle/3-3.zip", 7, false) + "," + String.format(s1, "x", "https://mal.com/a.zip", 6, false) + "," + String.format(s1, "x", "/subtitle/../../a", 6, false)
                + ",{\"release_name\":\"Dark S01\",\"url\":\"/subtitle/9.zip\",\"unpack_files\":[{\"name\":\"Dark.S01E05.srt\",\"episode\":5,\"url\":\"/subtitle/9/5\"},{\"name\":\"Dark.S01E06.srt\",\"episode\":6,\"language\":\"ES\",\"url\":\"/subtitle/9/6\"}]}]}";
        org.json.JSONArray l = Subtitulos.ordenar(new org.json.JSONObject(String.format(pre, "Dark") + todos), f, Arrays.asList("Oscuro", "Dark")); StringBuilder us = new StringBuilder(); for (int i = 0; i < l.length(); i++) us.append(l.getJSONObject(i).getString("u")).append(' ');
        igual("/subtitle/2-2.zip /subtitle/1-1.zip /subtitle/9/6 ", us.toString(), "misma versión primero, solo ese capítulo y solo de SubDL"); igual(0, Subtitulos.ordenar(new org.json.JSONObject(String.format(pre, "Otra Cosa") + todos), f, Arrays.asList("Dark")).length(), "si es otro título, nada");
        igual("seis", new String(Subtitulos.delZip(java.nio.file.Files.readAllBytes(zip("Dark.S01E05.srt", "cinco", "Dark.S01E06.srt", "seis", "leeme.txt", "publicidad").toPath()), f)), "del .zip de la temporada, su capítulo");
        // Anime
        Ficha an = Nombres.leer("/m/[Erai-raws] Dr. Stone - 30 [1080p][Multiple Subtitle].mkv"); an.tipo = "anime"; Ficha ot = Anime.otra(an, new int[] { 24, 11, 22 });
        igual("2 6", ot.temporada + " " + ot.capitulo, "de corrido a temporada"); igual("1 30", Anime.otra(ot, new int[] { 24, 11, 22 }).temporada + " " + Anime.otra(ot, new int[] { 24, 11, 22 }).capitulo, "y al revés"); igual("null null", Anime.otra(Nombres.leer("/m/A - 05.mkv"), new int[] { 24 }) + " " + Anime.otra(Nombres.leer("/m/A - 90.mkv"), new int[] { 24, 11 }), "sin otra numeración");
        StringBuilder qs = new StringBuilder(); for (String[] zz : Subtitulos.consultas(an, ot, "k", "86031", "tt9", Arrays.asList("Dr. Stone", "B", "C", "D"))) qs.append(zz[0].replaceFirst(".*api_key=k&", "").replaceFirst("&languages.*", "").replace("type=tv&season_number=", "T").replace("episode_number=", "E")).append(zz[2]).append(' ');
        igual("tmdb_id=86031&T1&E30 imdb_id=tt9&T1&E30 tmdb_id=86031&T2&E6otra imdb_id=tt9&T2&E6otra tmdb_id=86031&T1&full_season=1 film_name=Dr.+Stone&T1&E30 film_name=B&T1&E30 film_name=C&T1&E30", qs.toString().trim(), "de cuántas formas se busca un subtítulo");
        String[] nn = Catalogo.nombres(new org.json.JSONObject("{\"name\":\"Frieren: Beyond\",\"original_name\":\"\u846c\u9001\",\"original_language\":\"ja\",\"external_ids\":{\"imdb_id\":\"tt22\"},\"translations\":{\"translations\":[{\"iso_639_1\":\"es\",\"data\":{\"name\":\"Tras finalizar\"}},{\"iso_639_1\":\"en\",\"data\":{\"name\":\"Frieren: Beyond\"}}]},\"alternative_titles\":{\"results\":[{\"iso_3166_1\":\"JP\",\"type\":\"Romaji\",\"title\":\"Sousou no Frieren\"}]}}"));
        igual("tt22 Frieren: Beyond|Sousou no Frieren", nn[0] + " " + nn[1].replace('\n', '|'), "los otros nombres de un título");
        String ja = "{\"id\":%d,\"status\":\"%s\",\"episodes\":%s,\"nextAiringEpisode\":%s,\"title\":{\"romaji\":\"%s\"},\"relations\":{\"edges\":[{\"relationType\":\"SEQUEL\",\"node\":{\"id\":7,\"type\":\"ANIME\",\"format\":\"MOVIE\"}},{\"relationType\":\"SEQUEL\",\"node\":{\"id\":9,\"type\":\"ANIME\",\"format\":\"TV\"}}]}}";
        List<org.json.JSONObject> jl = new ArrayList<org.json.JSONObject>(); jl.add(new org.json.JSONObject(String.format(ja, 1, "FINISHED", "24", "null", "Kusuriya"))); jl.add(new org.json.JSONObject(String.format(ja, 2, "FINISHED", "12", "null", "Kusuriya 2nd Season"))); jl.add(new org.json.JSONObject(String.format(ja, 3, "FINISHED", "12", "null", "Kusuriya 2nd Season Part 2"))); jl.add(new org.json.JSONObject(String.format(ja, 4, "RELEASING", "24", "{\"episode\":13}", "Kusuriya 3rd Season"))); jl.add(new org.json.JSONObject(String.format(ja, 5, "NOT_YET_RELEASED", "12", "null", "Kusuriya 4")));
        igual("24,24,12 9 -1", Catalogo.juntar(jl) + " " + Catalogo.vecina(jl.get(0), "SEQUEL") + " " + Catalogo.vecina(jl.get(0), "PREQUEL"), "las temporadas del anime"); igual("24,24,12 48,20 48", Catalogo.mejores("48", "24,24,12") + " " + Catalogo.mejores("48,20", "68") + " " + Catalogo.mejores("48", "12,12"), "cuándo vale AniList");
        // OpenSubtitles
        Ficha fj = Nombres.leer("/m/Fjord.2026.1080p.WEBRip.x264.mkv"); StringBuilder oc1 = new StringBuilder(); for (String u1 : Opensubs.consultas(fj, "1401459", "tt035", Arrays.asList("Fjord"))) oc1.append(u1.replaceFirst(".*subtitles\\?", "")).append(' '); oc1.append(Opensubs.consultas(f, "7", "", Arrays.asList("Dark")).get(0).replaceFirst(".*subtitles\\?", ""));
        igual("languages=ea,es,sp&tmdb_id=1401459 imdb_id=35&languages=ea,es,sp languages=ea,es,sp&query=fjord&year=2026 episode_number=6&languages=ea,es,sp&parent_tmdb_id=7&season_number=1", oc1.toString(), "preguntar a OpenSubtitles");
        String oa = "{\"attributes\":{\"language\":\"%s\",\"release\":\"%s\",\"ai_translated\":%s,\"download_count\":%d,\"feature_details\":{\"title\":\"%s\",\"year\":2026},\"files\":[{\"file_id\":%d}]}}";
        org.json.JSONArray or = Opensubs.ordenar(new org.json.JSONObject("{\"data\":[" + String.format(oa, "es", "fjord.es", "true", 711, "Fjord", 1) + "," + String.format(oa, "ea", "Fjord.BluRay", "false", 5, "Fjord", 2) + "," + String.format(oa, "es", "Fjord.2026.1080p.WEBRip.x264", "false", 9, "Fjord", 3) + "," + String.format(oa, "es", "Otra", "false", 9, "Otra cosa", 4) + "]}"), fj, Arrays.asList("Fjord"));
        igual("3 os:3 os:2 os:1", or.length() + " " + or.getJSONObject(0).getString("u") + " " + or.getJSONObject(1).getString("u") + " " + or.getJSONObject(2).getString("u"), "OpenSubtitles: tu versión primero y los de máquina al final");
        igual("/subtitle/1-1.zip | /subtitle/a%20b%5B1%5D.zip | /subtitle/x/y?k=1&z=~ | https://api.subdl.com/a/b | null null null null", Subtitulos.direccion("/subtitle/1-1.zip") + " | " + Subtitulos.direccion("subtitle/a b[1].zip") + " | " + Subtitulos.direccion("https://dl.subdl.com/subtitle/x/y?k=1&z=~") + " | " + Subtitulos.direccion("//api.subdl.com/a/b") + " | " + Subtitulos.direccion("https://mal.com/subdl.com/x") + " " + Subtitulos.direccion("https://subdl.com@mal.com/x") + " " + Subtitulos.direccion("/a/../b") + " " + Subtitulos.direccion(null), "direcciones de SubDL, vengan como vengan");
        org.json.JSONArray sn = Subtitulos.ordenar(new org.json.JSONObject("{\"results\":[{\"name\":\"Fjord\"}],\"subtitles\":[{\"release_name\":\"Fjord.2026.spa\",\"n_id\":\"zPQv16IJTL\",\"unpack_files\":[{\"language\":\"english\",\"url\":\"/x\"}]},{\"name\":\"b\",\"url\":\"/subtitle/Fjord (2026) [x].zip\"}]}"), fj, null);
        igual("https://api.subdl.com/api/v2/subtitles/zPQv16IJTL/download /subtitle/Fjord%20(2026)%20%5Bx%5D.zip", sn.getJSONObject(0).getString("u") + " " + sn.getJSONObject(1).getString("u"), "sin dirección, por su número");
        // Temporadas dentro del título y anime numerado de corrido
        Ficha s2 = Nombres.leer("/m/[Judas] Dr. Stone 2nd Season - 05 [1080p].mkv"), s3 = Nombres.leer("/m/[X] Mob Psycho 100 II - 03.mkv"), s4 = Nombres.leer("/m/Anime/Boku no Hero S3 - 07.mkv"), s5 = Nombres.leer("/m/Rocky II S01E02.mkv"), s6 = Nombres.leer("/m/[X] Mob Psycho 100 - 03.mkv");
        igual("dr stone 2 5, mob psycho 100 2 3, boku no hero 3 7, rocky ii 1 2, mob psycho 100 1 3", Nombres.normal(s2.titulo) + " " + s2.temporada + " " + s2.capitulo + ", " + Nombres.normal(s3.titulo) + " " + s3.temporada + " " + s3.capitulo + ", " + Nombres.normal(s4.titulo) + " " + s4.temporada + " " + s4.capitulo + ", " + Nombres.normal(s5.titulo) + " " + s5.temporada + " " + s5.capitulo + ", " + Nombres.normal(s6.titulo) + " " + s6.temporada + " " + s6.capitulo, "la temporada en el título");
        Obra oc = new Obra(); oc.tipo = "anime"; oc.titulo = "Dr. Stone"; oc.info = new Obra.Info(); oc.info.temporadas = new int[] { 24, 11 }; oc.caps.add(an); Calculo.completar(oc, 1);
        igual("true T2 E30 [1, 24] [2, 38]", oc.corrido + " " + oc.etiqueta(an) + " " + Arrays.toString(oc.vista(1, 24)) + " " + Arrays.toString(oc.vista(1, 38)), "de corrido, por temporadas");
        Obra ob = new Obra(); ob.tipo = "anime"; ob.titulo = "Boticaria"; ob.info = new Obra.Info(); ob.info.temporadas = new int[] { 24, 24, 12 }; ob.info.sigue = true;
        for (int nb = 1; nb <= 24; nb++) { Ficha w = Nombres.leer("/m/Boticaria S01E" + (nb < 10 ? "0" : "") + nb + ".mkv"); w.visto = nb <= 1; w.ultima = nb; w.archivo = nb < 3 ? nb : -1; if (nb < 3) ob.caps.add(w); } Calculo.completar(ob, 1);
        Obra od = new Obra(); od.tipo = "anime"; od.info = ob.info; for (int nb = 1; nb <= 24; nb++) { Ficha w = Nombres.leer("/m/B - " + nb + ".mkv"); w.visto = true; w.ultima = nb; od.caps.add(w); } Calculo.completar(od, 1);
        igual("true 23 22 [2, 25] | 1 24 [1, 25]", ob.corrido + " " + ob.quedan + " " + ob.faltan.size() + " " + Arrays.toString(ob.vista(1, 25)) + " | " + od.temporadasHechas.size() + " " + od.quedan + " " + Arrays.toString(od.faltan.get(0)), "falta lo de su temporada y no la serie entera");
        // Repetidas
        List<Ficha> rp = new ArrayList<Ficha>(); long nq = 0; for (String zz : "Heat (1995).mkv Heat.1080p.mkv Dune.1984.720p.mkv Dune.2021.720p.mkv Dark.S01E01.mkv Dark.1x01.mkv Dark.S01E02.mkv".split(" (?=[A-Z])")) { Ficha w = Nombres.leer("/m/" + zz); w.archivo = ++nq; w.anadido = nq; rp.add(w); }
        StringBuilder rs = new StringBuilder(); for (List<Ficha> zz : Calculo.dobles(rp)) { for (Ficha w : zz) rs.append(w.archivo); rs.append(' '); } igual("21 65 ", rs.toString(), "lo que tienes dos veces, lo nuevo delante");
        igual("1080 1080 2160 720 480", Calculo.calidad(1920, 800) + " " + Calculo.calidad(1080, 1920) + " " + Calculo.calidad(3840, 1600) + " " + Calculo.calidad(1280, 544) + " " + Calculo.calidad(720, 480), "calidad de imagen");
        // Leer y mover
        List<Srt.Frase> q = Srt.leer("\ufeff1\r\n00:00:01,500 --> 00:00:03,000\r\n<font color=\"red\">Hola</font> <i>tú</i>\r\n¿qué tal?\r\n\r\n2\r\n01:00:00,000 --> 01:00:01,000\r\n{\\an8}Fin\r\n");
        igual("2 1500 3000 Hola <i>tú</i>\n¿qué tal? Fin", q.size() + " " + q.get(0).de + " " + q.get(0).a + " " + q.get(0).texto + " " + q.get(1).texto, ".srt"); igual("1\n00:00:00,500 --> 00:00:02,000\nHola <i>tú</i>\n¿qué tal?\n\n2\n00:59:59,000 --> 01:00:00,000\nFin\n\n", Srt.escribir(Srt.mover(q, 1, -1000)), "mover y guardar");
        igual("1 12340 Hola, <i>tú</i>\nadiós", Srt.leer("[Script Info]\n[V4+ Styles]\nFormat: Name\n[Events]\nFormat: Layer, Start, End, Style, Text\nDialogue: 0,0:00:12.34,0:00:14.00,X,{\\b1}Hola, {\\i1}tú{\\i0}\\Nadiós\nDialogue: 0,0:00:20.00,0:00:21.00,X,{\\p1}m 0 0{\\p0}").size() + " " + Srt.leer("[Events]\nFormat: Start, End, Text\nDialogue: 0:00:12.34,0:00:14.00,Hola, {\\i1}tú{\\i0}\\Nadiós").get(0).de + " " + Srt.leer("[Events]\nFormat: Start, End, Text\nDialogue: 0:00:12.34,0:00:14.00,Hola, {\\i1}tú{\\i0}\\Nadiós").get(0).texto, ".ass sin dibujos");
        igual("1 0-900", Srt.leer("[Events]\nFormat: Start, End, Text\nDialogue: 0:00:00.00,0:00:00.30,La\nDialogue: 0:00:00.30,0:00:00.60,La\nDialogue: 0:00:00.60,0:00:00.90,La").size() + " " + Srt.leer("[Events]\nFormat: Start, End, Text\nDialogue: 0:00:00.00,0:00:00.30,La\nDialogue: 0:00:00.30,0:00:00.90,La").get(0).de + "-" + Srt.leer("[Events]\nFormat: Start, End, Text\nDialogue: 0:00:00.00,0:00:00.30,La\nDialogue: 0:00:00.30,0:00:00.90,La").get(0).a, "frases a trozos");
        igual("año", Srt.texto("año".getBytes("windows-1252")), "letras de los subtítulos antiguos");
        // Recolocar: 4,2 s tarde y a 25 imágenes en vez de 23,976
        java.util.Random z9 = new java.util.Random(7); List<Srt.Frase> bien = new ArrayList<Srt.Frase>(), tarde = new ArrayList<Srt.Frase>(), ajena = new ArrayList<Srt.Frase>(); long t0 = 3000, t1 = 1000; double k = 24000 / 1001.0 / 25;
        for (int i = 0; i < 300; i++) { long d = 700 + z9.nextInt(3000); bien.add(new Srt.Frase(t0, t0 + d, "a")); if (i % 9 > 0) tarde.add(new Srt.Frase((long) ((t0 + 4200 + z9.nextInt(200)) * k), (long) ((t0 + d + 4300) * k), "b")); t0 += d + 100 + z9.nextInt(6000); long d2 = 700 + z9.nextInt(3000); ajena.add(new Srt.Frase(t1, t1 + d2, "c")); t1 += d2 + 100 + z9.nextInt(6000); }
        Sincro.Ajuste aj = Sincro.buscar(Sincro.habla(bien), tarde); igual(true, aj != null && Math.abs(aj.escala - 1 / k) < 1e-6 && Math.abs(aj.ms + 4250) < 200, "recoloca desfase y velocidad: " + (aj == null ? "nada" : aj.escala + " " + aj.ms)); igual(null, Sincro.buscar(Sincro.habla(bien), ajena), "un subtítulo de otra cosa no se fuerza");
        aj = Sincro.buscar(Sincro.habla(bien), bien); igual("1.0 0", aj.escala + " " + aj.ms, "si ya está bien, no lo mueve");
        Sincro.Muestra mu = new Sincro.Muestra(); boolean[] hb = Sincro.habla(bien); for (int i = 0; i < 4; i++) { int d = hb.length / 4 * i + 3000; mu.meter(d * 10L, java.util.Arrays.copyOfRange(hb, d, d + 9000)); }
        aj = Sincro.buscar(mu, tarde); igual(true, mu.mirado() == 360000 && aj != null && Math.abs(aj.escala - 1 / k) < 1e-6 && Math.abs(aj.ms + 4250) < 250, "con seis minutos sueltos también recoloca: " + (aj == null ? "nada" : aj.escala + " " + aj.ms)); igual(null, Sincro.buscar(mu, ajena), "ni con trozos se fuerza uno de otra cosa");
        Sincro.Ajuste paj = new Sincro.Ajuste(); paj.escala = 1; String poj = ""; for (long ms : new long[] { 0, 4900, -4900, 5100, -15000 }) { paj.ms = ms; poj += Sincro.poco(paj, bien) + " "; } paj.escala = 25 / 24.0; paj.ms = 0; igual("true true true false false false", poj + Sincro.poco(paj, bien), "solo se mueven unos pocos segundos");
        igual("0 15000 -1", Sincro.movido(bien, bien) + " " + Sincro.movido(bien, Srt.mover(bien, 1, -15000)) + " " + Sincro.movido(bien, tarde), "cuánto se había movido");
        Ficha n1 = Nombres.leer("/x/Anime/Frieren S01E05.mkv"); n1.titulo = "otro"; n1.capitulo = 99; n1.visto = true; Ficha n2 = Nombres.leer("/x/Anime/Frieren S01E05.mkv"); igual("Frieren 5 false anime", n2.titulo + " " + n2.capitulo + " " + n2.visto + " " + n2.tipo, "lo recordado no se mezcla");
        igual("1", Nombres.leer("/x/1917 S01E01.mkv").capitulo + "", "como serie"); igual("-1", Nombres.leer("/x/1917 S01E01.mkv", true).capitulo + "", "y como peli, aparte");
        Obra on = new Obra(); Ficha fn = Nombres.leer("/x/Dark S01E05.mkv"); fn.archivo = 3; fn.anadido = 500; on.caps.add(fn); igual("true false", Catalogo.conNuevos(on, 400) + " " + Catalogo.conNuevos(on, 600), "solo se pregunta otra vez si hay capítulos nuevos");
        java.util.Map<String, String> sbu = new java.util.HashMap<String, String>(); List<Ficha> ln = new ArrayList<Ficha>(); ln.add(fn); String hn = ""; for (String v : new String[] { null, "no|900", "no|100", "encaja", "revisar", "no hace falta" }) { if (v != null) sbu.put("sub|" + fn.clave(), v); hn += Subtitulos.hayNuevos(ln, sbu, 500) + " "; } igual("true false true false true false ", hn, "cada subtítulo se busca una vez");
        Ficha yt = Nombres.youtube("/storage/emulated/0/Hop/YouTube/Mi_viaje S01E02 (2021)  HD.mp4"); igual("Mi viaje S01E02 (2021) HD|youtube|false|YouTube", yt.titulo + "|" + yt.tipo + "|" + yt.episodio() + "|" + yt.etiqueta(), "YouTube: el título tal cual"); igual(true, yt.grupo().startsWith("y|"), "YouTube no se mezcla con pelis");
        igual("true true true false false", Nombres.deYoutube("/s/DCIM/YouTube/a.mp4") + " " + Nombres.deYoutube("/s/Hop/youtube/a.webm") + " " + Nombres.deYoutube("/s/Movies/NewPipe/a.mp4") + " " + Nombres.deYoutube("/s/Hop/Pelis/YouTube.mp4") + " " + Nombres.deYoutube("/s/Hop/Mi YouTube/a.mp4"), "qué carpetas son de YouTube"); igual("youtube", Nombres.dentro("YouTube/a.mp4"), "no hay que ordenarlo");
        Ficha y2 = Nombres.youtube("/x/YouTube/a.mp4"), y3 = Nombres.youtube("/x/YouTube/b.mp4"); y2.archivo = 1; y3.archivo = 2; y2.duracion = y3.duracion = 600000; y3.posicion = 200000; y3.ultima = 5; List<Ficha> ly = new ArrayList<Ficha>(); ly.add(y2); ly.add(y3);
        List<Huecos.Hueco> hy = Huecos.elegir(Calculo.obras(ly, new java.util.HashMap<String, Obra.Info>(), new java.util.HashMap<String, Long>(), Motor.proponer(ly, 10, new double[3])), new ArrayList<Datos.Leyendo>(), new java.util.HashMap<String, Integer>(), new ArrayList<String[]>()); igual("1 4 b", hy.size() + " " + hy.get(0).cual + " " + hy.get(0).obra.titulo, "en el widget, solo el que está a medias"); igual(0, Subtitulos.pendientes(ly).size(), "no se buscan sus subtítulos"); igual(0, Calculo.dobles(ly).size(), "ni son repetidos");
        org.json.JSONObject yb = new org.json.JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("pruebas/youtube.json")), "UTF-8")); String yn = "Leapmotor B05 Tested_ Surprise or Disappointment_ _ auto mobil";
        igual("zLEZyt4PsAs null null", Youtube.elegir(yb, Nombres.youtube("/x/YouTube/" + yn + ".mp4").titulo, 393400) + " " + Youtube.elegir(yb, yn, 500000) + " " + Youtube.elegir(yb, "Otra cosa que dura igual", 393400), "miniatura: por título y duración");
        for (String[] q8 : new String[][] { { "Frieren_ Beyond Journey_s End - Episode 5 [English Sub]", "Frieren Beyond Journey's End 1 5" }, { "《Re_ZERO》#12 (Multi-subs)｜Ani-One", "Re ZERO 1 12" }, { "Dr. STONE Season 2 Episode 3 _ English Sub", "Dr. STONE 2 3" }, { "Capítulo 7 _ Los hombres de Paco _ Temporada 2", "Los hombres de Paco 2 7" }, { "Verano azul 1x05 - La navaja (Completo HD)", "Verano azul 1 5" }, { "El Ministerio T2 E5 en español", "El Ministerio 2 5" }, { "Heidi - Temporada 1 Capítulo 4 - Audio español", "Heidi 1 4" }, { "[Canal] Monster - 05", "Monster 1 5" }, { "【Muse】SPY x FAMILY S01E09 【Eng Sub】", "SPY x FAMILY 1 9" }, { "Cómo se hace un cuadro de bici", "null" }, { "Top 10 coches de 2024", "null" }, { "Verano azul Cap. 12 completo HD", "Verano azul 1 12" }, { "Mi canal _ Marco Ep. 3 _ El viaje", "Marco 1 3" }, { "Mazda MX-5 2024 review", "null" } }) { Ficha f8 = Nombres.capituloYoutube("/x/YouTube/" + q8[0] + ".mp4"); igual(q8[1], f8 == null ? "null" : f8.titulo + " " + f8.temporada + " " + f8.capitulo, "YouTube, qué capítulo es"); }
        String s9 = ""; for (String q9 : new String[] { "Frieren - Episode 5 [English Sub]|24", "Frieren - Episode 6|48", "Frieren Episode 5 REACTION|24", "Frieren Episode 5 _ Reacción en español|24", "Frieren Cap. 5 resumen|24", "Frieren Episode 5 Preview|1", "Frieren - Episode 7|9", "Frieren - Episode 8|75", "Frieren Fans - Episode 5|24", "Frieren OST completa|24", "Frieren - Episode 9|0" }) s9 += Nombres.seguroDe(Nombres.capituloYoutube("/x/YouTube/" + q9.split("\\|")[0] + ".mp4"), "Frieren", Long.parseLong(q9.split("\\|")[1]) * 60000, 24 * 60000) ? "s" : "n";
        igual("ssnnnnnnnnn", s9, "YouTube: solo se lleva los que no dejan dudas"); igual(true, Nombres.seguroDe(Nombres.capituloYoutube("/x/YouTube/Short Circuit - Episode 2.mp4"), "Short Circuit", 600000, 600000), "una palabra dudosa en el nombre de la serie no molesta");
        Ficha ce = Nombres.capituloEscrito("Los años (1925) S01E07"); igual("Los años (1925) 1 7", ce.titulo + " " + ce.temporada + " " + ce.capitulo, "capítulo escrito a mano");
        List<String> vb = java.util.Arrays.asList("Heat.mkv", "Heat 2.mkv"); String sb1 = ""; for (String qb : new String[] { "Heat.hop.srt", "Heat.es.srt", "heat-es.srt", "Heat 2.es.srt", "Heat 3.srt", "Heathers.srt", "Heat 2.mkv", "Dune.srt" }) sb1 += Nombres.sobraCon("Heat.mkv", qb, vb, true) ? "s" : "n"; igual("sssnnnnn", sb1, "qué subtítulos se borran con el vídeo");
        igual("true false false", Nombres.sobraCon("Heat.mkv", "2_Spanish.srt", java.util.Arrays.asList("Heat.mkv"), true) + " " + Nombres.sobraCon("Heat.mkv", "2_Spanish.srt", java.util.Arrays.asList("Heat.mkv"), false) + " " + Nombres.sobraCon("Heat.mkv", "Heat.srt", java.util.Arrays.asList("Heat.mkv", "Heat.mp4"), true), "los de su carpeta solo si es suya, y nunca los de dos");
        if (GRANDE != null) { // un .mkv grande hecho en el momento: a saltos ve lo mismo que entero
            Mkv g = new Mkv(new java.io.FileInputStream(GRANDE).getChannel()); Sincro.Muestra mq = new Sincro.Muestra(); long ya = System.currentTimeMillis(); g.trozos(mq, 8, ya + 60000); long tardo = System.currentTimeMillis() - ya; int trozo = 0; java.util.Set<String> son = new java.util.HashSet<String>();
            for (Mkv.Pista x : g.pistas) if (x.deTexto()) { trozo += x.frases.size(); for (Srt.Frase y : x.frases) son.add(y.de + y.texto); } g.frases(); int entero = 0; for (Mkv.Pista x : g.pistas) for (Srt.Frase y : x.frases) { entero++; son.remove(y.de + y.texto); }
            System.out.println("a saltos: " + trozo + " frases de " + entero + ", " + mq.mirado() / 1000 + " s mirados en " + tardo + " ms"); igual(true, trozo > 50 && son.isEmpty(), "a saltos lee las mismas frases");
        }
        java.io.File mk = new java.io.File("pruebas/muestra.mkv"); Mkv m = new Mkv(new java.io.FileInputStream(mk).getChannel()); m.frases(); StringBuilder ps = new StringBuilder(); for (Mkv.Pista x : m.pistas) ps.append(x.tipo).append(' ').append(x.idioma).append(' ').append(x.deTexto() ? x.frases.size() + " " + x.frases.get(1).de + "-" + x.frases.get(1).a + " " + x.frases.get(1).texto : x.formato).append("; ");
        igual("1 und V_MPEG4/ISO/AVC; 2 eng A_AC3; 17 eng 2 2000-3500 Two; 17 spa 2 2000-3500 <i>Dos</i>; ", ps.toString(), "pistas y subtítulos de un .mkv");
        igual("true false false", Subtitulos.vale("/a/Dark.hop.srt", null) + " " + Subtitulos.vale("/a/Dark.es.forced.srt", null) + " " + Subtitulos.vale(null, null), "qué subtítulos ya valen");
        String[] ids = { "¿Dónde está la llave?|No lo sé, creo que se la di a tu hermano|Tenemos que irnos ahora|Eso es todo lo que hay", "no es para mi|lo que quiero es que te vayas de aqui|tengo que hablar con el|esta es la casa de mi padre", "Where is the key?|I don't know, I think I gave it to your brother|We have to go now|That is all there is", "Onde está a chave?|Não sei, acho que a dei ao teu irmão|Temos de ir agora, você não vem com a gente?|Isso é tudo o que há para se ver", "Dov'è la chiave?|Non lo so, credo di averla data a tuo fratello|Dobbiamo andare adesso, non è un gioco|È tutto quello che c'è", "Où est la clé?|Je ne sais pas, je crois que je l'ai donnée à ton frère|Il faut partir, c'est tout ce qu'il y a|Je suis là pour toi", "Wo ist der Schlüssel?|Ich weiß es nicht, ich glaube, ich habe ihn dir gegeben|Wir müssen jetzt gehen|Das ist alles", "鍵はどこ|知らない|行こう|それだけ" };
        String idi = ""; for (String t : ids) { List<Srt.Frase> li = new ArrayList<Srt.Frase>(); for (int r = 0; r < 5; r++) for (String u : t.split("\\|")) li.add(new Srt.Frase(li.size() * 3000L, li.size() * 3000L + 2000, u)); idi += Srt.espanol(li) + " "; }
        igual("true true false false false false false false ", idi, "reconoce el español por lo que dice"); igual("false", Srt.espanol(new ArrayList<Srt.Frase>()) + "", "vacío no");
        String[] regs = { "¿Os venís o qué?|Coge el coche, tío|Habéis llegado tarde|No tenéis ni idea", "Suban al carro, apúrense|¿Ustedes lo vieron?|Está enojado conmigo|Dame el celular ahorita", "No lo sé|Creo que se ha ido|¿Dónde está la llave?|Vámonos de aquí", "Ustedes dirán, señores jueces|¿Me habéis oído?|Ustedes no estaban|Os lo ruego, decidme la verdad" };
        String reg = ""; for (String t : regs) { List<Srt.Frase> li = new ArrayList<Srt.Frase>(); for (int r = 0; r < 5; r++) for (String u : t.split("\\|")) li.add(new Srt.Frase(li.size() * 3000L, li.size() * 3000L + 2000, u)); reg += Srt.region(li) + " "; }
        igual("1 -1 0 1 ", reg, "español de España o latino por lo que dice"); igual("-1 -1 1 1 0 -1", Nombres.region("Spanish (Latin America)") + " " + Nombres.region("Dune.2021.LATINO.srt") + " " + Nombres.region("Castellano") + " " + Nombres.region("Spanish (Spain)") + " " + Nombres.region("Español") + " " + Nombres.region("es-419"), "y por el nombre");
        List<String> ida = Arrays.asList("eng", "spa", null); igual("1 1 0 0 2 0", Reproductor.elegida("1|spa", ida) + " " + Reproductor.elegida("0|spa", ida) + " " + Reproductor.elegida("3|jpn", ida) + " " + Reproductor.elegida("", ida) + " " + Reproductor.elegida("2|null", ida) + " " + Reproductor.elegida("4|null", ida), "recuerda el audio");
        org.json.JSONArray hs = new org.json.JSONArray("[[\"x\",\"Español\"],[\"m3\",\"Inglés\"],[\"m5\",\"Francés\"]]"); igual("0 |x|m3|m5||x", Inicio.elegido("0", hs, false) + " " + Inicio.elegido("", hs, false) + "|" + Inicio.elegido("x|Archivo", hs, false) + "|" + Inicio.elegido("m3|Inglés", hs, false) + "|" + Inicio.elegido("m3|Francés", hs, false) + "|" + Inicio.elegido("m9|Alemán", hs, false) + "|" + Inicio.elegido("m3|Inglés", hs, true), "recuerda los subtítulos");
        Mkv.Pista pc = new Mkv.Pista(); pc.idioma = "spa"; pc.nombre = "Forzados"; igual("true true", pc.espanol() + " " + pc.carteles(), "forzados por el nombre"); pc.idioma = "eng"; pc.nombre = "Castellano"; igual("true false", pc.espanol() + " " + pc.carteles(), "español por el nombre");
        Ficha d3 = cap("Dark", 1, 3, false, 0, 50), d4 = cap("Dark", 1, 4, false, 0, 0), a1 = cap("Alien", 1, 1, false, 0, 0), d2 = cap("Dark", 1, 2, true, 0, 40), f1 = cap("Fargo", 1, 1, false, 0, 90), no = cap("Fargo", 1, 2, false, 0, 0); no.archivo = -1;
        StringBuilder sb = new StringBuilder(); for (Ficha w : Subtitulos.pendientes(Arrays.asList(a1, d4, d2, d3, f1, no))) sb.append(w.titulo).append(w.capitulo).append(' ');
        igual("Fargo1 Dark3 Dark4 Alien1 ", sb.toString(), "subtítulos: primero lo que estás viendo");
        igual("true false false true", Actualizar.nueva("0.10", "0.9") + " " + Actualizar.nueva("v0.9", "0.9") + " " + Actualizar.nueva("0.8", "0.9") + " " + Actualizar.nueva("v1.0", "0.9"), "versiones");
        String[] vn = Actualizar.leer("{\"version\":\"1.13\",\"sha256\":\"" + new String(new char[64]).replace("\0", "a") + "\",\"notas\":\"Hola\"}"); igual("1.13 Hola https://raw.githubusercontent.com/igarciaoliva26/hop/descargas/Hop-1.13.apk", vn[0] + " " + vn[1] + " " + vn[2], "versión nueva");
        String mala = ""; try { Actualizar.leer("{\"version\":\"../x\",\"sha256\":\"a\"}"); } catch (org.json.JSONException mal) { mala = "no"; } igual("no", mala, "versión rara no se descarga");
    }

    private static String GRANDE; // un .mkv de verdad, si se le da
    public static void main(String[] a) throws Exception {
        if (a.length > 0) GRANDE = a[0];
nuevas();
        igual(1200000L, Motor.dedicado(1200000, 0, 1200000), "tiempo normal");
        igual(1560000L, Motor.dedicado(9000000, 0, 1200000), "las horas en pausa no cuentan");
        igual(60000L, Motor.dedicado(9000000, 600000, 300000), "rebobinar y dejarlo abierto");
        nombre("Movies/Dark/Dark S01E03.mkv", "serie | Dark | T1 E3");
        nombre("Movies/The.Office.US.S02E01.720p.WEB-DL.x264.mkv", "serie | The Office US | T2 E1");
        nombre("Movies/Anime/Dr. Stone/Dr. Stone 1x05.mkv", "anime | Dr. Stone | T1 E5");
        nombre("Movies/[SubsPlease] Frieren - 05 (1080p) [ABC123].mkv", "anime | Frieren | T1 E5");
        nombre("Movies/Anime/One Piece - 1071.mkv", "anime | One Piece | T1 E1071");
        nombre("Movies/Dark/Temporada 2/03.mkv", "serie | Dark | T2 E3");
        nombre("Movies/Dark/Temporada 2/03 - El viaje.mkv", "serie | Dark | T2 E3");
        nombre("Movies/Dark (2017)/S03E08.mkv", "serie | Dark | T3 E8");
        nombre("Movies/Lost Temporada 1 Capítulo 12.avi", "serie | Lost | T1 E12");
        nombre("Series/Arcane/Season 1/Arcane E07.mkv", "serie | Arcane | T1 E7");
        nombre("Series/Severance (2022) S01E02.mkv", "serie | Severance | T1 E2");
        nombre("Movies/Your Name (2016).mkv", "peli | Your Name | 2016");
        nombre("Movies/Blade Runner 2049 (2017) 1080p.mkv", "peli | Blade Runner 2049 | 2017");
        nombre("Movies/Blade Runner 2049.mkv", "peli | Blade Runner 2049 | Peli");
        nombre("Movies/Dune.Part.Two.2024.2160p.BluRay.x265.mkv", "peli | Dune Part Two | 2024");
        nombre("Movies/1917 (2019).mkv", "peli | 1917 | 2019");
        nombre("Movies/2012.mkv", "peli | 2012 | Peli");
        nombre("Movies/Spider-Man Brand New Day (2026).mp4", "peli | Spider-Man Brand New Day | 2026");
        igual(Nombres.leer("a/DARK s01e01.mkv").clave(), Nombres.leer("b/Dark 1x01 1080p.mkv").clave(), "mismo capítulo, otro nombre");

        long d = 45 * 60000L;
        igual(Motor.A_MEDIAS, Motor.juzgar(d / 2, d, d / 2, false, 88), "a medias");
        igual(Motor.VISTO, Motor.juzgar(d * 90 / 100, d, d * 90 / 100, false, 88), "90 %");
        igual(Motor.DUDA, Motor.juzgar(d * 95 / 100, d, 60000, false, 88), "saltado hasta el final");
        igual(Motor.VISTO, Motor.juzgar(0, d, d / 2, true, 88), "a doble velocidad");

        igual("T1 E1", toca(cap("X", 1, 2, false, 0, 0), cap("X", 1, 1, false, 0, 0)), "sin empezar");
        igual("T1 E2", toca(cap("X", 1, 1, true, 0, 5), cap("X", 1, 2, false, 0, 0)), "siguiente");
        igual("T1 E10", toca(cap("X", 1, 9, true, 0, 5), cap("X", 1, 10, false, 0, 0), cap("X", 1, 11, false, 0, 0)), "orden numérico");
        igual("T1 E3 (hueco)", toca(cap("X", 1, 1, true, 0, 5), cap("X", 1, 3, false, 0, 0)), "falta uno");
        igual("T2 E1", toca(cap("X", 1, 9, true, 0, 5), cap("X", 2, 1, false, 0, 0)), "cambio de temporada");
        igual("T1 E2", toca(cap("X", 1, 2, false, 600000, 9), cap("X", 1, 3, false, 0, 0)), "a medias primero");
        igual("nada", toca(cap("X", 1, 1, true, 0, 5)), "todo visto");
        Ficha borrado = cap("X", 1, 4, true, 0, 5); borrado.archivo = -1;
        igual("T1 E5", toca(borrado, cap("X", 1, 5, false, 0, 0)), "el anterior ya está borrado");

        long hoy = 1800000000000L, dia = 86400000L;
        Ficha peli = new Ficha(); peli.titulo = "Your Name"; peli.archivo = 9; peli.duracion = 106 * 60000L; peli.anadido = hoy - 30 * dia;
        Ficha ani = cap("Dr. Stone", 1, 1, false, 0, 0); ani.tipo = "anime"; ani.duracion = 24 * 60000L; ani.anadido = hoy - dia;
        List<Ficha> todas = new ArrayList<Ficha>(Arrays.asList(peli, ani, cap("Dark", 1, 3, false, 900000, hoy - dia), cap("Lost", 1, 2, true, 0, hoy - 60 * dia), cap("Lost", 1, 3, false, 0, 0)));
        List<Motor.Propuesta> pr = Motor.proponer(todas, hoy, new double[3]);
        igual("Dark", pr.get(0).f.titulo, "lo reciente y a medias, primero");
        List<int[]> ses = new ArrayList<int[]>();
        for (int i = 0; i < 3; i++) ses.add(new int[] {22, 0, 1});
        igual("[0.0, 0.0, 0.0]", Arrays.toString(Motor.rutina(ses, 22, false)), "rutina con pocos datos");
        ses.add(new int[] {0, 0, 1}); ses.add(new int[] {12, 0, 2});
        igual("[0.0, 1.0, 0.0]", Arrays.toString(Motor.rutina(ses, 23, false)), "rutina cruzando medianoche");
        igual("[0.0, 0.0, 0.0]", Arrays.toString(Motor.rutina(ses, 23, true)), "el finde es aparte");

        String[][] frases = {
            {"algo corto de anime", "Dr. Stone"}, {"una peli de menos de 2 horas", "Your Name"}, {"una peli de hora y media", ""},
            {"tengo 40 minutos", "Dark, Dr. Stone"}, {"seguir con Dark", "Dark"}, {"algo nuevo", "Dr. Stone, Your Name"},
            {"seguir algo a medias", "Dark, Lost"}, {"ponme dr stone", "Dr. Stone"}, {"una serie", "Dark, Lost"} };
        for (String[] f : frases) {
            StringBuilder s = new StringBuilder();
            for (Motor.Propuesta p : Peticion.leer(f[0], todas).filtrar(pr)) s.append(s.length() > 0 ? ", " : "").append(p.f.titulo);
            igual(f[1], s, "\"" + f[0] + "\"");
        }

        // ---- 0.4: lo que falta y el ritmo
        Obra o = obra("Dark", 10, null, 1, 2, -3, 4, 5, 7, 8, 9, 10);   // 1 y 2 vistos, 3 a medias, el 6 no está
        igual("Solo el 6", Calculo.texto(o.faltan), "falta uno en medio"); igual(8, o.quedan, "quedan 8"); igual("T1 E3", o.sig.f.etiqueta(), "sigue por el 3");
        igual(19 + 45 + 45, o.antesMs / 60000, "minutos hasta el que falta"); igual(1L << 30, o.bytesFaltan, "tamaño medio de los suyos");
        o = obra("Monster", 74, null, 1, 2); igual("Del 3 al 74", Calculo.texto(o.faltan), "faltan todos los siguientes"); igual(72, o.quedan, "quedan 72"); igual(null, o.sig, "nada que poner");
        o = obra("Lost", 0, null, 1, 2, 3, 5); igual("Solo el 4", Calculo.texto(o.faltan), "sin catálogo solo ve huecos");
        o = obra("Fin", 2, null, 1, 2); igual(0, o.quedan, "acabada"); igual(true, o.hecha > 0, "acabada con fecha"); igual(1, o.temporadasHechas.size(), "temporada hecha");
        o = obra("Fin", 2, new int[] {2, 8}, 1, 2); igual("T2: del 1 al 8", Calculo.texto(o.faltan), "acabada la T1, toca la T2"); igual(0L, o.hecha, "no está acabada");
        o = obra("Corrido", 0, new int[] {12, 13}, 1, 2, 13, 14); igual("Del 3 al 12 y del 15 al 25", Calculo.texto(o.faltan), "anime numerado de corrido");
        igual("El 3 y el 5", Calculo.texto(Arrays.asList(new int[] {1, 3}, new int[] {1, 5})), "dos sueltos");
        igual("El 3 y del 8 al 10", Calculo.texto(Arrays.asList(new int[] {1, 3}, new int[] {1, 8}, new int[] {1, 9}, new int[] {1, 10})), "suelto y rango");
        igual("Ocean 11 | peli", Nombres.leer("/x/Pelis/Ocean 11.mkv", true).titulo + " | " + Nombres.leer("/x/Pelis/Ocean 11.mkv", true).tipo, "en la carpeta de pelis");
        igual("[-1, 10]", "[" + Nombres.leer("/x/Pelis/Fargo S01E10.mkv", true).capitulo + ", " + Nombres.leer("/x/Series/Fargo S01E10.mkv").capitulo + "]", "ahí no busca capítulos");

        java.util.TimeZone z = java.util.TimeZone.getTimeZone("Europe/Madrid");
        long ahora = 1798020000000L; // miércoles 23 de diciembre de 2026
        igual(2, Ritmo.semana((ahora + 3600000) / 86400000L), "miércoles");
        List<Datos.Rato> rr = new ArrayList<Datos.Rato>();
        for (int i = 0; i < 3; i++) rr.add(rato("serie", "Dark", ahora - i * 86400000L, 45));
        igual(-1.0, new Ritmo(rr, ahora, z).estimar("serie", "Dark", 3600000)[0], "con tres días no opina");
        rr.clear(); for (int i = 0; i < 28; i++) rr.add(rato("serie", "Dark", ahora - i * 86400000L, 45));
        igual(10.0, new Ritmo(rr, ahora, z).estimar("serie", "Dark", 10 * 45 * 60000L)[0], "uno al día: diez días para diez capítulos");
        rr.clear(); for (int i = 0; i < 28; i++) if (Ritmo.semana((ahora + 3600000) / 86400000L - i) == 5) rr.add(rato("serie", "Fargo", ahora - i * 86400000L, 90));
        for (int i = 60; i < 62; i++) rr.add(rato("serie", "Otra", ahora - i * 86400000L, 5));
        double[] solo = new Ritmo(rr, ahora, z).estimar("serie", "Fargo", 180 * 60000L);
        igual(true, solo[0] >= 10 && solo[0] <= 24, "solo los sábados: entre dos y tres semanas, sale " + solo[0]);
        // La racha adelanta la fecha y al parar se atrasa
        List<Datos.Rato> base = new ArrayList<Datos.Rato>();
        for (int i = 7; i < 63; i += 2) base.add(rato("serie", "Dark", ahora - i * 86400000L, 45));
        double parado = new Ritmo(base, ahora, z).estimar("serie", "Dark", 900 * 60000L)[0];
        for (int i = 0; i < 7; i++) base.add(rato("serie", "Dark", ahora - i * 86400000L, 45));
        double racha = new Ritmo(base, ahora, z).estimar("serie", "Dark", 900 * 60000L)[0];
        igual(true, racha > 0 && racha < parado, "racha " + racha + " antes que parado " + parado);
        String txt = Calculo.lista(Arrays.asList(obra("Dark", 10, null, 1, 2, -3, 4, 5, 7, 8, 9, 10)), Arrays.<String[]>asList(new String[] {"Dune", "peli"}), "23/12/2026");
        igual(true, txt.contains("Dark: Solo el 6 (1,0 GB)") && txt.contains("QUIERO VER\r\n\r\nDune"), "lista para el PC");
        String vid = "/x/Series/Dark/Dark S01E03 1080p.mkv", film = "/x/Pelis/Dune (2021).mkv";
        Object[][] sub = { // vídeo, subtítulo, único vídeo, misma serie, encaje
            {vid, "Dark S01E03 1080p.es.srt", false, true, 4}, {vid, "dark.1x03.castellano.srt", false, true, 3}, {vid, "Dark - Temporada 1 Capitulo 3.srt", false, false, 3},
            {vid, "03.srt", false, true, 2}, {vid, "03.srt", false, false, 0}, {vid, "Secretos S01E03.srt", false, true, 2}, {vid, "Secretos S01E03.srt", false, false, 0},
            {vid, "Dark S01E04.srt", true, true, 0}, {vid, "Dark S02E03.srt", false, true, 0}, {vid, "spanish.srt", false, true, 0}, {vid, "spanish.srt", true, true, 1},
            {film, "dune.2021.1080p.bluray.srt", false, false, 3}, {film, "Dune spanish.srt", false, false, 3}, {film, "Dune (1984).srt", false, false, 0}, {film, "Heat.srt", false, false, 0}, {film, "subtitulos.srt", true, true, 1} };
        for (Object[] x : sub) igual(x[4], Nombres.encaja((String) x[0], (String) x[1], (Boolean) x[2], (Boolean) x[3]), x[1] + " para " + x[0] + (((Boolean) x[2]) ? ", único" : ""));
        igual("true true false", Nombres.espanol("Dark.es.srt") + " " + Nombres.espanol("2_Spanish.srt") + " " + Nombres.espanol("Dark.en.srt"), "español primero");
        igual("true true false", Nombres.carpetaDeSubtitulos("Subs") + " " + Nombres.carpetaDeSubtitulos("Subtítulos") + " " + Nombres.carpetaDeSubtitulos("Suburra"), "carpetas de subtítulos");
        long h = 45 * 60000L; // VLC: qué ha pasado al cerrar
        igual("0 0 3 1 1 2 3 3 3", Motor.cierre(true, 26 * 60000L, h, 26 * 60000L, 0, h) + " " + Motor.cierre(true, 0, h, 5000, 0, h) + " " + Motor.cierre(true, 0, 0, 3000, 0, h)
                + " " + Motor.cierre(true, 0, 0, h, 0, h) + " " + Motor.cierre(true, 0, 0, 19 * 60000L, 26 * 60000L, h) + " " + Motor.cierre(true, 0, 0, h / 2, 0, h)
                + " " + Motor.cierre(false, 0, 0, h, 0, h) + " " + Motor.cierre(true, -1, -1, h, 0, h) + " " + Motor.cierre(true, 0, 0, h, 0, 0), "a medias, al principio, no abre, final, final desde la mitad, muy rápido, error, sin respuesta, sin duración");
        // ---- 1.6: una sola carpeta
        igual("peli leer copias null null", Nombres.dentro("Pelis/Heat/Heat.mkv") + " " + Nombres.dentro("Libros/a.epub") + " " + Nombres.dentro("Copias/x.json") + " " + Nombres.dentro("Dark S01E03.mkv") + " " + Nombres.dentro("Dark/S01E03.mkv"), "qué hay en cada carpeta de Hop");
        nombre("/storage/emulated/0/Hop/Dark S01E03.mkv", "serie | Dark | T1 E3"); nombre("/storage/emulated/0/Hop/Anime/Dr. Stone - 05.mkv", "anime | Dr. Stone | T1 E5"); nombre("/storage/emulated/0/Entrada/Heat (1995).mkv", "peli | Heat | 1995");
        igual("4 3 3", Nombres.encaja("/x/Heat (1995).mkv", "Heat (1995).srt", false, false) + " " + Nombres.encaja("/x/Heat.1995.1080p.BluRay.mkv", "Heat 1995 castellano.srt", false, false) + " " + Nombres.encaja("/x/Dark S01E03 1080p.mkv", "dark.1x03.es.srt", false, false), "subtítulo junto al vídeo");
        // ---- 1.5: de quién es cada subtítulo suelto
        List<String[]> pel = new ArrayList<String[]>(); pel.add(new String[] { "a", "", "/x/El padrino (1972).mkv" }); pel.add(new String[] { "b", "", "/x/Interstellar.2014.1080p.mkv" });
        igual("[a, b]", Arrays.toString(Orden.emparejar(Arrays.asList("The.Godfather.1972.BluRay.srt", "subtitulos_final.srt"), pel)), "uno por el año y el otro porque es el que queda");
        igual("[b, a]", Arrays.toString(Orden.emparejar(Arrays.asList("interstellar-spa.srt", "The Godfather.srt"), pel)), "por el título"); igual("[null, null]", Arrays.toString(Orden.emparejar(Arrays.asList("uno.srt", "dos.srt"), pel)), "si no se sabe, no se inventa"); igual("[null]", Arrays.toString(Orden.emparejar(Arrays.asList("2_Spanish.srt"), pel)), "uno para dos pelis");
        igual("manga comic manga comic null null", Comic.sentido("Manga/Vagabond/01.cbz") + " " + Comic.sentido("Cómics/Saga 1.pdf") + " " + Comic.sentido("Batman (manga) 01.pdf") + " " + Comic.sentido("Astérix en Hispania.pdf") + " " + Comic.sentido("Vagabond 01.pdf") + " " + Comic.sentido("Mangaka 01.cbz"), "manga o cómic por la carpeta o el nombre");
        org.json.JSONArray anl = new org.json.JSONArray("[{\"title\":{\"romaji\":\"Kimetsu no Yaiba\",\"english\":\"Demon Slayer\",\"native\":null},\"synonyms\":[\"Guardianes de la Noche\"],\"format\":\"MANGA\",\"countryOfOrigin\":\"JP\"},{\"title\":{\"romaji\":\"Na Honjaman Level Up\",\"english\":\"Solo Leveling\"},\"synonyms\":[],\"format\":\"MANGA\",\"countryOfOrigin\":\"KR\"},{\"title\":{\"romaji\":\"Sousou no Frieren\",\"english\":\"Frieren: Beyond Journey's End\"},\"format\":\"MANGA\",\"countryOfOrigin\":\"JP\"},{\"title\":{\"romaji\":\"Overlord\"},\"format\":\"NOVEL\",\"countryOfOrigin\":\"JP\"}]");
        igual("manga manga comic manga null null manga", Comic.sentido(anl, "Guardianes de la noche") + " " + Comic.sentido(anl, "Demon Slayer edición de lujo") + " " + Comic.sentido(anl, "Solo Leveling") + " " + Comic.sentido(anl, "Frieren") + " " + Comic.sentido(anl, "Overlord") + " " + Comic.sentido(anl, "Saga") + " " + Comic.sentido(anl, "DemonSlayer"), "y por AniList, solo si se llama igual");
        igual("true false [1600, 2461] [2400, 1560] [1091, 8249]", Comic.es("Tomo 1.PDF") + " " + Nombres.ajeno("a.pdf") + " " + Arrays.toString(Pdf.medida(595, 915)) + " " + Arrays.toString(Pdf.medida(1200, 780)) + " " + Arrays.toString(Pdf.medida(500, 3780)), "cómic en PDF"); igual("Astérix | Tomo 3 | manga", Comic.parte("Astérix 03.pdf").titulo + " | " + Comic.parte("Astérix 03.pdf").nombre + " | " + Orden.de("Astérix 03.pdf", new java.util.HashMap<String, String>(), null).k, "y se ordena como los demás"); igual("true false true", Nombres.ajeno("Libro.mobi") + " " + Nombres.ajeno("Libro.epub") + " " + Nombres.ajeno("Tomo 1.cbr"), "lo que no sabe abrir");
        // ---- 1.4: con qué se llena el widget
        igual("s:Dark l:Olmos", llenar("sD9 sF5 lO7 mV3"), "manga y libros, un solo sitio: lo último"); igual("p:Heat", llenar("pH5"), "solo una peli a medias"); igual("p:Heat*", llenar("pH0"), "solo una peli sin empezar");
        igual("s:Dark* p:Heat* a:Frieren* l:Vagabond*", llenar("sD0 pH0 aR0 mV0"), "nada a medias: una propuesta por categoría"); igual("p:Heat s:Dark*+", llenar("pH5 sD0 sF0"), "una peli a medias y una propuesta por categoría");
        igual("s:Dark p:Heat*", llenar("sD9 sF5 sL3 pH0"), "ninguna categoría sale dos veces"); igual("s:Dark*+", llenar("sD0 sF0 sL0 sM0"), "todo de una categoría");
        igual("s:Dark p:-Alien", llenar("sD5", "Alien", "Dune"), "si no queda nada de una categoría, qué descargar"); igual("p:Heat", llenar("pH5", "Alien"), "ni para descargar se repite"); igual("p:-Alien", llenar("", "Alien", "Dune", "Ran", "Up"), "sin nada: arriba va el aviso"); igual("", llenar(""), "vacío del todo");
        VUELTAS.put("serie", 1); igual("s:Fargo*+", llenar("sD0 sF0 sL0 sM0 sN0"), "pedir otra"); VUELTAS.clear();
        // ---- 1.2: por dónde va VLC entre aviso y aviso
        Reloj r = new Reloj(); r.poner(12345, 0); r.andar(true, 100); r.dice(0, 150);
        igual("12345 12745", r.va(100) + " " + r.va(500), "empieza donde ibas aunque VLC diga 0"); r.dice(13000, 1000); igual("13200 14000", r.va(1200) + " " + r.va(9000), "entre avisos se calcula, y si calla no se inventa más de un segundo");
        r.poner(600000, 10000); r.dice(14000, 10050); igual("600100", "" + r.va(10100), "un aviso de antes del salto no cuenta"); r.dice(600120, 10300); r.andar(false, 10400); igual("600220 600220", r.va(10400) + " " + r.va(20000), "en pausa no avanza");
        r.andar(true, 20000); igual("600420", "" + r.va(20200), "y luego sigue"); r.poner(5000, 30000); igual("5000", "" + r.va(30000), "salto atrás");
        // ---- 0.5: copia antes de actualizar
        java.io.File dir = java.nio.file.Files.createTempDirectory("hop").toFile(), db = new java.io.File(dir, "historial.db"), cop = new java.io.File(dir, "antes");
        for (int ver = 4; ver <= 11; ver++) {
            java.nio.file.Files.write(db.toPath(), ("version " + ver).getBytes()); java.nio.file.Files.write(new java.io.File(dir, "historial.db-wal").toPath(), ("cambios " + ver).getBytes());
            Guarda.copiar(db, cop, "historial-" + ver + ".db", 2);
        }
        String[] hay = cop.list(); Arrays.sort(hay);
        igual("[historial-10.db, historial-10.db-wal, historial-11.db, historial-11.db-wal]", Arrays.toString(hay), "guarda las dos últimas versiones");
        igual("version 11 cambios 11", new String(java.nio.file.Files.readAllBytes(new java.io.File(cop, "historial-11.db").toPath())) + " " + new String(java.nio.file.Files.readAllBytes(new java.io.File(cop, "historial-11.db-wal").toPath())), "copia idéntica, con los cambios pendientes");
        System.out.println((total - fallos) + " de " + total + " pruebas bien");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
