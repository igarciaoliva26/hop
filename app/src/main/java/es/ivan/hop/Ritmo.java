package es.ivan.hop;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/**
 * Cuándo acabarás algo. Mezcla dos cosas: lo que sueles dedicar a esa categoría cada día de la semana
 * y cómo vas ahora con ese título. La racha pierde la mitad de su peso cada semana, así que si la
 * mantienes la fecha se adelanta sola, y si paras vuelve a lo normal.
 */
final class Ritmo {
    static final int DIAS_MINIMOS = 5, VENTANA = 90;

    private final List<Datos.Rato> ratos;
    private final TimeZone zona;
    private final long hoy;
    private final int historia; // días desde el primer registro, hoy incluido

    Ritmo(List<Datos.Rato> ratos, long ahora, TimeZone zona) {
        this.ratos = ratos;
        this.zona = zona;
        hoy = dia(ahora);
        long primero = hoy;
        for (Datos.Rato r : ratos) primero = Math.min(primero, dia(r.inicio));
        historia = (int) Math.min(VENTANA, hoy - primero + 1);
    }

    private long dia(long t) { return (t + zona.getOffset(t)) / 86400000L; }

    /** 0 es lunes. */
    static int semana(long dia) { return (int) ((dia % 7 + 10) % 7); }

    /** Minutos por día de la semana, o null si aún hay pocos días para saberlo. */
    double[] costumbre(String categoria) {
        if (!hechas.containsKey(categoria)) hechas.put(categoria, costumbreDe(categoria));
        return hechas.get(categoria);
    }
    private final java.util.Map<String, double[]> hechas = new java.util.HashMap<String, double[]>(); // es la misma para todos los títulos

    private double[] costumbreDe(String categoria) {
        double[] m = new double[7];
        Set<Long> dias = new HashSet<Long>();
        for (Datos.Rato r : ratos) {
            long d = dia(r.inicio);
            if (!r.categoria.equals(categoria) || hoy - d >= historia || d > hoy) continue;
            m[semana(d)] += r.duro / 60000.0;
            dias.add(d);
        }
        if (dias.size() < DIAS_MINIMOS) return null;
        // Con menos de dos semanas no hay bastante para distinguir días: media igual para todos
        if (historia < 14) {
            double s = 0; for (double x : m) s += x;
            for (int i = 0; i < 7; i++) m[i] = s / historia;
            return m;
        }
        int[] n = new int[7];
        for (int i = 0; i < historia; i++) n[semana(hoy - i)]++;
        for (int i = 0; i < 7; i++) m[i] /= n[i];
        return m;
    }

    /** {días que faltan o -1, minutos al día con este título ahora, minutos al día normales}. */
    double[] estimar(String categoria, String titulo, long quedaMs) {
        double[] c = costumbre(categoria);
        if (c == null) return new double[] { quedaMs <= 0 ? 0 : -1, 0, 0 };
        double siete = 0, suyo = 0, todo = 0;
        long primero = hoy;
        Set<String> activos = new HashSet<String>();
        for (Datos.Rato r : ratos) {
            if (!r.categoria.equals(categoria)) continue;
            long d = hoy - dia(r.inicio);
            boolean es = r.titulo.equals(titulo);
            if (es) primero = Math.min(primero, dia(r.inicio));
            if (es && d < 7) siete += r.duro / 60000.0;
            if (d < 14) { todo += r.duro; activos.add(r.titulo); if (es) suyo += r.duro; }
        }
        double reciente = siete / Math.max(3, Math.min(7, hoy - primero + 1));
        double parte = suyo > 0 ? suyo / todo : 1.0 / (activos.size() + 1);
        double media = 0;
        for (double x : c) media += x * parte / 7;
        double quedan = quedaMs / 60000.0;
        int n = 0;
        while (quedan > 0.5 && n < 730) {
            n++;
            double w = Math.pow(0.5, n / 7.0);
            quedan -= w * reciente + (1 - w) * c[semana(hoy + n)] * parte;
        }
        return new double[] { n >= 730 ? -1 : n, reciente, media };
    }

    void aplicar(Obra o) {
        double[] f = estimar(o.tipo, o.titulo, o.quedaMs);
        o.diasFin = (int) f[0]; o.reciente = f[1]; o.normal = f[2];
        if (!o.faltan.isEmpty()) o.diasFalta = o.vistos == 0 && o.ultima == 0 ? -1 : o.antesMs == 0 ? 0 : (int) estimar(o.tipo, o.titulo, o.antesMs)[0];
    }
}
