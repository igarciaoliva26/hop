package es.ivan.hop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Decide qué está visto, qué capítulo toca y en qué orden enseñarlo. */
final class Motor {
    private Motor() { }

    static final int VISTO = 2, DUDA = 1, A_MEDIAS = 0;

    /** Llegar al final no basta: hay que haber pasado viendo al menos el 40 % de lo que dura. */
    static int juzgar(long posicion, long duracion, long acumulado, boolean terminado, int umbral) {
        if (duracion <= 0) return terminado ? DUDA : A_MEDIAS;
        if (!terminado && posicion * 100 < duracion * umbral) return A_MEDIAS;
        return acumulado * 100 >= duracion * 40 ? VISTO : DUDA;
    }

    static final int MINUTO = 0, FINAL = 1, FINAL_RARO = 2, NADA = 3;

    /**
     * Qué quiere decir lo que devuelve VLC. Al salir a medias da el minuto y la duración, pero al llegar al final
     * ya ha soltado el vídeo y contesta 0 de 0, igual que si no hubiera podido abrirlo. Los distingue el tiempo que ha pasado.
     */
    static int cierre(boolean bien, long posicion, long total, long reloj, long desde, long duracion) {
        if (posicion < 0) return NADA;
        if (posicion > 0 || total > 0) return MINUTO;
        long resto = duracion - desde;
        if (!bien || duracion <= 0 || reloj * 100 < resto * 40) return NADA;
        return reloj * 100 < resto * 80 ? FINAL_RARO : FINAL; // más rápido que a 1,25x: se pregunta
    }

    /**
     * Tiempo dedicado de verdad. El reloj cuenta también las pausas y el rato en segundo plano,
     * así que se limita a lo que ha avanzado el vídeo, con margen para rebobinar.
     */
    static long dedicado(long reloj, long desde, long hasta) {
        return Math.max(0, Math.min(reloj, Math.max(0, hasta - desde) * 5 / 4 + 60000));
    }

    /** Un vídeo por serie o peli: lo que tocaría poner. */
    static final class Propuesta {
        Ficha f;
        boolean falta;      // hay un hueco: el capítulo que tocaba no está descargado
        int pendientes;     // capítulos descargados sin ver
        double puntos;
    }

    static List<Propuesta> proponer(List<Ficha> todas, long ahora, double[] rutina) {
        Map<String, List<Ficha>> grupos = new LinkedHashMap<String, List<Ficha>>();
        for (Ficha f : todas) {
            List<Ficha> g = grupos.get(f.grupo());
            if (g == null) grupos.put(f.grupo(), g = new ArrayList<Ficha>());
            g.add(f);
        }
        List<Propuesta> r = new ArrayList<Propuesta>();
        for (List<Ficha> g : grupos.values()) {
            Propuesta p = siguiente(g);
            if (p == null) continue;
            long ultima = 0;
            for (Ficha f : g) ultima = Math.max(ultima, f.ultima);
            double dias = (ahora - ultima) / 86400000.0;
            if (ultima > 0) p.puntos += 3 * Math.exp(-dias / 14);                          // lo reciente pesa y se va apagando
            else p.puntos += 0.5 * Math.exp(-(ahora - p.f.anadido) / 86400000.0 / 14);      // recién descargado
            if (p.f.empezado()) p.puntos += 1;
            if (p.falta) p.puntos -= 1.5;
            if (p.f.tipo.equals(Ficha.YOUTUBE) && ultima == 0) p.puntos -= 5; // los vídeos sueltos no se proponen antes que lo demás
            p.puntos += 2 * rutina[indice(p.f.tipo)];
            r.add(p);
        }
        Collections.sort(r, new Comparator<Propuesta>() {
            @Override public int compare(Propuesta a, Propuesta b) { return Double.compare(b.puntos, a.puntos); }
        });
        return r;
    }

    /** El que está a medias; si no, el primero sin ver después del último visto. Null si no queda nada. */
    static Propuesta siguiente(List<Ficha> grupo) {
        // Solo puede haber historial de capítulos cuyo archivo ya no está: cuentan para saber por dónde vas, no para proponer
        List<Ficha> g = new ArrayList<Ficha>(grupo);
        Collections.sort(g, new Comparator<Ficha>() {
            @Override public int compare(Ficha a, Ficha b) {
                return a.temporada != b.temporada ? a.temporada - b.temporada : a.capitulo - b.capitulo;
            }
        });
        Propuesta p = new Propuesta();
        Ficha ultimoVisto = null, medias = null;
        for (Ficha f : g) {
            if (f.visto) ultimoVisto = f;
            if (f.archivo >= 0 && !f.visto) p.pendientes++;
            if (f.archivo >= 0 && f.empezado() && (medias == null || f.ultima > medias.ultima)) medias = f;
        }
        if (medias != null) { p.f = medias; return p; }
        boolean pasado = ultimoVisto == null;
        for (Ficha f : g) {
            if (!pasado) { pasado = f == ultimoVisto; continue; }
            if (f.archivo < 0 || f.visto) continue;
            p.f = f;
            p.falta = ultimoVisto != null && f.episodio()
                    && (f.temporada == ultimoVisto.temporada ? f.capitulo > ultimoVisto.capitulo + 1 : f.temporada > ultimoVisto.temporada + 1 || f.capitulo > 1);
            return p;
        }
        return null;
    }

    static int indice(String tipo) { return tipo.equals(Ficha.SERIE) ? 0 : tipo.equals(Ficha.ANIME) ? 1 : 2; }

    /**
     * Qué sueles ver a esta hora: reparto entre serie, anime y peli según tus sesiones de hora parecida
     * y del mismo tipo de día. Sin datos suficientes no opina.
     * Cada sesión es {hora 0-23, 1 si es fin de semana, índice de tipo}.
     */
    static double[] rutina(List<int[]> sesiones, int hora, boolean finde) {
        double[] r = new double[3];
        int n = 0;
        for (int[] s : sesiones) {
            int d = Math.abs(s[0] - hora);
            if (Math.min(d, 24 - d) > 2 || (s[1] == 1) != finde) continue;
            r[s[2]]++;
            n++;
        }
        for (int i = 0; i < 3; i++) r[i] = n < 4 ? 0 : r[i] / n;
        return r;
    }
}
