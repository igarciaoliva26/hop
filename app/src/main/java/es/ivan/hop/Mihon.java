package es.ivan.hop;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Lee las copias automáticas de Mihon (.tachibk: protobuf comprimido con gzip).
 * Solo se miran los campos que hacen falta; los que añadan versiones nuevas se saltan.
 */
final class Mihon {
    private Mihon() { }

    static final class Manga {
        String titulo = "";
        String siguiente;       // primer capítulo sin leer después del último leído
        int leidos, total;
        long ultima;
        final List<Lectura> lecturas = new ArrayList<Lectura>();
    }

    static final class Lectura {
        String url, capitulo;
        long cuando, duro;
    }

    private static final class Cap {
        String url = "", nombre = "";
        boolean leido;
        float numero;
    }

    static List<Manga> leer(InputStream crudo) throws IOException {
        byte[] b = todo(crudo);
        if (b.length > 2 && (b[0] & 0xff) == 0x1f && (b[1] & 0xff) == 0x8b) b = todo(new GZIPInputStream(new ByteArrayInputStream(b)));
        List<Manga> r = new ArrayList<Manga>();
        Campos c = new Campos(b, 0, b.length);
        while (c.sigue()) {
            if (c.campo != 1 || c.tipo != 2) continue;
            Manga m = manga(c.dentro());
            if (!m.lecturas.isEmpty()) r.add(m);
        }
        return r;
    }

    private static Manga manga(Campos c) throws IOException {
        Manga m = new Manga();
        List<Cap> caps = new ArrayList<Cap>();
        while (c.sigue()) {
            if (c.campo == 3 && c.tipo == 2) m.titulo = c.texto();
            else if (c.campo == 16 && c.tipo == 2) {
                Cap k = new Cap();
                Campos d = c.dentro();
                while (d.sigue()) {
                    if (d.campo == 1 && d.tipo == 2) k.url = d.texto();
                    else if (d.campo == 2 && d.tipo == 2) k.nombre = d.texto();
                    else if (d.campo == 4) k.leido = d.numero != 0;
                    else if (d.campo == 9 && d.tipo == 5) k.numero = Float.intBitsToFloat((int) d.numero);
                }
                caps.add(k);
            } else if (c.campo == 104 && c.tipo == 2) {
                Lectura l = new Lectura();
                Campos d = c.dentro();
                while (d.sigue()) {
                    if (d.campo == 1 && d.tipo == 2) l.url = d.texto();
                    else if (d.campo == 2) l.cuando = d.numero;
                    else if (d.campo == 3) l.duro = d.numero;
                }
                if (l.url != null && l.cuando > 0) m.lecturas.add(l);
            }
        }
        Map<String, Cap> porUrl = new HashMap<String, Cap>();
        float hasta = Float.NEGATIVE_INFINITY;
        for (Cap k : caps) {
            porUrl.put(k.url, k);
            if (k.leido) { m.leidos++; hasta = Math.max(hasta, k.numero); }
        }
        m.total = caps.size();
        Cap sig = null;
        for (Cap k : caps) if (!k.leido && k.numero >= hasta && (sig == null || k.numero < sig.numero)) sig = k;
        if (sig != null) m.siguiente = sig.nombre;
        for (Lectura l : m.lecturas) {
            Cap k = porUrl.get(l.url);
            l.capitulo = k == null ? "" : k.nombre;
            m.ultima = Math.max(m.ultima, l.cuando);
        }
        return m;
    }

    /** Recorrido mínimo de un mensaje protobuf. */
    private static final class Campos {
        final byte[] b;
        int i, fin, campo, tipo, desde, largo;
        long numero;

        Campos(byte[] b, int desde, int fin) { this.b = b; this.i = desde; this.fin = fin; }

        boolean sigue() throws IOException {
            if (i >= fin) return false;
            long k = varint();
            campo = (int) (k >>> 3);
            tipo = (int) (k & 7);
            switch (tipo) {
                case 0: numero = varint(); break;
                case 1: numero = fijo(8); break;
                case 5: numero = fijo(4); break;
                case 2:
                    long n = varint();
                    if (n < 0 || n > fin - i) throw new IOException("copia de Mihon cortada");
                    desde = i;
                    largo = (int) n;
                    i += largo;
                    break;
                default: throw new IOException("formato de Mihon desconocido");
            }
            return true;
        }

        Campos dentro() { return new Campos(b, desde, desde + largo); }
        String texto() { return new String(b, desde, largo, Charset.forName("UTF-8")); }

        private long varint() throws IOException {
            long r = 0;
            for (int s = 0; s < 70; s += 7) {
                if (i >= fin) throw new IOException("copia de Mihon cortada");
                byte x = b[i++];
                r |= (long) (x & 0x7f) << s;
                if (x >= 0) return r;
            }
            throw new IOException("formato de Mihon desconocido");
        }

        private long fijo(int n) throws IOException {
            if (fin - i < n) throw new IOException("copia de Mihon cortada");
            long r = 0;
            for (int j = 0; j < n; j++) r |= (long) (b[i++] & 0xff) << (8 * j);
            return r;
        }
    }

    static byte[] todo(InputStream e) throws IOException {
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = e.read(b)) > 0) s.write(b, 0, n);
        return s.toByteArray();
    }
}
