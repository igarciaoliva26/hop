package es.ivan.hop;

/** VLC solo dice por dónde va cuatro veces por segundo. Entre medias se calcula, para que los subtítulos salgan a su hora. */
final class Reloj {
    private long base, cuando, salto = -9999;
    private float velocidad = 1;
    private boolean anda;

    /** Lo que dice VLC. Al abrir dice 0 aunque empiece más adelante, y tras un salto puede llegar todavía un aviso del sitio anterior: esos no cuentan. */
    void dice(long ms, long ahora) { if (ms <= 0 || ahora - salto < 700 && Math.abs(ms - base) > 2000) return; base = ms; cuando = ahora; }
    void poner(long ms, long ahora) { base = ms; cuando = salto = ahora; }
    void andar(boolean si, long ahora) { if (si != anda) { base = va(ahora); cuando = ahora; anda = si; } }
    void velocidad(float v, long ahora) { base = va(ahora); cuando = ahora; velocidad = v; }
    /** Si VLC lleva un segundo callado es que está cargando: no se inventa más. */
    long va(long ahora) { return anda ? base + (long) (Math.max(0, Math.min(1000, ahora - cuando)) * velocidad) : base; }
}
