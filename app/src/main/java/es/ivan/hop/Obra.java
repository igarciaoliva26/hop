package es.ivan.hop;

import java.util.ArrayList;
import java.util.List;

/** Una serie, un anime o una peli con todo lo que se ha calculado sobre ella. Sin nada de Android. */
final class Obra {
    /** Lo que dice el catálogo. */
    static final class Info {
        int[] temporadas = {};  // capítulos ya emitidos de cada temporada; la posición 0 es la T1
        int minutos;
        boolean sigue;          // los capítulos no vuelven a empezar en cada temporada: la segunda va del 25 al 48
        long bytes;             // tamaño medio por capítulo de su categoría, para estimar
    }

    String grupo, tipo, titulo;
    int anio;
    List<Ficha> caps = new ArrayList<Ficha>();
    Info info;
    Motor.Propuesta sig;        // lo que tocaría poner, si está en el móvil
    long abandonada, ultima, hecha;
    double puntos;

    int vistos, quedan;
    long quedaMs, antesMs;      // hasta acabar; hasta el primer capítulo que falta
    List<int[]> faltan = new ArrayList<int[]>();          // {temporada, capítulo}
    List<long[]> temporadasHechas = new ArrayList<long[]>(); // {temporada, cuándo}
    long bytesFaltan;
    boolean corrido;            // anime numerado sin contar temporadas: "Serie 30"

    /** La temporada y el capítulo como se enseñan. Lo numerado de corrido se reparte en temporadas y conserva su número. */
    int[] vista(int t, int c) {
        if (corrido) for (int i = 0, n = c; i < info.temporadas.length; i++) { if (n <= info.temporadas[i] || i == info.temporadas.length - 1) return new int[] { i + 1, c }; n -= info.temporadas[i]; }
        return new int[] { t, c };
    }
    String etiqueta(Ficha f) { int[] v = vista(f.temporada, f.capitulo); return f.episodio() ? "T" + v[0] + " E" + v[1] : f.etiqueta(); }

    int diasFin = -1, diasFalta = -1;   // -1: aún no se sabe
    double reciente, normal;            // minutos al día
}
