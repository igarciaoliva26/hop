package es.ivan.hop;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Una frase tuya convertida en filtros. Ahora la leen reglas fijas.
 * La IA local rellenará estos mismos campos, así que el resto de la app no cambiará al añadirla.
 */
final class Peticion {
    String tipo;            // null: cualquiera
    int maxMinutos;         // 0: sin límite
    boolean nuevo, empezado;
    String texto = "";      // palabras del título

    private static final Pattern HORAS = Pattern.compile("(?:(\\d+(?:[.,]\\d+)?|una|dos|tres|media) )?\\bhoras?\\b(?: y (media))?");
    private static final Pattern MINUTOS = Pattern.compile("(\\d{1,3}) ?(?:minutos|minuto|mins|min)\\b");

    static Peticion leer(String frase, List<Ficha> todas) {
        Peticion p = new Peticion();
        String s = " " + frase.toLowerCase(java.util.Locale.ROOT).replace(",", ".") + " ";
        Matcher h = HORAS.matcher(s);
        if (h.find()) {
            String n = h.group(1);
            double v = n == null || n.equals("una") ? 1 : n.equals("dos") ? 2 : n.equals("tres") ? 3 : n.equals("media") ? 0.5 : Double.parseDouble(n);
            p.maxMinutos = (int) Math.round(v * 60) + (h.group(2) != null ? 30 : 0);
        } else {
            Matcher m = MINUTOS.matcher(s);
            if (m.find()) p.maxMinutos = Integer.parseInt(m.group(1));
        }
        String n = " " + Nombres.normal(s) + " ";
        if (n.matches(".* (anime|animes) .*")) p.tipo = Ficha.ANIME;
        else if (n.matches(".* (peli|pelis|pelicula|peliculas) .*")) p.tipo = Ficha.PELI;
        else if (n.matches(".* (serie|series) .*")) p.tipo = Ficha.SERIE;
        else if (n.matches(".* youtube .*")) p.tipo = Ficha.YOUTUBE;
        if (p.maxMinutos == 0 && n.matches(".* (corto|corta|cortito|rapido|poco tiempo) .*")) p.maxMinutos = Ficha.PELI.equals(p.tipo) ? 100 : 30;
        p.nuevo = n.matches(".* (nuevo|nueva|empezar|sin empezar|distinto|distinta) .*");
        p.empezado = !p.nuevo && n.matches(".* (seguir|sigo|continuar|a medias|terminar|acabar) .*");
        // El título que aparezca entero en la frase; si hay varios, el más largo
        for (Ficha f : todas) {
            String t = Nombres.normal(f.titulo);
            if (t.length() > p.texto.length() && n.contains(" " + t + " ")) p.texto = t;
        }
        return p;
    }

    List<Motor.Propuesta> filtrar(List<Motor.Propuesta> todas) {
        List<Motor.Propuesta> r = new ArrayList<Motor.Propuesta>();
        for (Motor.Propuesta p : todas) {
            boolean seguida = p.f.ultima > 0 || p.f.capitulo > 1;
            if (texto.length() > 0) { if (Nombres.normal(p.f.titulo).equals(texto)) r.add(p); continue; }
            if (tipo != null && !tipo.equals(p.f.tipo)) continue;
            if (maxMinutos > 0 && (p.f.duracion <= 0 || p.f.queda() > maxMinutos * 60000L)) continue;
            if (nuevo && seguida || empezado && !seguida) continue;
            r.add(p);
        }
        return r;
    }
}
