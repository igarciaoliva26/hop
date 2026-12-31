package es.ivan.hop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Qué te queda, qué te falta por descargar y en qué se traduce. Sin nada de Android. */
final class Calculo {
    private Calculo() { }

    static List<Obra> obras(List<Ficha> todas, Map<String, Obra.Info> catalogo, Map<String, Long> abandonadas, List<Motor.Propuesta> propuestas) {
        Map<String, Obra> r = new LinkedHashMap<String, Obra>();
        for (Ficha f : todas) {
            Obra o = r.get(f.grupo());
            if (o == null) {
                o = new Obra();
                o.grupo = f.grupo(); o.tipo = f.tipo; o.titulo = f.titulo; o.anio = f.anio;
                o.info = catalogo.get(o.grupo);
                Long a = abandonadas.get(o.grupo);
                o.abandonada = a == null ? 0 : a;
                r.put(o.grupo, o);
            }
            if (f.archivo >= 0) { o.tipo = f.tipo; o.titulo = f.titulo; } // manda el archivo sobre el historial antiguo
            o.caps.add(f);
            o.ultima = Math.max(o.ultima, f.ultima);
        }
        for (Motor.Propuesta p : propuestas) { Obra o = r.get(p.f.grupo()); if (o != null) { o.sig = p; o.puntos = p.puntos; } }
        // Tamaño medio por categoría, para lo que aún no tiene ningún archivo propio
        Map<String, long[]> medias = new LinkedHashMap<String, long[]>();
        for (Ficha f : todas) {
            if (f.bytes <= 0 || !f.episodio()) continue;
            long[] m = medias.get(f.tipo);
            if (m == null) medias.put(f.tipo, m = new long[2]);
            m[0] += f.bytes; m[1]++;
        }
        for (Obra o : r.values()) {
            long[] m = medias.get(o.tipo);
            completar(o, m == null ? 350L << 20 : m[0] / m[1]);
        }
        return new ArrayList<Obra>(r.values());
    }

    /** 2160, 1080, 720... Una peli panorámica tiene menos alto del que dice su nombre, así que cuenta también el ancho. */
    static int calidad(int ancho, int alto) {
        int a = Math.max(ancho, alto), b = Math.min(ancho, alto);
        return a >= 3400 || b >= 2000 ? 2160 : a >= 2400 || b >= 1400 ? 1440 : a >= 1800 || b >= 1000 ? 1080 : a >= 1200 || b >= 700 ? 720 : b;
    }

    /** Lo mismo guardado en más de un archivo. Una peli con año y otra igual sin él cuentan como la misma. Delante, lo último que ha llegado. */
    static List<List<Ficha>> dobles(List<Ficha> todas) {
        Map<String, List<Ficha>> m = new LinkedHashMap<String, List<Ficha>>();
        for (Ficha f : todas) {
            if (f.archivo < 0 || f.tipo.equals(Ficha.YOUTUBE)) continue;
            String k = f.episodio() ? f.clave() : "p|" + Nombres.normal(f.titulo);
            List<Ficha> l = m.get(k);
            if (l == null) m.put(k, l = new ArrayList<Ficha>());
            l.add(f);
        }
        List<List<Ficha>> r = new ArrayList<List<Ficha>>();
        for (List<Ficha> l : m.values()) {
            java.util.Set<Integer> anios = new java.util.HashSet<Integer>();
            for (Ficha f : l) if (f.anio > 0) anios.add(f.anio);
            if (l.size() < 2 || anios.size() > 1) continue; // dos versiones de años distintos son dos pelis
            Collections.sort(l, new Comparator<Ficha>() { @Override public int compare(Ficha a, Ficha b) { return Long.compare(b.anadido, a.anadido); } });
            r.add(l);
        }
        return r;
    }

    private static int id(int t, int c) { return t * 100000 + c; }

    static void completar(Obra o, long bytesCategoria) {
        Collections.sort(o.caps, new Comparator<Ficha>() {
            @Override public int compare(Ficha a, Ficha b) { return id(a.temporada, a.capitulo) - id(b.temporada, b.capitulo); }
        });
        Ficha una = o.caps.get(0);
        if (!una.episodio()) {
            for (Ficha f : o.caps) if (f.visto) { o.vistos = 1; o.hecha = f.ultima; }
            if (o.vistos == 0) { o.quedan = 1; o.quedaMs = una.queda(); }
            return;
        }
        // Un mismo capítulo puede estar dos veces: vale el que esté visto o, si no, el que tenga archivo
        TreeMap<Integer, Ficha> m = new TreeMap<Integer, Ficha>();
        long dur = 0, bytes = 0; int nd = 0, nb = 0, ultimoVisto = 0;
        for (Ficha f : o.caps) {
            Ficha x = m.get(id(f.temporada, f.capitulo));
            if (x == null || f.visto || x.archivo < 0 && !x.visto) m.put(id(f.temporada, f.capitulo), f);
            if (f.duracion > 0) { dur += f.duracion; nd++; }
            if (f.bytes > 0) { bytes += f.bytes; nb++; }
        }
        for (Map.Entry<Integer, Ficha> e : m.entrySet()) if (e.getValue().visto) { o.vistos++; ultimoVisto = e.getKey(); }
        long media = nd > 0 ? dur / nd : (o.info != null && o.info.minutos > 0 ? o.info.minutos : o.tipo.equals(Ficha.ANIME) ? 24 : 45) * 60000L;
        long peso = nb > 0 ? bytes / nb : bytesCategoria;

        int[] temp = o.info == null ? new int[0] : o.info.temporadas;
        // Anime numerado de corrido ("Serie 30" sin temporada): se suma todo como una sola
        int mayor = m.lastKey() % 100000;
        if (temp.length > 1 && m.lastKey() / 100000 <= 1 && (mayor > temp[0] || o.info.sigue)) {
            o.corrido = true;
            // Cuenta hasta el final de la temporada por la que vas o de la que ya tienes algo
            int hasta = ultimoVisto % 100000 + 1, s = 0, tope = 0;
            for (Ficha f : m.values()) if (f.archivo >= 0) hasta = Math.max(hasta, f.capitulo);
            for (int t = 0; t < temp.length; t++) {
                int v = 0; long cuando = 0;
                for (int c = s + 1; c <= s + temp[t]; c++) { Ficha f = m.get(id(1, c)); if (f == null) f = m.get(id(0, c)); if (f != null && f.visto) { v++; cuando = Math.max(cuando, f.ultima); } }
                if (v > 0 && v == temp[t]) o.temporadasHechas.add(new long[] { t + 1, cuando });
                if (s < hasta) tope = s + temp[t];
                s += temp[t];
            }
            temp = new int[] { tope };
        } else for (int t = 1; t <= temp.length; t++) {
            int v = 0; long cuando = 0;
            for (int c = 1; c <= temp[t - 1]; c++) { Ficha f = m.get(id(t, c)); if (f != null && f.visto) { v++; cuando = Math.max(cuando, f.ultima); } }
            if (v > 0 && v == temp[t - 1]) o.temporadasHechas.add(new long[] { t, cuando });
        }

        // Temporadas que cuentan: por la que vas y las que ya has descargado por delante
        int actual = ultimoVisto > 0 ? ultimoVisto / 100000 : m.firstKey() / 100000;
        TreeSet<Integer> cuentan = new TreeSet<Integer>();
        cuentan.add(actual);
        for (Ficha f : m.values()) if (f.archivo >= 0 && f.temporada >= actual) cuentan.add(f.temporada);
        if (actual >= 1 && actual <= temp.length && ultimoVisto % 100000 >= temp[actual - 1] && actual < temp.length && ultimoVisto > 0) cuentan.add(actual + 1);

        boolean antes = true;
        for (int t : cuentan) {
            int max = t >= 1 && t <= temp.length ? temp[t - 1] : 0;
            for (Ficha f : m.values()) if (f.temporada == t) max = Math.max(max, f.capitulo);
            for (int c = 1; c <= max; c++) {
                if (id(t, c) <= ultimoVisto) continue; // lo que te saltaste no se reclama
                Ficha f = m.get(id(t, c));
                if (f != null && f.visto) continue;
                long q = f == null || f.duracion <= 0 ? media : f.queda();
                o.quedan++;
                o.quedaMs += q;
                if (f == null || f.archivo < 0) { o.faltan.add(new int[] { t, c }); antes = false; }
                else if (antes) o.antesMs += q;
            }
        }
        o.bytesFaltan = o.faltan.size() * peso;
        if (o.info != null && temp.length > 0 && o.vistos > 0 && o.quedan == 0) o.hecha = o.ultima;
    }

    /** "Solo el 6", "El 9 y el 10", "Del 12 al 74", "El 3 y del 8 al 10". */
    static String texto(List<int[]> faltan) {
        TreeMap<Integer, List<Integer>> porT = new TreeMap<Integer, List<Integer>>();
        for (int[] x : faltan) {
            List<Integer> l = porT.get(x[0]);
            if (l == null) porT.put(x[0], l = new ArrayList<Integer>());
            l.add(x[1]);
        }
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Integer, List<Integer>> e : porT.entrySet()) {
            String r = rangos(e.getValue());
            if (s.length() > 0) s.append(" · ");
            boolean decir = porT.size() > 1 || e.getKey() > 1;
            s.append(decir ? "T" + e.getKey() + ": " + r : r.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + r.substring(1));
        }
        return s.toString();
    }

    private static String rangos(List<Integer> l) {
        List<String> r = new ArrayList<String>();
        for (int i = 0; i < l.size(); ) {
            int j = i;
            while (j + 1 < l.size() && l.get(j + 1) == l.get(j) + 1) j++;
            if (j - i >= 2) r.add("del " + l.get(i) + " al " + l.get(j));
            else for (int k = i; k <= j; k++) r.add("el " + l.get(k));
            i = j + 1;
        }
        if (l.size() == 1) return "solo el " + l.get(0);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < r.size(); i++) s.append(i == 0 ? "" : i == r.size() - 1 ? " y " : ", ").append(r.get(i));
        return s.toString();
    }

    static String gb(long bytes) {
        if (bytes < 100L << 20) return Math.max(1, bytes >> 20) + " MB";
        return String.format(java.util.Locale.ROOT, "%.1f GB", bytes / 1073741824.0).replace('.', ',');
    }

    /** El archivo que se abre desde el PC. */
    static String lista(List<Obra> obras, List<String[]> deseos, String fecha) {
        StringBuilder s = new StringBuilder("ME FALTA (" + fecha + ")\r\n\r\n");
        List<Obra> l = porUrgencia(obras);
        long total = 0;
        for (Obra o : l) total += o.bytesFaltan;
        if (l.isEmpty()) s.append("No te falta ningún capítulo.\r\n");
        else s.append("Unos ").append(gb(total)).append(" en total\r\n\r\n");
        for (Obra o : l) {
            s.append(o.titulo).append(": ").append(texto(o.faltan)).append(" (").append(gb(o.bytesFaltan)).append(")");
            s.append("\r\n");
        }
        if (!deseos.isEmpty()) {
            s.append("\r\nQUIERO VER\r\n\r\n");
            for (String[] d : deseos) s.append(d[0]).append("\r\n");
        }
        return s.toString();
    }

    /** Solo lo que has empezado y no has abandonado; antes lo que te toca antes. */
    static List<Obra> porUrgencia(List<Obra> obras) {
        List<Obra> r = new ArrayList<Obra>();
        for (Obra o : obras) if (!o.faltan.isEmpty() && o.abandonada == 0) r.add(o);
        Collections.sort(r, new Comparator<Obra>() {
            @Override public int compare(Obra a, Obra b) {
                int x = a.diasFalta < 0 ? 9999 : a.diasFalta, y = b.diasFalta < 0 ? 9999 : b.diasFalta;
                return x != y ? x - y : Long.compare(b.ultima, a.ultima);
            }
        });
        return r;
    }

    /** Recomendaciones del catálogo según lo que más has visto, sin lo que ya tienes ni lo que ya has apuntado. */
    static org.json.JSONArray recomendar(List<Obra> obras, Map<String, Datos.Entrada> catalogo, List<String[]> deseos) throws org.json.JSONException {
        java.util.Set<String> fuera = new java.util.HashSet<String>();
        for (Obra o : obras) fuera.add(Nombres.normal(o.titulo));
        for (String[] d : deseos) fuera.add(Nombres.normal(d[0]));
        List<Obra> gustan = new ArrayList<Obra>();
        for (Obra o : obras) if (o.vistos > 0 && o.abandonada == 0) gustan.add(o);
        java.util.Collections.sort(gustan, new java.util.Comparator<Obra>() { @Override public int compare(Obra p, Obra q) { return Long.compare(q.ultima, p.ultima); } });
        org.json.JSONArray recs = new org.json.JSONArray();
        for (int vuelta = 0; vuelta < 3; vuelta++) for (Obra o : gustan) {
            Datos.Entrada e = catalogo.get(o.grupo);
            org.json.JSONArray l = e == null ? new org.json.JSONArray() : new org.json.JSONArray(e.recomienda);
            for (int i = 0; i < l.length() && recs.length() < 8; i++) {
                if (!fuera.add(Nombres.normal(l.getJSONObject(i).getString("t")))) continue;
                recs.put(l.getJSONObject(i).put("de", o.titulo));
                break;
            }
        }
        return recs;
    }
}
