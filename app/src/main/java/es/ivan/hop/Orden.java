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
}
