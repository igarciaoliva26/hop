package es.ivan.hop;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.SurfaceView;

import org.json.JSONObject;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.channels.FileChannel;
import java.util.Arrays;

/** La máquina que pone el vídeo en la tele. El móvil se lo sirve por el wifi y hace de mando; los subtítulos los pinta la tele con el aspecto de Hop. */
final class Tele extends Maquina implements Cast.Oye {
    static final class Destino {
        final String id, nombre; final InetAddress ip; final int puerto; final android.net.Network red; // red: el wifi por el que se ha encontrado
        Destino(String id, String nombre, InetAddress ip, int puerto, android.net.Network red) { this.red = red; this.id = id; this.nombre = nombre; this.ip = ip; this.puerto = puerto; }
    }
    interface Avisa {
        /** Se ha parado o ha seguido desde el mando de la tele. */
        void enLaTele(boolean anda);
    }

    final Destino d;
    /** Por qué no ha podido ser. */
    String motivo = "";
    private final Avisa avisa;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Cast cast = new Cast(this);
    private Context c;
    private String titulo = "", formato = "", tipo;
    private volatile Emisor emisor;
    private InetAddress aqui;
    private boolean conectada, hayTexto, cargado, listo, anda, acabado, quiere = true, fuera;
    private byte[] vtt;
    private JSONObject estilo;
    private long duracion, base, cuando, salto = -9999;
    private int turno;
    private Uri uri;

    Tele(Oyente o, Destino d, Avisa a) { super(o); this.d = d; avisa = a; }

    void ficha(String titulo, String archivo) {
        this.titulo = titulo;
        int p = archivo.lastIndexOf('.');
        formato = p < 0 ? "" : archivo.substring(p + 1).toLowerCase(java.util.Locale.ROOT);
        tipo = formato.equals("mkv") ? "video/x-matroska" : formato.equals("webm") ? "video/webm" : "video/mp4";
    }

    @Override void abrir(Context c, Uri u, SurfaceView vista, SurfaceView encima, long desde) {
        this.c = c.getApplicationContext();
        poner(u, desde);
        new Thread() { @Override public void run() {
            try { java.net.Socket s = new java.net.Socket(); if (d.red != null) d.red.bindSocket(s); final InetAddress a = cast.conectar(s, d.ip, d.puerto); h.post(new Runnable() { @Override public void run() { aqui = a; } }); }
            catch (final IOException e) { cerrado("No consigo conectar con ella (" + e.getMessage() + ")"); }
        } }.start();
        h.postDelayed(late, 1000);
        h.postDelayed(new Runnable() { @Override public void run() { if (!conectada) caer("No ha contestado"); } }, 20000);
    }

    private void poner(Uri u, long desde) {
        uri = u; base = desde; anda = listo = cargado = acabado = hayTexto = false; quiere = true; vtt = null; duracion = 0;
        final int t = ++turno;
        // Los subtítulos llegan enseguida. Si tardan, empieza sin ellos y se ponen después
        h.postDelayed(new Runnable() { @Override public void run() { if (t == turno && !hayTexto) { hayTexto = true; cargar(); } } }, 5000);
    }

    /** Otro vídeo en la misma tele, sin cerrar y volver a abrir. */
    void otro(Uri u, long desde) { poner(u, desde); }

    /** Los subtítulos, ya colocados en su sitio; null para quitarlos. */
    void texto(byte[] nuevo, JSONObject e) {
        boolean igual = hayTexto && Arrays.equals(nuevo, vtt), mismo = estilo != null && estilo.toString().equals(e.toString());
        vtt = nuevo; estilo = e; hayTexto = true;
        if (!igual) cargar(); else if (!mismo && vtt != null) cast.estilo(e);
    }

    private void cargar() {
        if (fuera || !conectada || !hayTexto) return;
        try {
            if (emisor == null || !cargado) {
                if (emisor != null) emisor.close();
                final Uri u = uri; final Context x = c;
                emisor = new Emisor(aqui, new Emisor.Fuente() { @Override public FileChannel abrir() throws IOException {
                    ParcelFileDescriptor p = x.getContentResolver().openFileDescriptor(u, "r");
                    if (p == null) throw new IOException();
                    return new ParcelFileDescriptor.AutoCloseInputStream(p).getChannel();
                } }, tipo);
            }
            long va = posicion();
            anda = false; base = va; salto = ya(); cargado = true;
            cast.cargar(Cast.media(emisor.urlVideo(), tipo, titulo, vtt == null ? null : emisor.urlTexto(vtt), estilo), va / 1000.0, vtt != null, quiere);
        } catch (IOException e) { caer("No puedo servirle el vídeo (" + e.getMessage() + ")"); return; }
        h.removeCallbacks(tarda);
        if (!listo) h.postDelayed(tarda, 30000);
    }
    private final Runnable tarda = new Runnable() { @Override public void run() { if (!listo) noPuede("no ha empezado en 30 segundos"); } };

    private final Runnable late = new Runnable() { @Override public void run() { cast.orden("GET_STATUS"); h.postDelayed(this, 3000); } };

    // ---- Lo que dice la tele, siempre desde otro hilo
    @Override public void abierto() { h.post(new Runnable() { @Override public void run() { conectada = true; cargar(); } }); }
    @Override public void cerrado(final String m) { h.post(new Runnable() { @Override public void run() { caer(m); } }); }
    @Override public void noPuede(final String m) { h.post(new Runnable() { @Override public void run() {
        if (fuera) return;
        // Hay teles que rechazan el tipo pero sí entienden el archivo: se prueba una vez diciendo que es mp4
        if (!listo && !tipo.equals("video/mp4") && emisor != null) { tipo = "video/mp4"; cargado = false; cargar(); return; }
        caer((emisor == null || emisor.pedido == 0 ? "La tele no ha llegado a pedirle el vídeo al móvil" : "Ha recibido el vídeo pero no lo entiende") + " (" + formato + ", " + m + ")");
    } }); }
    @Override public void estado(final JSONObject m) { h.post(new Runnable() { @Override public void run() { atender(m); } }); }

    private void atender(JSONObject m) {
        if (fuera || !cargado) return;
        String s = m.optString("playerState"), por = m.optString("idleReason");
        JSONObject x = m.optJSONObject("media");
        if (x != null && x.optDouble("duration", 0) > 0) duracion = Math.round(x.optDouble("duration") * 1000);
        if (s.equals("IDLE")) {
            if (por.equals("ERROR")) { if (listo) caer("La tele se ha atascado con el vídeo (" + formato + ")"); else noPuede("error al abrirlo"); }
            else if (por.equals("FINISHED") && listo && !acabado) { acabado = true; anda = false; base = Math.max(base, duracion()); o.fin(); }
            return;
        }
        long t = ya(), va = Math.round(m.optDouble("currentTime", 0) * 1000);
        boolean ahora = s.equals("PLAYING"), parado = s.equals("PAUSED");
        if (t - salto > 2500 || Math.abs(va - base) < 2500) { base = va; cuando = t; } else { base = posicion(); cuando = t; }
        anda = ahora;
        if (!listo && (ahora || parado)) { listo = true; h.removeCallbacks(tarda); o.listo(); o.imagen(); return; }
        if (listo && (ahora || parado) && ahora != quiere && t - orden > 2000) { quiere = ahora; avisa.enLaTele(ahora); }
    }
    private long orden = -9999;

    private void caer(String m) { if (fuera) return; fuera = true; motivo = m; o.fallo(); }

    private static long ya() { return SystemClock.elapsedRealtime(); }

    // ---- Maquina
    @Override void superficie(boolean hay) { }
    @Override void ventana(int w, int h) { }
    @Override long posicion() { return anda ? base + ya() - cuando : base; }
    @Override long duracion() { return duracion; }
    @Override boolean andando() { return anda; }
    @Override void sigue() { quiere = true; orden = ya(); if (acabado) { acabado = false; if (base >= duracion()) base = 0; cargar(); } else cast.orden("PLAY"); }
    @Override void pausa() { quiere = false; orden = ya(); cast.orden("PAUSE"); }
    @Override void ir(long ms) { base = ms; cuando = salto = ya(); if (!acabado) cast.ir(ms / 1000.0); }
    @Override void saltar(long ms) { ir(ms); }
    @Override void callar(boolean si) { }
    @Override void audio(int i) { }
    float volumen() { return cast.volumen; }
    void volumen(float v) { cast.volumen(v); }
    @Override void soltar() { fuera = true; h.removeCallbacksAndMessages(null); cast.cerrar(); if (emisor != null) emisor.close(); }
}
