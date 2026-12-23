package es.ivan.hop;

import java.util.ArrayList;
import java.util.List;

/** Una serie, un anime o una peli con todo lo que se ha calculado sobre ella. Sin nada de Android. */
final class Obra {
    /** Lo que dice el catálogo. */
    static final class Info {
        int[] temporadas = {};  // capítulos ya emitidos de cada temporada; la posición 0 es la T1
        int minutos;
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

    int diasFin = -1, diasFalta = -1;   // -1: aún no se sabe
    double reciente, normal;            // minutos al día
}
