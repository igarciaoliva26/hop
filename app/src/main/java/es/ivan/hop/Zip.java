package es.ivan.hop;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Lee un .zip, .cbz o .epub sin copiarlo entero. Android da el archivo ya abierto, no su ruta, y java.util.zip.ZipFile
 * necesita la ruta. Se lee siempre por posición, así que varias páginas pueden pedirse a la vez.
 */
final class Zip implements Closeable {
    private static final int MAXIMO = 80 << 20; // ninguna página ni capítulo pesa tanto: un archivo así está mal

    static final class Entrada { String nombre; int metodo; long comprimido, tam, sitio; }

    final Map<String, Entrada> entradas = new LinkedHashMap<String, Entrada>();
    private final FileChannel canal;

    Zip(FileChannel c) throws IOException {
        canal = c;
        long total = c.size();
        int cola = (int) Math.min(total, 65557);
        if (cola < 22) throw new IOException("el archivo está vacío o cortado");
        ByteBuffer b = trozo(total - cola, cola);
        int i = cola - 22;
        while (i >= 0 && b.getInt(i) != 0x06054b50) i--;
        if (i < 0) throw new IOException("no es un .zip o está cortado");
        long n = b.getShort(i + 10) & 0xffff, largo = b.getInt(i + 12) & 0xffffffffL, desde = b.getInt(i + 16) & 0xffffffffL;
        if (desde + largo > total || largo > MAXIMO) throw new IOException("el índice del .zip está dañado");
        b = trozo(desde, (int) largo);
        int p = 0;
        for (long k = 0; k < n; k++) {
            if (p + 46 > largo || b.getInt(p) != 0x02014b50) throw new IOException("el índice del .zip está dañado");
            Entrada e = new Entrada();
            int marcas = b.getShort(p + 8), nom = b.getShort(p + 28) & 0xffff, ext = b.getShort(p + 30) & 0xffff, com = b.getShort(p + 32) & 0xffff;
            e.metodo = b.getShort(p + 10) & 0xffff;
            e.comprimido = b.getInt(p + 20) & 0xffffffffL;
            e.tam = b.getInt(p + 24) & 0xffffffffL;
            e.sitio = b.getInt(p + 42) & 0xffffffffL;
            if (p + 46 + nom > largo) throw new IOException("el índice del .zip está dañado");
            e.nombre = new String(b.array(), p + 46, nom, Charset.forName("UTF-8"));
            if ((marcas & 1) == 0 && !e.nombre.endsWith("/")) entradas.put(e.nombre, e); // las cifradas no se pueden leer
            p += 46 + nom + ext + com;
        }
    }

    byte[] leer(String nombre) throws IOException {
        Entrada e = entradas.get(nombre);
        if (e == null) throw new IOException("falta " + nombre);
        if (e.tam > MAXIMO || e.comprimido > MAXIMO) throw new IOException(nombre + " es demasiado grande");
        ByteBuffer c = trozo(e.sitio, 30);
        if (c.getInt(0) != 0x04034b50) throw new IOException("archivo dañado");
        byte[] d = trozo(e.sitio + 30 + (c.getShort(26) & 0xffff) + (c.getShort(28) & 0xffff), (int) e.comprimido).array();
        if (e.metodo == 0) return d;
        if (e.metodo != 8) throw new IOException("compresión que no conozco");
        Inflater i = new Inflater(true);
        try {
            i.setInput(d);
            byte[] r = new byte[(int) e.tam];
            int n = 0;
            while (n < r.length) {
                int x = i.inflate(r, n, r.length - n);
                if (x == 0 && (i.finished() || i.needsInput() || i.needsDictionary())) throw new IOException("archivo dañado");
                n += x;
            }
            return r;
        } catch (DataFormatException x) { throw new IOException("archivo dañado"); }
        finally { i.end(); }
    }

    private ByteBuffer trozo(long desde, int n) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
        while (b.hasRemaining()) { int x = canal.read(b, desde + b.position()); if (x <= 0) throw new IOException("archivo cortado"); }
        return b;
    }

    @Override public void close() throws IOException { canal.close(); }

    static byte[] todo(InputStream e) throws IOException {
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = e.read(b)) > 0) s.write(b, 0, n);
        return s.toByteArray();
    }
}
