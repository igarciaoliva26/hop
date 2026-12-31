package es.ivan.hop;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Busca teles llamando una a una a las direcciones de la red de casa, por si el aviso que usa Android no llega: hay móviles y routers que lo filtran.
 * Solo prueba la puerta de Google Cast. No sabe nada de Android, para poder probarlo en el PC.
 */
final class Buscador {
    static final int PUERTO = 8009, DATOS = 8008;
    interface Halla { void tele(InetAddress ip, String nombre); }
    /** Ata cada conexión al wifi, aunque haya una VPN puesta. */
    interface Ata { void ata(Socket s) throws IOException; void ata(DatagramSocket s) throws IOException; }

    private final Ata ata;
    private final Halla halla;
    volatile boolean parado;
    private int miradas, contestan, vetadas, teles, otras;
    private final Set<String> sinCast = new TreeSet<String>();

    Buscador(Ata a, Halla h) { ata = a; halla = h; }

    /** Las direcciones de la red, sin la propia. En redes enormes, solo las que se parecen a la del móvil. */
    static List<String> vecinas(byte[] yo, int prefijo) {
        List<String> r = new ArrayList<String>();
        int p = prefijo < 22 || prefijo > 30 ? 24 : prefijo, n = 1 << 32 - p, m = (yo[0] & 255) << 24 | (yo[1] & 255) << 16 | (yo[2] & 255) << 8 | yo[3] & 255, base = m & -n;
        for (int i = 1; i < n - 1; i++) { int x = base + i; if (x != m) r.add((x >>> 24) + "." + (x >>> 16 & 255) + "." + (x >>> 8 & 255) + "." + (x & 255)); }
        return r;
    }

    /** Tarda unos segundos. */
    void mirar(List<String> l) {
        ExecutorService e = Executors.newFixedThreadPool(80);
        miradas = l.size();
        e.execute(new Runnable() { @Override public void run() { preguntar(); } });
        for (final String d : l) e.execute(new Runnable() { @Override public void run() { if (!parado) una(d); } });
        e.shutdown();
        try { e.awaitTermination(25, TimeUnit.SECONDS); } catch (InterruptedException x) { parado = true; }
    }

    private void una(String d) {
        try {
            InetAddress ip = InetAddress.getByName(d);
            Socket s = new Socket();
            try { ata.ata(s); s.connect(new InetSocketAddress(ip, PUERTO), 1500); } finally { s.close(); }
            String[] n = datos(ip);
            synchronized (this) { contestan++; if (n[1].equals("no")) { otras++; return; } teles++; }
            halla.tele(ip, n[0].length() > 0 ? n[0] : "Tele " + d);
        } catch (SocketTimeoutException e) { /* no hay nadie ahí */ }
        catch (IOException e) {
            String m = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT);
            synchronized (this) { if (m.contains("refused")) contestan++; else if (m.contains("eperm") || m.contains("eacces") || m.contains("not permitted") || m.contains("denied")) vetadas++; }
        }
    }

    /** {nombre, "no" si es un altavoz} */
    private String[] datos(InetAddress ip) {
        String[] r = { "", "" };
        try {
            JSONObject o = new JSONObject(pedir(ip, DATOS, "/setup/eureka_info?params=name,device_info"));
            r[0] = o.optString("name");
            JSONObject c = o.optJSONObject("device_info") == null ? null : o.optJSONObject("device_info").optJSONObject("capabilities");
            if (c != null && c.has("display_supported") && !c.optBoolean("display_supported")) r[1] = "no";
        } catch (IOException e) { /* no lo cuenta: vale la dirección */ }
        catch (JSONException e) { /* igual */ }
        return r;
    }

    private String pedir(InetAddress ip, int puerto, String que) throws IOException {
        Socket s = new Socket();
        try {
            ata.ata(s);
            s.connect(new InetSocketAddress(ip, puerto), 2000); s.setSoTimeout(3000);
            s.getOutputStream().write(("GET " + que + " HTTP/1.0\r\nHost: " + ip.getHostAddress() + "\r\n\r\n").getBytes("UTF-8"));
            InputStream i = s.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            try { for (int n; (n = i.read(b)) > 0 && o.size() < 200000; ) o.write(b, 0, n); } catch (SocketTimeoutException e) { /* no cierra: vale lo que haya llegado */ }
            String t = o.toString("UTF-8");
            int p = t.indexOf("\r\n\r\n");
            return p < 0 ? "" : t.substring(p + 4);
        } finally { s.close(); }
    }

    /** Las que enseñan el icono en YouTube sin llevar Google Cast. Solo para poder explicar por qué no salen. */
    private void preguntar() {
        try {
            DatagramSocket s = new DatagramSocket();
            try {
                ata.ata(s); s.setSoTimeout(3000);
                for (String t : new String[] { "urn:dial-multiscreen-org:service:dial:1", "urn:schemas-upnp-org:device:MediaRenderer:1" }) {
                    byte[] b = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: " + t + "\r\n\r\n").getBytes("UTF-8");
                    s.send(new DatagramPacket(b, b.length, InetAddress.getByName("239.255.255.250"), 1900));
                }
                Set<String> ya = new TreeSet<String>();
                byte[] b = new byte[2048];
                for (int i = 0; i < 30 && !parado; i++) {
                    DatagramPacket p = new DatagramPacket(b, b.length);
                    s.receive(p);
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?im)^location: *(http://\\S+)").matcher(new String(b, 0, p.getLength(), "UTF-8"));
                    if (!m.find() || !ya.add(m.group(1))) continue;
                    try {
                        URI u = new URI(m.group(1));
                        String x = pedir(p.getAddress(), u.getPort() < 0 ? 80 : u.getPort(), u.getRawPath());
                        java.util.regex.Matcher n = java.util.regex.Pattern.compile("(?is)<friendlyName>(.*?)</friendlyName>").matcher(x);
                        if (n.find()) synchronized (this) { sinCast.add(n.group(1).trim()); }
                    } catch (Exception e) { /* una que no contesta bien */ }
                }
            } finally { s.close(); }
        } catch (IOException e) { /* ya no contesta nadie más */ }
    }

    /** Por qué no ha salido ninguna. */
    synchronized String cuenta() {
        if (vetadas > miradas / 2) return "Android no deja a Hop mirar la red de casa. Mira en los ajustes del móvil, en Aplicaciones, Hop, si tiene quitado algún permiso de red.";
        String s = "He llamado a " + miradas + " direcciones de tu wifi. ";
        if (contestan == 0) s += "No ha contestado ningún aparato: puede que el router no deje que se vean entre ellos";
        else s += "Contestan " + contestan + (otras > 0 ? ", " + otras + " de ellos altavoces," : "") + " y ninguno es una tele con Google Cast";
        if (!sinCast.isEmpty()) s += ". Sí veo " + sinCast.toString().replaceAll("^\\[|\\]$", "") + ", que usa otro sistema";
        return s + ".";
    }
}
