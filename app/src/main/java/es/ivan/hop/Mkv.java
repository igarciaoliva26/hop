package es.ivan.hop;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Lo que Android no cuenta de un .mkv: en qué idioma y formato va cada pista, y los subtítulos de texto que lleva dentro. */
final class Mkv {
    static final class Pista {
        int numero, tipo, compresion = -1; // tipo: 1 vídeo, 2 audio, 17 subtítulos
        String formato = "", idioma = "eng", nombre = "";
        boolean forzados;
        byte[] quitado = {};
        final List<Srt.Frase> frases = new ArrayList<Srt.Frase>();
        boolean deTexto() { return tipo == 17 && (formato.startsWith("S_TEXT/UTF8") || formato.startsWith("S_TEXT/ASS") || formato.startsWith("S_TEXT/SSA") || formato.equals("S_ASS") || formato.equals("S_SSA")); }
        boolean espanol() { return idioma.toLowerCase(java.util.Locale.ROOT).matches("(es|spa|esp)([-_].*)?") || idioma.matches("eng|und|") && (" " + Nombres.normal(nombre) + " ").matches(".* (espanol|spanish|castellano|latino) .*"); }
        int region() { return Nombres.region(nombre + " " + idioma); }
        /** Solo los carteles. Muchos no lo marcan y lo dicen en el nombre. */
        boolean carteles() { return forzados || Nombres.carteles(nombre); }
    }

    final List<Pista> pistas = new ArrayList<Pista>();
    private final FileChannel canal;
    private final ByteBuffer b = ByteBuffer.allocate(1 << 17);
    private int antes;
    private long base, pos, fin, escala = 1000000, datos;

    static boolean es(FileChannel c) throws IOException {
        ByteBuffer x = ByteBuffer.allocate(4);
        while (x.hasRemaining()) if (c.read(x, x.position()) <= 0) return false;
        return x.getInt(0) == 0x1A45DFA3;
    }

    Mkv(FileChannel c) throws IOException {
        canal = c;
        fin = c.size();
        b.limit(0);
        Pista p = null;
        while (pos < fin) {
            long id = id(), n = tam(), aqui = pos;
            if (id == 0x18538067L || id == 0x1654AE6BL || id == 0x1549A966L || id == 0x6D80 || id == 0x6240 || id == 0x5034) continue; // se entra
            if (id == 0x1F43B675L) { datos = aqui; break; } // empiezan los datos
            if (n < 0) throw new IOException("no entiendo este .mkv");
            if (id == 0xAE) { pistas.add(p = new Pista()); continue; }
            if (id == 0x2AD7B1L) escala = numero(n);
            else if (p != null) {
                if (id == 0xD7) p.numero = (int) numero(n);
                else if (id == 0x83) p.tipo = (int) numero(n);
                else if (id == 0x86) p.formato = texto(n);
                else if (id == 0x22B59CL || id == 0x22B59DL) p.idioma = texto(n);
                else if (id == 0x536E) p.nombre = texto(n);
                else if (id == 0x55AA) p.forzados = numero(n) == 1;
                else if (id == 0x4254) p.compresion = (int) numero(n);
                else if (id == 0x5033 && p.compresion < 0) p.compresion = 0;
                else if (id == 0x4255) p.quitado = bytes(n);
            }
            pos = aqui + n;
        }
    }

    /** Recorre todo el archivo saltándose imagen y sonido. Tarda unos segundos en uno grande, así que se hace aparte. */
    void frases() throws IOException { recorrer(null, 0); }

    /** Solo unos trozos repartidos por el vídeo, de un minuto cada uno, hasta que se acabe el tiempo. Apunta en m qué parte se ha mirado. */
    void trozos(Sincro.Muestra m, int cuantos, long hasta) throws IOException {
        for (Pista p : pistas) p.frases.clear();
        for (int i = 0; i < cuantos && System.currentTimeMillis() < hasta; i++) {
            // Desordenados, para que si no da tiempo a todos queden repartidos
            pos = datos + (fin - datos) / cuantos * ((i * 5 + 2) % cuantos) + (fin - datos) / cuantos / 3;
            if (alGrupo()) recorrer(m, hasta);
        }
    }

    /** Busca dónde empieza el siguiente grupo de datos desde un punto cualquiera del archivo. */
    private boolean alGrupo() throws IOException {
        ByteBuffer x = ByteBuffer.allocate(1 << 20);
        for (long de = pos; de < fin && de < pos + (64L << 20); de += x.limit() - 12) {
            x.clear();
            int n = canal.read(x, de);
            if (n < 16) return false;
            x.limit(n);
            for (int i = 0; i + 12 < n; i++) if (x.get(i) == 0x1F && x.getInt(i) == 0x1F43B675) {
                int t = Integer.numberOfLeadingZeros(x.get(i + 4) & 0xff) - 24, h = i + 5 + t;
                if (t > 7 || h >= n || !"E7 BF EC AB A7".contains(String.format("%02X", x.get(h) & 0xff))) continue; // eran datos que se parecían
                pos = de + i;
                return true;
            }
        }
        return false;
    }

    private void recorrer(Sincro.Muestra m, long hasta) throws IOException {
        java.util.Map<Integer, Pista> t = new java.util.HashMap<Integer, Pista>();
        for (Pista p : pistas) if (p.deTexto()) { t.put(p.numero, p); if (m == null) p.frases.clear(); }
        if (t.isEmpty() || datos == 0) return;
        if (m == null) pos = datos;
        long grupo = 0, primero = -1;
        Srt.Frase ultima = null;
        while (pos < fin) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("parado");
            long id, n;
            try { id = id(); n = tam(); } catch (IOException e) { break; } // archivo a medio copiar: vale lo leído
            long aqui = pos;
            if (id == 0x1F43B675L) continue;
            if (id == 0xA0) { ultima = null; continue; }
            if (n < 0 || aqui + n > fin) break;
            if (id == 0xE7) {
                grupo = numero(n);
                long ms = grupo * escala / 1000000;
                if (primero < 0) primero = ms;
                if (m != null && (ms - primero > 60000 || System.currentTimeMillis() > hasta)) { m.meter(primero, new boolean[(int) ((ms - primero) / 10)]); break; }
            }
            else if (id == 0x9B) { if (ultima != null) ultima.a = ultima.de + numero(n) * escala / 1000000; }
            else if ((id == 0xA3 || id == 0xA1) && n > 4) {
                Pista p = t.get((int) tam());
                if (p != null) {
                    short r = (short) (uno() << 8 | uno());
                    uno();
                    byte[] d = abrir(p, bytes(aqui + n - pos));
                    String s = new String(d, "UTF-8");
                    if (p.formato.contains("ASS") || p.formato.contains("SSA")) { String[] c = s.split(",", 9); s = c.length < 9 ? "" : Srt.limpioAss(c[8]); } else s = Srt.limpio(s.replace("\r", ""));
                    long de = (grupo + r) * escala / 1000000;
                    ultima = new Srt.Frase(de, de + 3000, s);
                    if (s.length() > 0) p.frases.add(ultima);
                }
            }
            pos = aqui + n;
        }
        for (Pista p : t.values()) Srt.ordenar(p.frases);
    }

    private static byte[] abrir(Pista p, byte[] d) throws IOException {
        if (p.compresion == 3) { byte[] r = new byte[p.quitado.length + d.length]; System.arraycopy(p.quitado, 0, r, 0, p.quitado.length); System.arraycopy(d, 0, r, p.quitado.length, d.length); return r; }
        if (p.compresion != 0) return d;
        Inflater i = new Inflater();
        try {
            i.setInput(d);
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] x = new byte[4096];
            while (!i.finished()) { int n = i.inflate(x); if (n == 0) break; o.write(x, 0, n); }
            return o.toByteArray();
        } catch (DataFormatException e) { return new byte[0]; }
        finally { i.end(); }
    }

    private int uno() throws IOException {
        if (pos < base || pos >= base + b.limit()) {
            b.clear();
            if (pos != base + antes) b.limit(16384); // tras un salto, lo justo para ver qué viene
            base = pos;
            int n = canal.read(b, pos);
            b.limit(antes = Math.max(0, n));
            if (n <= 0) throw new IOException("archivo cortado");
        }
        return b.get((int) (pos++ - base)) & 0xff;
    }

    private long id() throws IOException {
        int x = uno(), n = Integer.numberOfLeadingZeros(x) - 24;
        if (n > 3) throw new IOException("no entiendo este .mkv");
        long r = x;
        for (int i = 0; i < n; i++) r = r << 8 | uno();
        return r;
    }

    /** -1 si el tamaño no se sabe (grabaciones en directo). */
    private long tam() throws IOException {
        int x = uno(), n = Integer.numberOfLeadingZeros(x) - 24;
        if (n > 7) throw new IOException("no entiendo este .mkv");
        long r = x & (0x7f >> n), todo = 0x7f >> n;
        for (int i = 0; i < n; i++) { r = r << 8 | uno(); todo = todo << 8 | 0xff; }
        return r == todo ? -1 : r;
    }

    private long numero(long n) throws IOException { long r = 0; for (int i = 0; i < n; i++) r = r << 8 | uno(); return r; }
    private byte[] bytes(long n) throws IOException { if (n > 1 << 20) throw new IOException("no entiendo este .mkv"); byte[] r = new byte[(int) n]; for (int i = 0; i < n; i++) r[i] = (byte) uno(); return r; }
    private String texto(long n) throws IOException { return new String(bytes(n), "UTF-8").replace("\0", ""); }
}
