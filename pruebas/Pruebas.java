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

    // ---- Copia de Mihon inventada, byte a byte
    static void varint(java.io.ByteArrayOutputStream o, long v) { while ((v & ~0x7fL) != 0) { o.write((int) (v & 0x7f) | 0x80); v >>>= 7; } o.write((int) v); }
    static void num(java.io.ByteArrayOutputStream o, int campo, long v) { varint(o, campo << 3); varint(o, v); }
    static void bytes(java.io.ByteArrayOutputStream o, int campo, byte[] v) { varint(o, campo << 3 | 2); varint(o, v.length); o.write(v, 0, v.length); }
    static byte[] capitulo(String url, String nombre, boolean leido, float n) throws Exception {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        bytes(o, 1, url.getBytes("UTF-8")); bytes(o, 2, nombre.getBytes("UTF-8"));
        if (leido) num(o, 4, 1);
        varint(o, 9 << 3 | 5); int f = Float.floatToIntBits(n); for (int i = 0; i < 4; i++) o.write(f >> (8 * i));
        varint(o, 22 << 3 | 1); for (int i = 0; i < 8; i++) o.write(0); // campo que no usamos
        return o.toByteArray();
    }
    static byte[] mihon() throws Exception {
        java.io.ByteArrayOutputStream m = new java.io.ByteArrayOutputStream(), h = new java.io.ByteArrayOutputStream(), t = new java.io.ByteArrayOutputStream(), z = new java.io.ByteArrayOutputStream();
        num(m, 1, -5L); bytes(m, 2, "u".getBytes()); bytes(m, 3, "Vagabond ñ".getBytes("UTF-8"));
        bytes(m, 16, capitulo("c3", "Capítulo 3", false, 3)); bytes(m, 16, capitulo("c2", "Capítulo 2", true, 2));
        bytes(m, 16, capitulo("c1", "Capítulo 1", true, 1)); bytes(m, 16, capitulo("c4", "Capítulo 4", false, 4));
        bytes(h, 1, "c2".getBytes()); num(h, 2, 1798000000000L); num(h, 3, 900000); bytes(m, 104, h.toByteArray());
        bytes(t, 1, m.toByteArray());
        m = new java.io.ByteArrayOutputStream(); bytes(m, 3, "Sin leer".getBytes()); bytes(t, 1, m.toByteArray());
        java.util.zip.GZIPOutputStream g = new java.util.zip.GZIPOutputStream(z); g.write(t.toByteArray()); g.close();
        return z.toByteArray();
    }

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

    public static void main(String[] a) throws Exception {
        List<Mihon.Manga> mm = Mihon.leer(new java.io.ByteArrayInputStream(mihon()));
        igual(1, mm.size(), "Mihon: solo lo que has leído");
        Mihon.Manga v = mm.get(0);
        igual("Vagabond ñ, 2 de 4, sigue Capítulo 3, Capítulo 2 900000 1798000000000", v.titulo + ", " + v.leidos + " de " + v.total + ", sigue " + v.siguiente + ", "
                + v.lecturas.get(0).capitulo + " " + v.lecturas.get(0).duro + " " + v.lecturas.get(0).cuando, "Mihon: progreso y tiempo");
        String error = "nada";
        try { Mihon.leer(new java.io.ByteArrayInputStream(new byte[] {10, 100, 1})); } catch (java.io.IOException e) { error = e.getMessage(); }
        igual("copia de Mihon cortada", error, "Mihon: archivo dañado");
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
