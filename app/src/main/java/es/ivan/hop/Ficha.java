package es.ivan.hop;

/** Lo que se sabe de un vídeo. Sin nada de Android para poder probarlo en el PC. */
final class Ficha {
    static final String SERIE = "serie", ANIME = "anime", PELI = "peli", YOUTUBE = "youtube";

    String tipo = PELI, titulo = "";
    int temporada = 1, capitulo = -1, anio;

    // Del archivo
    long archivo = -1, anadido, duracion, bytes;
    int alto;               // de la imagen, para comparar calidades
    String ruta = "";

    // De tu historial
    long posicion, acumulado, ultima;
    boolean visto;

    boolean episodio() { return capitulo >= 0; }

    /** Agrupa los capítulos de una misma serie aunque cambien mayúsculas, tildes o puntos. */
    String grupo() { return tipo.equals(YOUTUBE) ? "y|" + Nombres.normal(titulo) : (episodio() ? "s|" : "p|") + Nombres.normal(titulo) + (episodio() || anio == 0 ? "" : "|" + anio); }

    /** Identifica el contenido, no el archivo: si lo borras y lo vuelves a copiar, conserva el historial. */
    String clave() { return episodio() ? grupo() + "|" + temporada + "|" + capitulo : grupo(); }

    String etiqueta() { return episodio() ? "T" + temporada + " E" + capitulo : anio > 0 ? String.valueOf(anio) : tipo.equals(YOUTUBE) ? "YouTube" : "Peli"; }

    int porcentaje() { return duracion <= 0 ? 0 : (int) Math.min(100, posicion * 100 / duracion); }

    boolean empezado() { return !visto && posicion > 60000; }

    long queda() { return Math.max(0, duracion - posicion); }
}
