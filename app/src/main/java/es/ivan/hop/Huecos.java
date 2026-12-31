package es.ivan.hop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Con qué se llena el widget, que tiene cuatro sitios. Cada categoría sale una vez como mucho. Por orden: lo que tienes a medias; propuestas de las que faltan,
 * y si en el móvil no queda nada de alguna, lo que podrías descargar. Sin nada de Android.
 */
final class Huecos {
    private Huecos() { }

    static final int SITIOS = 4;
    static final String[] CATEGORIAS = { "serie", "anime", "peli", "leer", "youtube" }; // manga, cómic y libros comparten categoría; de YouTube solo sale lo que está a medias

    static final class Hueco {
        int cual;               // posición en CATEGORIAS
        Obra obra;              // uno de los dos, o ninguno si no está en el móvil
        Datos.Leyendo leo;
        boolean propuesta, otra;
        String titulo, tipo, de; // lo que no está en el móvil; de: por qué se recomienda, o null si lo apuntaste tú
        long ultima() { return obra != null ? obra.ultima : leo != null ? leo.ultima : 0; }
    }

    /** Vueltas: cuántas veces has pedido otra hoy en cada categoría. Fuera: {título, tipo, por qué} de lo que no tienes. */
    static List<Hueco> elegir(List<Obra> obras, List<Datos.Leyendo> lecturas, Map<String, Integer> vueltas, List<String[]> fuera) {
        List<List<Hueco>> medias = new ArrayList<List<Hueco>>(), nuevas = new ArrayList<List<Hueco>>();
        for (int i = 0; i < 5; i++) { medias.add(new ArrayList<Hueco>()); nuevas.add(new ArrayList<Hueco>()); }
        for (Obra o : obras) for (int i = 0; i < 5; i++) if (i != 3 && o.sig != null && o.abandonada == 0 && CATEGORIAS[i].equals(o.tipo)) { Hueco h = new Hueco(); h.cual = i; h.obra = o; (o.ultima > 0 ? medias : nuevas).get(i).add(h); }
        for (Datos.Leyendo l : lecturas) if (l.hecho < l.total) { Hueco h = new Hueco(); h.cual = 3; h.leo = l; (l.ultima > 0 ? medias : nuevas).get(3).add(h); }
        List<Hueco> r = new ArrayList<Hueco>();
        for (List<Hueco> l : medias) {
            Collections.sort(l, RECIENTE);
            if (l.isEmpty()) continue;
            r.add(l.get(0));
        }
        Collections.sort(r, RECIENTE);

        // Propuestas: una de cada categoría en la que no tienes nada a medias
        List<Hueco> una = new ArrayList<Hueco>();
        for (int i = 0; i < 4; i++) {
            List<Hueco> l = nuevas.get(i);
            if (l.isEmpty() || !medias.get(i).isEmpty()) continue;
            Collections.sort(l, PUNTOS);
            Integer v = vueltas.get(CATEGORIAS[i]);
            Collections.rotate(l, -(v == null ? 0 : v) % l.size());
            Hueco h = l.get(0); h.propuesta = true; h.otra = l.size() > 1;
            una.add(h);
        }
        Collections.sort(una, PUNTOS);
        r.addAll(una);
        boolean[] hay = new boolean[5];
        for (Hueco h : r) hay[h.cual] = true;
        // Lo que no está en el móvil no puede ir en la tarjeta grande, que es para darle al play
        for (String[] f : fuera) {
            if (r.size() >= (hayGrande(r) ? SITIOS : SITIOS - 1)) break;
            Hueco h = new Hueco(); h.titulo = f[0]; h.tipo = f[1]; h.de = f[2]; h.propuesta = true;
            h.cual = f[1].equals("serie") ? 0 : f[1].equals("anime") ? 1 : f[1].equals("peli") ? 2 : 3;
            if (hay[h.cual]) continue;
            hay[h.cual] = true;
            r.add(h);
        }
        return r;
    }

    static boolean hayGrande(List<Hueco> l) { return !l.isEmpty() && l.get(0).titulo == null; }

    private static final Comparator<Hueco> RECIENTE = new Comparator<Hueco>() { @Override public int compare(Hueco a, Hueco b) { return Long.compare(b.ultima(), a.ultima()); } };
    private static final Comparator<Hueco> PUNTOS = new Comparator<Hueco>() { @Override public int compare(Hueco a, Hueco b) { return Double.compare(b.obra == null ? 0 : b.obra.puntos, a.obra == null ? 0 : a.obra.puntos); } };
}
