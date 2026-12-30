package es.ivan.hop;

import java.util.Map;

/** A dónde va cada archivo de la carpeta de entrada. Sin nada de Android para poder probarlo en el PC. */
final class Orden {
    private Orden() { }

    static final class Destino { String k, titulo, etiqueta, carpeta; }

    /** ruta: desde la carpeta de entrada, con sus subcarpetas. tuyos: el tipo de cada serie que ya tienes, por grupo. obliga: la categoría que has elegido tú, o null. */
    static Destino de(String ruta, Map<String, String> tuyos, String obliga) {
        String nombre = ruta.substring(ruta.lastIndexOf('/') + 1), n = nombre.toLowerCase(java.util.Locale.ROOT);
        Destino d = new Destino();
        if (n.endsWith(".epub")) { d.k = "libro"; d.titulo = nombre.replaceFirst("\\.[^.]+$", ""); d.etiqueta = "Libro"; d.carpeta = ""; return d; }
        if (Comic.es(nombre)) {
            Comic.Parte p = Comic.parte(nombre);
            String[] c = ruta.split("/");
            d.k = "manga"; d.titulo = p.titulo.length() > 0 ? p.titulo : c.length > 1 ? Comic.parte(c[c.length - 2] + ".cbz").titulo : "Sin nombre"; d.etiqueta = p.nombre;
            d.carpeta = limpia(d.titulo);
            return d;
        }
        if (!Nombres.esVideo(nombre)) return null;
        Ficha f = Nombres.leer("/" + ruta, Ficha.PELI.equals(obliga));
        d.titulo = f.titulo;
        if (!f.episodio()) { d.k = Ficha.PELI; d.etiqueta = f.anio > 0 ? String.valueOf(f.anio) : "Peli"; d.carpeta = limpia(f.titulo + (f.anio > 0 ? " (" + f.anio + ")" : "")); return d; }
        String ya = tuyos.get(f.grupo());
        d.k = obliga != null ? obliga : ya != null ? ya : f.tipo;
        d.etiqueta = f.etiqueta();
        d.carpeta = limpia(f.titulo);
        // Si el nombre solo no basta para saber qué capítulo es, se conserva la carpeta de la temporada
        Ficha s = Nombres.leer("/" + d.carpeta + "/" + nombre);
        if (!s.clave().equals(f.clave())) d.carpeta += "/Temporada " + f.temporada;
        return d;
    }

    static String limpia(String s) { return s.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", " ").replaceAll("\\s+", " ").replaceAll("^[. ]+|[. ]+$", ""); }

    /** De qué peli es cada subtítulo suelto (null, uno que ya se sabe): lo que más se parece y, si al final queda uno de cada, ese. pelis: {clave, nombre, ruta}. Si hay duda, null. */
    static String[] emparejar(java.util.List<String> subs, java.util.List<String[]> pelis) {
        String[] r = new String[subs.size()];
        java.util.Set<String> dadas = new java.util.HashSet<String>(), dudas = new java.util.HashSet<String>();
        while (true) {
            int quien = -1, mejor = 0; String cual = null; boolean empate = false;
            for (int i = 0; i < r.length; i++) if (subs.get(i) != null && r[i] == null && !dudas.contains(String.valueOf(i))) for (String[] p : pelis) if (!dadas.contains(p[0])) {
                int n = Nombres.encaja(p[2], subs.get(i), false, false) * 10 + Nombres.parecido(p[2], subs.get(i));
                if (n > mejor) { mejor = n; quien = i; cual = p[0]; empate = false; } else if (n == mejor && n > 0 && i == quien) empate = true;
            }
            if (quien < 0) break;
            if (empate) { dudas.add(String.valueOf(quien)); continue; }
            r[quien] = cual; dadas.add(cual);
        }
        int solo = -1, sin = 0, libres = 0; String libre = null;
        for (int i = 0; i < r.length; i++) if (subs.get(i) != null && r[i] == null) { solo = i; sin++; }
        for (String[] p : pelis) if (!dadas.contains(p[0])) { libre = p[0]; libres++; }
        if (sin == 1 && libres == 1) r[solo] = libre;
        return r;
    }
}
