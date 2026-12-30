package es.ivan.hop;

/** El anime se numera de dos formas, y cada web usa la suya. */
final class Anime {
    private Anime() { }

    /**
     * El anime se numera de dos formas: por temporadas o de corrido. Devuelve la otra, o null si es la misma.
     * temporadas: capítulos de cada una, según TMDB.
     */
    static Ficha otra(Ficha f, int[] temporadas) {
        int t = f.temporada, c = f.capitulo;
        if (t == 1) { while (t <= temporadas.length && c > temporadas[t - 1]) c -= temporadas[t++ - 1]; if (t == 1 || t > temporadas.length) return null; }
        else { if (t > temporadas.length + 1) return null; for (int i = 0; i < t - 1; i++) c += temporadas[i]; t = 1; }
        Ficha r = new Ficha();
        r.tipo = f.tipo; r.titulo = f.titulo; r.anio = f.anio; r.archivo = f.archivo; r.ruta = f.ruta; r.duracion = f.duracion; r.temporada = t; r.capitulo = c;
        return r;
    }
}
