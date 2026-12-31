package es.ivan.hop;
import java.net.InetAddress;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import org.json.JSONObject;
/** Conecta con la tele de mentira y le hace todo lo que hace Hop. */
public final class ProbarTele {
    public static void main(final String[] a) throws Exception {
        final Object[] r = new Object[1];
        final Cast c = new Cast(new Cast.Oye() {
            public void abierto() { synchronized (r) { r[0] = 1; r.notifyAll(); } }
            public void estado(JSONObject m) { System.out.println("HOP estado " + m.optString("playerState") + " " + Math.round(m.optDouble("currentTime"))); }
            public void noPuede(String m) { System.out.println("HOP no puede " + m); }
            public void cerrado(String m) { System.out.println("HOP cerrado " + m); }
        });
        InetAddress yo = c.conectar(new java.net.Socket(), InetAddress.getByName("127.0.0.1"), Integer.parseInt(a[0]));
        synchronized (r) { while (r[0] == null) r.wait(5000); }
        final Path f = Paths.get(a[1]);
        Emisor e = new Emisor(yo, new Emisor.Fuente() { public FileChannel abrir() throws java.io.IOException { return FileChannel.open(f); } }, "video/x-matroska");
        List<Srt.Frase> l = Srt.mover(Arrays.asList(new Srt.Frase(1000, 3000, "<i>Hola</i> & <b>\n\nadiós ñ"), new Srt.Frase(-9000, -8000, "fuera"), new Srt.Frase(3600000, 3601500, "una hora")), 1, 500);
        JSONObject m = Cast.media(e.urlVideo(), "video/x-matroska", "Título ñ", e.urlTexto(Srt.vtt(l).getBytes("UTF-8")), Cast.estilo(false));
        c.cargar(m, 61.5, true, true); Thread.sleep(1500);
        System.out.println("HOP volumen " + c.volumen);
        c.orden("PAUSE"); c.ir(120); c.orden("PLAY"); c.estilo(Cast.estilo(true)); c.volumen(.7f); Thread.sleep(5000);
        c.cargar(Cast.media(e.urlVideo(), "video/x-matroska", "Otro", null, null), 5, false, false); Thread.sleep(1500);
        c.orden("PLAY"); Thread.sleep(500);
        c.cerrar(); e.close(); Thread.sleep(500);
        System.out.println("HOP pedido " + (e.pedido > 0));
    }
}
