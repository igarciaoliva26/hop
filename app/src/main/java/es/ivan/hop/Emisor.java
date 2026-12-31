package es.ivan.hop;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.security.SecureRandom;

/**
 * Le sirve a la tele el vídeo que has elegido y sus subtítulos, y nada más. Solo escucha en la red de casa mientras lo ves,
 * y la dirección lleva una clave al azar que cambia cada vez.
 */
final class Emisor implements Closeable {
    interface Fuente { FileChannel abrir() throws IOException; }

    private final ServerSocket s;
    private final Fuente video;
    private final String clave, tipo;
    private volatile byte[] texto = new byte[0];
    private volatile boolean cerrado;
    volatile long pedido; // cuándo pidió la tele algo por última vez; 0 si nunca

    Emisor(InetAddress aqui, Fuente video, String tipo) throws IOException {
        this.video = video; this.tipo = tipo;
        byte[] b = new byte[12];
        new SecureRandom().nextBytes(b);
        StringBuilder k = new StringBuilder();
        for (byte x : b) k.append(String.format("%02x", x));
        clave = k.toString();
        s = new ServerSocket(0, 16, aqui);
        Thread t = new Thread("emisor") { @Override public void run() { while (!cerrado) try { atender(s.accept()); } catch (IOException e) { if (!cerrado) cerrar(); } } };
        t.setDaemon(true); t.start();
    }

    private String base() { String h = s.getInetAddress().getHostAddress(); int z = h.indexOf('%'); if (z > 0) h = h.substring(0, z); return "http://" + (h.indexOf(':') >= 0 ? "[" + h + "]" : h) + ":" + s.getLocalPort() + "/" + clave + "/"; }
    String urlVideo() { return base() + "video"; }
    /** Los subtítulos cambian de dirección cada vez, para que la tele no use los de antes. */
    String urlTexto(byte[] vtt) { texto = vtt; return base() + "texto" + System.nanoTime() + ".vtt"; }

    private void cerrar() { close(); }
    @Override public void close() { cerrado = true; try { s.close(); } catch (IOException e) { /* ya estaba */ } }

    private void atender(final Socket c) {
        Thread t = new Thread("emisor-1") { @Override public void run() {
            try { c.setSoTimeout(30000); c.setTcpNoDelay(true); InputStream i = new BufferedInputStream(c.getInputStream()); while (!cerrado && uno(i, c.getOutputStream())) { } }
            catch (IOException e) { /* la tele corta y vuelve a pedir desde otro sitio: es lo normal */ }
            finally { try { c.close(); } catch (IOException e) { /* ya estaba */ } }
        } };
        t.setDaemon(true); t.start();
    }

    private static String linea(InputStream i) throws IOException {
        StringBuilder r = new StringBuilder();
        for (int x; (x = i.read()) >= 0; ) { if (x == '\n') return r.toString().trim(); r.append((char) x); if (r.length() > 8000) throw new IOException("demasiado largo"); }
        return null;
    }

    private boolean uno(InputStream i, OutputStream o) throws IOException {
        String l = linea(i), rango = null, h;
        if (l == null) return false;
        while ((h = linea(i)) != null && h.length() > 0) if (h.toLowerCase(java.util.Locale.ROOT).startsWith("range:")) rango = h.substring(6).trim();
        String[] p = l.split(" ");
        if (p.length < 2) return false;
        boolean cuerpo = p[0].equals("GET");
        String que = p[1].startsWith("/" + clave + "/") ? p[1].substring(clave.length() + 2) : "";
        if (p[0].equals("OPTIONS")) { cabecera(o, "204 No Content", "text/plain", 0, null); return true; }
        if (!cuerpo && !p[0].equals("HEAD") || que.length() == 0) { cabecera(o, "404 Not Found", "text/plain", 0, null); return true; }
        pedido = System.currentTimeMillis();
        if (que.startsWith("texto")) { byte[] b = texto; cabecera(o, "200 OK", "text/vtt; charset=utf-8", b.length, null); if (cuerpo) { o.write(b); o.flush(); } return true; }
        if (!que.equals("video")) { cabecera(o, "404 Not Found", "text/plain", 0, null); return true; }
        FileChannel f = video.abrir();
        try {
            long n = f.size(), de = 0, a = n - 1;
            boolean parte = rango != null && rango.matches("bytes=(\\d+-\\d*|-\\d+)");
            if (parte) {
                String[] r = rango.substring(6).split("-", 2);
                if (r[0].length() == 0) de = Math.max(0, n - Long.parseLong(r[1])); else { de = Long.parseLong(r[0]); if (r[1].length() > 0) a = Math.min(a, Long.parseLong(r[1])); }
                if (de >= n || de > a) { cabecera(o, "416 Range Not Satisfiable", tipo, 0, "bytes */" + n); return true; }
            }
            cabecera(o, parte ? "206 Partial Content" : "200 OK", tipo, a - de + 1, parte ? "bytes " + de + "-" + a + "/" + n : null);
            if (!cuerpo) return true;
            ByteBuffer b = ByteBuffer.allocate(256 * 1024);
            for (long x = de; x <= a && !cerrado; ) {
                b.clear(); b.limit((int) Math.min(b.capacity(), a - x + 1));
                int k = f.read(b, x);
                if (k <= 0) throw new IOException("se acabó antes");
                o.write(b.array(), 0, k); x += k; pedido = System.currentTimeMillis();
            }
            o.flush();
            return true;
        } finally { f.close(); }
    }

    private static void cabecera(OutputStream o, String estado, String tipo, long largo, String rango) throws IOException {
        o.write(("HTTP/1.1 " + estado + "\r\nContent-Type: " + tipo + "\r\nContent-Length: " + largo + "\r\nAccept-Ranges: bytes\r\n" + (rango == null ? "" : "Content-Range: " + rango + "\r\n")
            + "Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\nAccess-Control-Allow-Headers: *, Range, Content-Type, Accept-Encoding\r\nAccess-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\nCache-Control: no-store\r\n\r\n").getBytes("UTF-8"));
        o.flush();
    }
}
