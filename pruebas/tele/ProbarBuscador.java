package es.ivan.hop;
import java.net.*;
import java.util.*;
public final class ProbarBuscador {
    static void bien(boolean b, String q) { System.out.println((b ? "bien " : "FALLA ") + q); }
    static ServerSocket en(String ip, int p, final String resp) throws Exception {
        final ServerSocket s = new ServerSocket(p, 5, InetAddress.getByName(ip));
        Thread t = new Thread() { public void run() { try { while (true) { Socket c = s.accept(); if (resp != null) { c.getInputStream().read(new byte[999]); c.getOutputStream().write(("HTTP/1.1 200 OK\r\n\r\n" + resp).getBytes("UTF-8")); } c.close(); } } catch (Exception e) { } } }; t.setDaemon(true); t.start(); return s;
    }
    public static void main(String[] a) throws Exception {
        List<String> l = Buscador.vecinas(InetAddress.getByName("192.168.1.37").getAddress(), 24);
        bien(l.size() == 253 && l.get(0).equals("192.168.1.1") && l.get(252).equals("192.168.1.254") && !l.contains("192.168.1.37"), "vecinas");
        bien(Buscador.vecinas(InetAddress.getByName("192.168.5.2").getAddress(), 22).size() == 1021 && Buscador.vecinas(InetAddress.getByName("10.200.3.4").getAddress(), 8).get(0).equals("10.200.3.1"), "redes grandes");
        en("127.0.0.5", 8009, null); en("127.0.0.5", 8008, "{\"name\":\"Tele del salón\",\"device_info\":{\"capabilities\":{\"display_supported\":true}}}");
        en("127.0.0.6", 8009, null); en("127.0.0.6", 8008, "{\"name\":\"Altavoz\",\"device_info\":{\"capabilities\":{\"display_supported\":false}}}"); en("127.0.0.7", 8009, null);
        final Map<String, String> r = Collections.synchronizedMap(new TreeMap<String, String>());
        Buscador.Ata n = new Buscador.Ata() { public void ata(Socket s) { } public void ata(DatagramSocket s) { } };
        Buscador b = new Buscador(n, new Buscador.Halla() { public void tele(InetAddress ip, String q) { r.put(ip.getHostAddress(), q); } });
        long t = System.currentTimeMillis(); b.mirar(Buscador.vecinas(new byte[] { 127, 0, 0, 1 }, 24));
        bien(r.toString().equals("{127.0.0.5=Tele del salón, 127.0.0.7=Tele 127.0.0.7}"), "encuentra: " + r + " en " + (System.currentTimeMillis() - t) + " ms");
        System.out.println(b.cuenta());
        Buscador v = new Buscador(new Buscador.Ata() { public void ata(Socket s) throws java.io.IOException { throw new SocketException("Binding failed: EPERM (Operation not permitted)"); } public void ata(DatagramSocket s) { } }, null);
        v.mirar(Arrays.asList("127.0.0.8", "127.0.0.9")); bien(v.cuenta().startsWith("Android no deja"), "permiso");
        System.exit(0);
    }
}
