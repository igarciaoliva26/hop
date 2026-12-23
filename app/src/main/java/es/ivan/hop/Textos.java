package es.ivan.hop;

final class Textos {
    private Textos() { }

    static String motivo(Motor.Propuesta p) {
        if (p.f.empezado()) return "A medias";
        if (p.falta) return "Falta un capítulo en medio";
        if (p.f.episodio() && (p.f.capitulo > 1 || p.f.temporada > 1)) return "Siguiente capítulo";
        return "Sin empezar";
    }

    static String detalle(Motor.Propuesta p) {
        String s = p.f.etiqueta();
        if (p.f.duracion > 0) s += p.f.empezado() ? " · quedan " + tiempo(p.f.queda()) : " · " + tiempo(p.f.duracion);
        return s;
    }

    static String tiempo(long ms) {
        long m = Math.max(1, Math.round(ms / 60000.0));
        return m < 60 ? m + " min" : m / 60 + " h" + (m % 60 > 0 ? " " + m % 60 + " min" : "");
    }
}
