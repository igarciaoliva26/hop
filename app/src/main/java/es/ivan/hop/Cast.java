package es.ivan.hop;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Habla con una tele que tenga Google Cast, sin nada de Google en el móvil: mensajes JSON metidos en un protobuf muy simple sobre TLS.
 * Usa el reproductor que ya trae la tele. No sabe nada de Android, para poder probarlo en el PC.
 */
final class Cast {
    interface Oye {
        /** El reproductor de la tele está abierto: ya se le puede mandar algo. */
        void abierto();
        void estado(JSONObject media);
        void noPuede(String motivo);
        void cerrado(String motivo);
    }

    private static final String CON = "urn:x-cast:com.google.cast.tp.connection", LATIDO = "urn:x-cast:com.google.cast.tp.heartbeat",
        TELE = "urn:x-cast:com.google.cast.receiver", MEDIA = "urn:x-cast:com.google.cast.media", REPRODUCTOR = "CC1AD845";

    private final Oye oye;
    private final ExecutorService envia = Executors.newSingleThreadExecutor(); // Android no deja usar la red en el hilo de la pantalla
    private SSLSocket s;
    private OutputStream sale;
    private volatile String transporte, sesion;
    private volatile int mediaSesion = -1;
    /** El vídeo de antes puede seguir contando cosas mientras se abre el nuevo. */
    private volatile int vieja = -1;
    private volatile String nuevo = "";
    private volatile long cargado;
    private volatile boolean cerrando;
    private volatile long oido;
    /** De 0 a 1. */
    volatile float volumen = .5f;
    private int pide = 1;

    Cast(Oye o) { oye = o; }

    /** Conecta y abre el reproductor de la tele. Tarda: fuera del hilo de la pantalla. Devuelve la dirección de este móvil vista desde la tele. */
    InetAddress conectar(java.net.Socket hilo, InetAddress tele, int puerto) throws IOException {
        try {
            // Las teles llevan un certificado que se han hecho ellas: no hay contra qué comprobarlo. Solo se usa aquí, dentro de casa y con la tele que has elegido
            TrustManager todas = new X509TrustManager() {
                @Override public void checkClientTrusted(X509Certificate[] c, String a) { }
                @Override public void checkServerTrusted(X509Certificate[] c, String a) { }
                @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            };
            SSLContext x = SSLContext.getInstance("TLS");
            x.init(null, new TrustManager[] { todas }, new SecureRandom());
            hilo.connect(new InetSocketAddress(tele, puerto), 6000);
            hilo.setTcpNoDelay(true);
            s = (SSLSocket) x.getSocketFactory().createSocket(hilo, tele.getHostAddress(), puerto, true);
        } catch (GeneralSecurityException e) { throw new IOException(e.toString()); }
        s.startHandshake();
        if (cerrando) { colgar(); throw new IOException("cerrado"); }
        sale = s.getOutputStream();
        oido = System.currentTimeMillis();
        hilo("cast-lee", new Runnable() { @Override public void run() { leer(); } });
        hilo("cast-late", new Runnable() { @Override public void run() { latir(); } });
        mandar("receiver-0", CON, "{\"type\":\"CONNECT\"}");
        mandar("receiver-0", TELE, "{\"type\":\"LAUNCH\",\"appId\":\"" + REPRODUCTOR + "\",\"requestId\":" + pide++ + "}");
        return s.getLocalAddress();
    }

    private static void hilo(String n, Runnable r) { Thread t = new Thread(r, n); t.setDaemon(true); t.start(); }

    /** Lo que se le manda. Con texto en null va sin subtítulos. */
    static JSONObject media(String video, String tipo, String titulo, String texto, JSONObject estilo) {
        try {
            JSONObject m = new JSONObject().put("contentId", video).put("contentUrl", video).put("contentType", tipo).put("streamType", "BUFFERED").put("metadata", new JSONObject().put("metadataType", 0).put("title", titulo));
            if (texto != null) m.put("tracks", new JSONArray().put(new JSONObject().put("trackId", 1).put("type", "TEXT").put("subtype", "SUBTITLES").put("trackContentId", texto).put("trackContentType", "text/vtt").put("name", "Hop").put("language", "es"))).put("textTrackStyle", estilo);
            return m;
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    /** El aspecto de Hop: letra blanca con borde o, con "Fondo negro", sobre negro. */
    static JSONObject estilo(boolean fondo) {
        try { return new JSONObject().put("foregroundColor", "#FFFFFFFF").put("backgroundColor", fondo ? "#000000E0" : "#00000000").put("windowType", "NONE").put("edgeType", fondo ? "NONE" : "OUTLINE").put("edgeColor", "#000000FF").put("fontGenericFamily", "SANS_SERIF").put("fontScale", 1); }
        catch (JSONException e) { throw new IllegalStateException(e); }
    }

    void cargar(JSONObject media, double segundos, boolean conTexto, boolean sonando) {
        if (mediaSesion >= 0) vieja = mediaSesion;
        mediaSesion = -1; nuevo = media.optString("contentId"); cargado = System.currentTimeMillis();
        try {
            aMedia(new JSONObject().put("type", "LOAD").put("sessionId", sesion).put("media", media).put("autoplay", sonando).put("currentTime", segundos).put("activeTrackIds", conTexto ? new JSONArray().put(1) : new JSONArray()));
        } catch (JSONException e) { oye.noPuede(e.toString()); }
    }

    /** PLAY, PAUSE o GET_STATUS. */
    void orden(String tipo) { try { conSesion(new JSONObject().put("type", tipo)); } catch (JSONException e) { /* no puede pasar */ } }
    void ir(double segundos) { try { conSesion(new JSONObject().put("type", "SEEK").put("currentTime", segundos)); } catch (JSONException e) { /* no puede pasar */ } }
    void estilo(JSONObject e) { try { conSesion(new JSONObject().put("type", "EDIT_TRACKS_INFO").put("textTrackStyle", e)); } catch (JSONException x) { /* no puede pasar */ } }
    void volumen(float v) { volumen = Math.max(0, Math.min(1, v)); mandar("receiver-0", TELE, "{\"type\":\"SET_VOLUME\",\"volume\":{\"level\":" + volumen + "},\"requestId\":" + pide++ + "}"); }

    private void conSesion(JSONObject o) throws JSONException { if (mediaSesion >= 0) aMedia(o.put("mediaSessionId", mediaSesion)); }
    private void aMedia(JSONObject o) throws JSONException { if (transporte != null) mandar(transporte, MEDIA, o.put("requestId", pide++).toString()); }

    /** Cierra el reproductor de la tele y suelta la conexión. */
    void cerrar() {
        if (cerrando) return;
        if (sesion != null) mandar("receiver-0", TELE, "{\"type\":\"STOP\",\"sessionId\":\"" + sesion + "\",\"requestId\":" + pide++ + "}");
        cerrando = true;
        try { envia.execute(new Runnable() { @Override public void run() { colgar(); } }); } catch (RejectedExecutionException e) { /* ya estaba */ }
        envia.shutdown();
    }

    private void colgar() { try { if (s != null) s.close(); } catch (IOException e) { /* ya estaba cerrada */ } }

    private void caido(String motivo) { if (cerrando) return; cerrando = true; envia.shutdown(); colgar(); oye.cerrado(motivo); }

    private void latir() {
        while (!cerrando) {
            mandar("receiver-0", LATIDO, "{\"type\":\"PING\"}");
            try { Thread.sleep(4000); } catch (InterruptedException e) { return; }
            if (System.currentTimeMillis() - oido > 15000) { caido("La tele ha dejado de contestar"); return; }
        }
    }

    private void leer() {
        try {
            DataInputStream d = new DataInputStream(s.getInputStream());
            while (!cerrando) {
                int n = d.readInt();
                if (n < 0 || n > 1 << 20) throw new IOException("mensaje raro");
                byte[] b = new byte[n];
                d.readFully(b);
                oido = System.currentTimeMillis();
                String[] m = descifrar(b); // {de, espacio, texto}
                try { atender(m[0], m[1], new JSONObject(m[2])); } catch (JSONException e) { /* un mensaje que no es para nosotros */ }
            }
        } catch (EOFException e) { caido("La tele ha cerrado la conexión"); }
        catch (IOException e) { caido("Se ha perdido la conexión con la tele"); }
        catch (RuntimeException e) { caido("No entiendo a la tele"); }
    }

    private void atender(String de, String espacio, JSONObject o) throws JSONException {
        String t = o.optString("type");
        if (espacio.equals(LATIDO)) { if (t.equals("PING")) mandar(de, LATIDO, "{\"type\":\"PONG\"}"); return; }
        if (espacio.equals(CON)) { if (t.equals("CLOSE") && de.equals(transporte)) caido("Se ha cerrado en la tele"); return; }
        if (t.equals("RECEIVER_STATUS")) {
            JSONArray l = o.optJSONObject("status") == null ? null : o.getJSONObject("status").optJSONArray("applications");
            JSONObject app = null, v = o.optJSONObject("status") == null ? null : o.getJSONObject("status").optJSONObject("volume");
            if (v != null) volumen = (float) v.optDouble("level", volumen);
            for (int i = 0; l != null && i < l.length(); i++) if (REPRODUCTOR.equals(l.getJSONObject(i).optString("appId"))) app = l.getJSONObject(i);
            if (app == null) { if (transporte != null) caido("La tele se ha puesto con otra cosa"); return; }
            if (transporte != null) return;
            sesion = app.getString("sessionId"); transporte = app.getString("transportId");
            mandar(transporte, CON, "{\"type\":\"CONNECT\"}");
            oye.abierto();
        } else if (t.equals("LAUNCH_ERROR")) caido("La tele no deja abrir su reproductor (" + o.optString("reason") + ")");
        else if (t.equals("LOAD_FAILED") || t.equals("INVALID_REQUEST") && mediaSesion < 0) oye.noPuede(t + (o.has("detailedErrorCode") ? " " + o.optInt("detailedErrorCode") : ""));
        else if (t.equals("MEDIA_STATUS")) {
            JSONArray l = o.optJSONArray("status");
            for (int i = 0; l != null && i < l.length(); i++) { JSONObject m = l.getJSONObject(i); if (m.optString("playerState").equals("IDLE") && !m.optString("idleReason").matches("ERROR|FINISHED")) continue; if (deAntes(m)) continue; mediaSesion = m.optInt("mediaSessionId", mediaSesion); oye.estado(m); }
        }
    }

    private boolean deAntes(JSONObject m) {
        if (m.optInt("mediaSessionId", -1) != vieja || System.currentTimeMillis() - cargado > 8000) return false;
        return m.optJSONObject("media") == null || !nuevo.equals(m.optJSONObject("media").optString("contentId"));
    }

    private void mandar(final String a, final String espacio, final String texto) {
        if (cerrando) return;
        try {
            envia.execute(new Runnable() { @Override public void run() {
                try {
                    byte[] b = cifrar(a, espacio, texto);
                    byte[] t = new byte[b.length + 4]; // todo de una vez: hay teles que no juntan los trozos
                    t[0] = (byte) (b.length >> 24); t[1] = (byte) (b.length >> 16); t[2] = (byte) (b.length >> 8); t[3] = (byte) b.length;
                    System.arraycopy(b, 0, t, 4, b.length);
                    sale.write(t); sale.flush();
                } catch (IOException e) { caido("Se ha perdido la conexión con la tele"); }
            } });
        } catch (RejectedExecutionException e) { /* se está cerrando */ }
    }

    // ---- CastMessage: 1 versión, 2 de, 3 para, 4 espacio, 5 tipo (0, texto), 6 texto
    static byte[] cifrar(String a, String espacio, String texto) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(8); o.write(0);
        campo(o, 2, "sender-hop"); campo(o, 3, a); campo(o, 4, espacio);
        o.write(40); o.write(0);
        campo(o, 6, texto);
        return o.toByteArray();
    }

    private static void campo(ByteArrayOutputStream o, int n, String s) throws IOException {
        byte[] b = s.getBytes("UTF-8");
        o.write(n << 3 | 2);
        int l = b.length;
        while (l > 127) { o.write(l & 127 | 128); l >>>= 7; }
        o.write(l);
        o.write(b);
    }

    static String[] descifrar(byte[] b) throws IOException {
        String[] r = { "", "", "{}" };
        int[] p = { 0 };
        while (p[0] < b.length) {
            int c = (int) entero(b, p), n = c >> 3;
            if ((c & 7) == 0) { entero(b, p); continue; }
            if ((c & 7) != 2) throw new IOException("campo raro");
            int l = (int) entero(b, p);
            if (l < 0 || p[0] + l > b.length) throw new IOException("mensaje cortado");
            if (n == 2 || n == 4 || n == 6) r[n / 2 - 1] = new String(b, p[0], l, "UTF-8");
            p[0] += l;
        }
        return r;
    }

    private static long entero(byte[] b, int[] p) throws IOException {
        long r = 0;
        for (int d = 0; d < 64; d += 7) { if (p[0] >= b.length) throw new IOException("mensaje cortado"); int x = b[p[0]++]; r |= (long) (x & 127) << d; if (x >= 0) return r; }
        throw new IOException("número raro");
    }
}
