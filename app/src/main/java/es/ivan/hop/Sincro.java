package es.ivan.hop;

import java.util.List;

/**
 * Recoloca un subtítulo que va desfasado. Compara cuándo hay texto con cuándo se habla en el vídeo, probando desplazamientos y
 * las velocidades habituales (cine a 24 imágenes, televisión europea a 25). Cuándo se habla sale de otro subtítulo que ya vaya
 * bien, como el inglés que trae dentro el vídeo, o del sonido. Si no hay un ganador claro, no toca nada.
 */
final class Sincro {
    private Sincro() { }

    static final class Ajuste { double escala; long ms; double seguro; }

    private static final double C = 24000 / 1001.0;
    private static final double[] ESCALAS = { 1, 25 / C, C / 25, 25 / 24.0, 24 / 25.0, 24 / C, C / 24 };
    private static final int PASO = 10, LEJOS = 180000; // milésimas

    static boolean[] habla(List<Srt.Frase> l) {
        long fin = 0;
        for (Srt.Frase f : l) fin = Math.max(fin, f.a);
        boolean[] r = new boolean[(int) Math.min(fin / PASO + 1, 3000000)];
        for (Srt.Frase f : l) for (int i = (int) Math.max(0, f.de / PASO); i < f.a / PASO && i < r.length; i++) r[i] = true;
        return r;
    }

    static final int POCO = 5000; // más que esto no se mueve nada sin que lo pidas

    /** Si el ajuste es de unos pocos segundos en toda la película. Uno grande suele ser una equivocación, y entonces es mejor dejarlo como venía. */
    static boolean poco(Ajuste a, List<Srt.Frase> l) {
        for (Srt.Frase f : l) if (Math.abs(f.de * a.escala + a.ms - f.de) > POCO) return false;
        return true;
    }

    /** Cuánto se ha movido un subtítulo respecto a como venía, en milésimas. -1 si no son el mismo. */
    static long movido(List<Srt.Frase> venia, List<Srt.Frase> esta) {
        int n = venia.size();
        if (n == 0 || n != esta.size() || !venia.get(0).texto.equals(esta.get(0).texto) || !venia.get(n - 1).texto.equals(esta.get(n - 1).texto)) return -1;
        return Math.max(Math.abs(venia.get(0).de - esta.get(0).de), Math.abs(venia.get(n - 1).de - esta.get(n - 1).de));
    }

    /** Unos trozos de un vídeo: cuándo se habla y qué parte se ha mirado. */
    static final class Muestra {
        boolean[] habla = {}, visto = {};
        /** Añade lo que se ha oído desde ese momento. */
        synchronized void meter(long de, boolean[] h) {
            int a = (int) Math.max(0, de / PASO), n = a + h.length;
            if (n > habla.length) { habla = java.util.Arrays.copyOf(habla, n); visto = java.util.Arrays.copyOf(visto, n); }
            for (int i = 0; i < h.length; i++) { habla[a + i] = h[i]; visto[a + i] = true; }
        }
        /** Los mismos trozos, con lo que se habla según otro subtítulo. */
        synchronized Muestra con(boolean[] h) { Muestra m = new Muestra(); m.visto = visto.clone(); m.habla = java.util.Arrays.copyOf(h, visto.length); return m; }
        synchronized long mirado() { long r = 0; for (boolean x : visto) if (x) r += PASO; return r; }
    }

    /** habla: si se habla o no, en trozos de 10 ms. Null si no está claro. */
    static Ajuste buscar(boolean[] habla, List<Srt.Frase> sub) { return buscar(habla, null, sub, LEJOS); }

    /** Con unos trozos. Hay menos con lo que comparar, así que solo se buscan desfases de menos de medio minuto, que son casi todos. */
    static Ajuste buscar(Muestra m, List<Srt.Frase> sub) { synchronized (m) { return m.mirado() < 90000 ? null : buscar(m.habla, m.visto, sub, 30000); } }

    private static Ajuste buscar(boolean[] habla, boolean[] visto, List<Srt.Frase> sub, int LEJOS) {
        if (sub.size() < 20 || habla.length < 60000 / PASO) return null;
        int si = 0, son = 0;
        for (int i = 0; i < habla.length; i++) if (visto == null || visto[i]) { son++; if (habla[i]) si++; }
        double p = si / (double) son;
        if (p < .02 || p > .98) return null;
        // Suma acumulada con media cero: acertar en una frase suma y caer en silencio resta
        double[] s = new double[habla.length + 1];
        for (int i = 0; i < habla.length; i++) s[i + 1] = s[i] + (visto != null && !visto[i] ? 0 : habla[i] ? 1 - p : -p);
        int n = sub.size();
        double todo = 0;
        for (Srt.Frase f : sub) todo += (f.a - f.de) / (double) PASO;
        long centro = (sub.get(0).de + sub.get(n - 1).a) / 2, gira = visto == null ? centro : 0, largo = sub.get(n - 1).a - sub.get(0).de;
        int pasos = 2 * LEJOS / 50 + 1;
        double fuera = visto == null ? .3 : 0; // con unos trozos, lo que no se ha mirado no dice nada
        double[][] v = new double[ESCALAS.length][pasos];
        int be = 0, bo = 0;
        for (int e = 0; e < ESCALAS.length; e++) for (int o = 0; o < pasos; o++) {
            v[e][o] = puntos(s, sub, ESCALAS[e], o * 50L - LEJOS - Math.round(gira * (ESCALAS[e] - 1)), fuera);
            if (v[e][o] > v[be][bo]) { be = e; bo = o; }
        }
        // A igualdad, la velocidad normal
        for (int o = Math.max(0, bo - 60); o < Math.min(pasos, bo + 60); o++) if (v[0][o] >= .98 * v[be][bo]) { be = 0; bo = o; }
        for (int o = 0; be == 0 && o < pasos; o++) if (v[0][o] > v[0][bo]) bo = o;
        // El segundo mejor, sin contar los que dejan todo casi en el mismo sitio
        double otro = 0;
        for (int e = 0; e < ESCALAS.length; e++) for (int o = 0; o < pasos; o++) {
            double lejos = Math.abs((o - bo) * 50 + (ESCALAS[e] - ESCALAS[be]) * (centro - gira)) + Math.abs(ESCALAS[e] - ESCALAS[be]) * largo / 2;
            if (lejos > 3000 && v[e][o] > otro) otro = v[e][o];
        }
        Ajuste a = new Ajuste();
        a.escala = ESCALAS[be];
        long ini = bo * 50L - LEJOS - Math.round(gira * (a.escala - 1));
        double mejor = -1;
        for (long o = ini - 300; o <= ini + 300; o += PASO) { double x = puntos(s, sub, a.escala, o, fuera); if (x > mejor) { mejor = x; a.ms = o; } }
        a.seguro = mejor / Math.max(1, otro);
        if (visto != null) { // solo cuenta el texto que cae en lo que se ha mirado
            todo = 0;
            for (Srt.Frase f : sub) for (int i = Math.max(0, (int) ((f.de * a.escala + a.ms) / PASO)), j = Math.min(visto.length, (int) ((f.a * a.escala + a.ms) / PASO)); i < j; i++) if (visto[i]) todo++;
            if (todo < 3000) return null;
        }
        return a.seguro >= (visto == null ? 1.25 : 1.35) && mejor / todo > .22 * (1 - p) ? a : null;
    }

    private static double puntos(double[] s, List<Srt.Frase> sub, double e, long ms, double fuera) {
        double r = 0;
        int n = s.length - 1;
        for (int i = 0, k = sub.size(); i < k; i++) {
            Srt.Frase f = sub.get(i);
            int a = (int) ((f.de * e + ms) / PASO), b = (int) ((f.a * e + ms) / PASO);
            if (b <= 0 || a >= n) { r -= (b - a) * fuera; continue; }
            r += s[Math.min(n, b)] - s[Math.max(0, a)];
        }
        return r;
    }

    /** Saca del sonido cuándo se habla: energía en la banda de la voz por encima del fondo de esos segundos. */
    static final class Oido {
        private final double k1, k2;
        private final int porTrozo;
        private double bajo, medio, suma;
        private int n;
        private float[] nivel = new float[1 << 16];
        private int trozos;

        Oido(int muestras) { porTrozo = Math.max(1, muestras / 100); k1 = 1 - Math.exp(-2 * Math.PI * 250 / muestras); k2 = 1 - Math.exp(-2 * Math.PI * 3400 / muestras); }

        void oir(double x) {
            bajo += k1 * (x - bajo);
            medio += k2 * (x - bajo - medio); // entre 250 y 3400 Hz
            suma += medio * medio;
            if (++n < porTrozo) return;
            if (trozos == nivel.length) nivel = java.util.Arrays.copyOf(nivel, trozos * 2);
            nivel[trozos++] = (float) (10 * Math.log10(suma / porTrozo + 1));
            n = 0; suma = 0;
        }

        boolean[] habla() {
            float[] f = new float[trozos]; // suavizado de un cuarto de segundo
            double m = 0;
            for (int i = 0; i < trozos; i++) { m += nivel[i]; if (i >= 25) m -= nivel[i - 25]; f[Math.max(0, i - 12)] = (float) (m / Math.min(i + 1, 25)); }
            boolean[] r = new boolean[trozos];
            int v = 3000; // el fondo se mide en ventanas de 30 s
            for (int i = 0; i < trozos; i += v) {
                int j = Math.min(trozos, i + v);
                float[] w = java.util.Arrays.copyOfRange(f, i, j);
                java.util.Arrays.sort(w);
                float fondo = w[w.length / 5], alto = w[w.length * 95 / 100], corte = fondo + Math.max(4, (alto - fondo) * .45f);
                for (int k = i; k < j; k++) r[k] = f[k] > corte;
            }
            return r;
        }
    }
}
