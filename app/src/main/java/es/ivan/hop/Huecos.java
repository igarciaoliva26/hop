package es.ivan.hop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Con qué se llena el widget, que tiene cuatro sitios. Por orden: lo que tienes a medias, uno por categoría; propuestas de las categorías que faltan;
 * más cosas a medias; más propuestas, y si en el móvil no queda nada, lo que podrías descargar. Sin nada de Android.
 */
final class Huecos {
    private Huecos() { }

    static final int SITIOS = 4;
    static final String[] CATEGORIAS = { "serie", "anime", "peli", "leer" }; // manga, cómic y libros comparten categoría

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
        for (int i = 0; i < 4; i++) { medias.add(new ArrayList<Hueco>()); nuevas.add(new ArrayList<Hueco>()); }
        for (Obra o : obras) for (int i = 0; i < 3; i++) if (o.sig != null && o.abandonada == 0 && CATEGORIAS[i].equals(o.tipo)) { Hueco h = new Hueco(); h.cual = i; h.obra = o; (o.ultima > 0 ? medias : nuevas).get(i).add(h); }
        for (Datos.Leyendo l : lecturas) if (l.hecho < l.total) { Hueco h = new Hueco(); h.cual = 3; h.leo = l; (l.ultima > 0 ? medias : nuevas).get(3).add(h); }
        List<Hueco> r = new ArrayList<Hueco>(), resto = new ArrayList<Hueco>();
        for (List<Hueco> l : medias) {
            Collections.sort(l, RECIENTE);
            if (l.isEmpty()) continue;
            r.add(l.get(0));
            if (l.get(0).cual < 3) resto.addAll(l.subList(1, l.size())); // de leer, solo lo último
        }
        Collections.sort(r, RECIENTE);
        Collections.sort(resto, RECIENTE);

        // Propuestas: primero una de cada categoría en la que no tienes nada a medias, luego más
        List<Hueco> una = new ArrayList<Hueco>(), mas = new ArrayList<Hueco>();
        List<List<Hueco>> colas = new ArrayList<List<Hueco>>();
        for (int i = 0; i < 4; i++) {
            List<Hueco> l = nuevas.get(i);
            if (l.isEmpty()) continue;
            Collections.sort(l, PUNTOS);
            Integer v = vueltas.get(CATEGORIAS[i]);
            Collections.rotate(l, -(v == null ? 0 : v) % l.size());
            for (Hueco h : l) h.propuesta = true;
            boolean falta = medias.get(i).isEmpty();
            if (falta) una.add(l.get(0));
            colas.add(l.subList(falta ? 1 : 0, l.size()));
        }
        Collections.sort(una, PUNTOS);
        for (int j = 0; j < SITIOS; j++) for (List<Hueco> l : colas) if (j < l.size()) mas.add(l.get(j)); // alternando categorías
        meter(r, una); meter(r, resto); meter(r, mas);
        int[] puestas = new int[4];
        for (Hueco h : r) if (h.propuesta) puestas[h.cual]++;
        for (Hueco h : r) h.otra = h.propuesta && nuevas.get(h.cual).size() > puestas[h.cual];
        // Lo que no está en el móvil no puede ir en la tarjeta grande, que es para darle al play
        for (String[] f : fuera) {
            if (r.size() >= (hayGrande(r) ? SITIOS : SITIOS - 1)) break;
            Hueco h = new Hueco(); h.titulo = f[0]; h.tipo = f[1]; h.de = f[2]; h.propuesta = true;
            h.cual = f[1].equals("serie") ? 0 : f[1].equals("anime") ? 1 : f[1].equals("peli") ? 2 : 3;
            r.add(h);
        }
        return r;
    }

    static boolean hayGrande(List<Hueco> l) { return !l.isEmpty() && l.get(0).titulo == null; }
    private static void meter(List<Hueco> r, List<Hueco> l) { for (Hueco h : l) if (r.size() < SITIOS) r.add(h); }

    private static final Comparator<Hueco> RECIENTE = new Comparator<Hueco>() { @Override public int compare(Hueco a, Hueco b) { return Long.compare(b.ultima(), a.ultima()); } };
    private static final Comparator<Hueco> PUNTOS = new Comparator<Hueco>() { @Override public int compare(Hueco a, Hueco b) { return Double.compare(b.obra == null ? 0 : b.obra.puntos, a.obra == null ? 0 : a.obra.puntos); } };
}
