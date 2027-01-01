package es.ivan.hop;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Handler;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;

/**
 * El reproductor. Usa la máquina de Android y, con lo que ella no entiende, la de VLC. El vídeo va en una superficie por debajo de la página, que es transparente y pone los mandos y los subtítulos.
 * Guarda el minuto cada pocos segundos y cuenta solo el tiempo que de verdad está en marcha. Se usa siempre desde el hilo principal.
 */
final class Reproductor implements SurfaceHolder.Callback, Maquina.Oyente, Tele.Avisa {
    interface Pagina { void js(String s); }

    private final Activity act;
    private final Datos datos;
    private final Pagina pagina;
    private final FrameLayout marco;
    private final AudioManager sonido;
    private final Handler reloj = new Handler();
    private SurfaceView vista, encima;
    private Maquina mp;
    private Ficha f;
    private Tele.Destino tele; // null si se ve en el móvil
    private boolean sabeVlc, listo, quiere, terminado, conVlc, revuelto, pronto;
    private volatile boolean seVe;
    private volatile boolean visto;
    private int ancho, alto, prisa; // prisa: avisos seguidos que quedan, justo después de tocar algo
    private long guardado;
    private float fx, fy;
    private long desde, inicio, rato, tic;

    Reproductor(Activity a, FrameLayout marco, Pagina p) {
        act = a; this.marco = marco; pagina = p; datos = Datos.de(a);
        sonido = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
    }

    boolean seVe() { return seVe; }
    boolean abierto() { return f != null; }

    /** Con vlc a cierto va directamente a VLC, porque ya se sabe que Android no puede. */
    void abrir(Ficha x, long ms, int umbral, boolean vlc) {
        rematar(umbral);
        boolean seguida = tele != null && mp instanceof Tele; // otro capítulo en la misma tele
        if (!seguida) soltar();
        sabeVlc = vlc;
        f = x; desde = ms; quiere = true; terminado = false; visto = false; rato = 0;
        inicio = System.currentTimeMillis();
        if (seguida) {
            reloj.removeCallbacks(latido); listo = seVe = revuelto = pronto = false; tic = 0;
            ((Tele) mp).ficha(titulo(), new java.io.File(f.ruta).getName());
            ((Tele) mp).otro(Datos.uri(f.archivo), desde);
            ponTexto();
        } else montar(vlc);
    }

    private String titulo() { return f.titulo + (f.episodio() ? ", " + f.etiqueta() : ""); }
    boolean enTele() { return tele != null; }

    /** Pasa lo que se está viendo a una tele o, con null, lo trae al móvil. */
    void llevar(Tele.Destino d) {
        if (f == null) return;
        if (listo) { desde = mp.posicion(); guardar(desde); }
        soltar();
        tele = d; terminado = false; quiere = true;
        montar(sabeVlc);
    }

    /** Pueden llegar antes que el propio vídeo: entonces esperan a que se abra. */
    void texto(String clave, byte[] vtt, JSONObject estilo) { deQuien = clave; suTexto = vtt; suEstilo = estilo; ponTexto(); }
    private void ponTexto() { if (deQuien != null && mp instanceof Tele && f != null && String.valueOf(f.archivo).equals(deQuien)) { deQuien = null; ((Tele) mp).texto(suTexto, suEstilo); } }
    private String deQuien;
    private byte[] suTexto;
    private JSONObject suEstilo;

    @Override public void enLaTele(boolean anda) { quiere = anda; pagina.js("teleVa(" + anda + ")"); }

    /** Superficies nuevas cada vez: dos máquinas no pueden compartir la misma mientras la anterior termina de cerrarse. */
    private void montar(boolean vlc) {
        refresco(60);
        conVlc = vlc; listo = seVe = revuelto = pronto = false; ancho = alto = 0;
        if (tele != null) {
            Tele t = new Tele(this, tele, this);
            mp = t;
            t.ficha(titulo(), new java.io.File(f.ruta).getName());
            t.abrir(act, Datos.uri(f.archivo), null, null, desde);
            ponTexto();
            return;
        }
        if (vlc && !Vlc.arrancar(act)) { fallar("No arranca el motor de vídeo"); return; }
        vista = new SurfaceView(act);
        vista.getHolder().addCallback(this);
        marco.addView(vista, 0, lleno());
        if (!vlc) return; // la de Android espera a la superficie
        encima = new SurfaceView(act);
        encima.setZOrderMediaOverlay(true);
        encima.getHolder().setFormat(PixelFormat.TRANSLUCENT);
        marco.addView(encima, 1, lleno());
        preparar();
    }

    private static FrameLayout.LayoutParams lleno() { return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER); }

    private void preparar() {
        try {
            mp = conVlc ? new Vlc(this) : new Maquina.DeAndroid(this);
            if (marco.getWidth() > 0) mp.ventana(marco.getWidth(), marco.getHeight());
            mp.abrir(act, Datos.uri(f.archivo), vista, encima, desde);
        } catch (IOException e) { fallo(); }
        catch (RuntimeException e) { fallo(); }
    }

    /** Si Android se atasca con un vídeo, sigue VLC por el mismo sitio. */
    @Override public void fallo() {
        if (f == null) return;
        if (mp instanceof Tele) { // sigue en el móvil, en pausa, y se cuenta qué ha pasado
            String m = ((Tele) mp).motivo;
            if (listo) { desde = mp.posicion(); guardar(desde); }
            pagina.js("teleFuera(" + JSONObject.quote(tele.nombre) + "," + JSONObject.quote(m) + ")");
            soltar();
            tele = null; quiere = false;
            montar(sabeVlc);
            return;
        }
        if (conVlc) { fallar("Ni Android ni el motor de VLC pueden con este archivo. Puede que esté incompleto o dañado"); return; }
        if (listo) desde = mp.posicion();
        soltar();
        montar(true);
    }

    private void fallar(String s) { soltar(); pagina.js("motorFallo(" + JSONObject.quote(s) + ")"); }

    @Override public void listo() {
        listo = true;
        mp.callar(true); reloj.postDelayed(tarda, 12000);
        if (mp.duracion() > 0) f.duracion = mp.duracion();
        JSONArray a = new JSONArray();
        for (int i = 0; i < mp.idiomas.size(); i++) a.put(new JSONArray().put(i).put(idioma(mp.idiomas.get(i), i)).put(mp.idiomas.get(i) == null ? "" : mp.idiomas.get(i)));
        int i = mp.idiomas.size() < 2 ? 0 : elegida(datos.dato("audio|" + f.grupo(), ""), mp.idiomas);
        if (i > 0) try { mp.audio(i); } catch (RuntimeException e) { i = 0; }
        if (quiere) sigue(); else mp.pausa();
        pagina.js("motorListo(" + f.duracion + "," + a + "," + i + ")");
        reloj.removeCallbacks(latido);
        reloj.post(latido);
        if (pronto) imagen();
    }

    /** Un 4K tarda unos segundos en enseñar algo. Hasta entonces va callado y, si mientras tanto ha avanzado, vuelve al principio: así no te pierdes nada. */
    @Override public void imagen() {
        if (seVe || mp == null) return;
        if (!listo) { pronto = true; return; }
        if (tele != null) { mostrar(); return; }
        if (!revuelto && mp.posicion() - desde > 700) { revuelto = true; mp.saltar(desde); reloj.postDelayed(seguro, 450); return; }
        mostrar();
    }
    private void mostrar() {
        if (seVe || mp == null) return;
        seVe = true;
        reloj.removeCallbacks(tarda); reloj.removeCallbacks(seguro);
        mp.callar(false);
        pagina.js("motorImagen()");
        prisa = 8;
        reloj.removeCallbacks(latido); reloj.post(latido);
    }
    private final Runnable seguro = new Runnable() { @Override public void run() { mostrar(); } };
    /** Por si el vídeo no tiene imagen o no avisa. */
    private final Runnable tarda = new Runnable() { @Override public void run() { mostrar(); } };

    @Override public void fin() { terminado = true; quiere = false; contar(); pagina.js("motorFin()"); }

    @Override public void medidas(int w, int h, float x, float y) { ancho = w; alto = h; fx = x; fy = y; encajar(); }

    /** La pista que elegiste la última vez en este título, "1|spa". En otro capítulo el orden puede cambiar: manda el idioma. */
    static int elegida(String dato, List<String> idiomas) {
        String[] x = dato.split("\\|", 2);
        if (x.length < 2 || !x[0].matches("\\d{1,3}")) return 0;
        int i = Integer.parseInt(x[0]);
        if (i < idiomas.size() && x[1].equals(String.valueOf(idiomas.get(i)))) return i;
        for (int k = 0; k < idiomas.size(); k++) if (x[1].equals(String.valueOf(idiomas.get(k))) && !x[1].matches("null|und|")) return k;
        return 0;
    }

    static String idioma(String l, int i) {
        l = l == null ? "" : l.toLowerCase(java.util.Locale.ROOT).replaceFirst("[-_].*", "");
        String n = l.length() == 0 || l.equals("und") ? "" : new java.util.Locale(l).getDisplayLanguage(new java.util.Locale("es"));
        return n.length() == 0 || n.equals(l) ? "Pista " + (i + 1) : n.substring(0, 1).toUpperCase() + n.substring(1);
    }

    private final Runnable latido = new Runnable() {
        @Override public void run() {
            if (mp == null || !listo) return;
            contar();
            pagina.js("motorVa(" + mp.posicion() + "," + (seVe && mp.andando()) + ")");
            long ya = android.os.SystemClock.elapsedRealtime();
            if (seVe && ya - guardado >= 5000) { guardado = ya; guardar(mp.posicion()); }
            reloj.postDelayed(this, prisa > 0 ? 300 : 1000); // entre medias la página lleva la cuenta
            if (prisa > 0) prisa--;
        }
    };

    private void contar() { long ya = android.os.SystemClock.elapsedRealtime(); if (tic > 0 && ya - tic < 2000) rato += ya - tic; tic = mp != null && listo && seVe && mp.andando() ? ya : 0; }

    /** La media de pantalla más grande que quepa sin deformar la imagen. */
    private void encajar() {
        int w = marco.getWidth(), h = marco.getHeight();
        if (vista == null || w == 0 || h == 0) return;
        if (mp != null) mp.ventana(w, h);
        FrameLayout.LayoutParams p = lleno();
        if (ancho > 0 && alto > 0) {
            float k = Math.min(w / (float) ancho, h / (float) alto);
            p.width = (int) Math.ceil(ancho * k * fx); p.height = (int) Math.ceil(alto * k * fy);
        }
        vista.setLayoutParams(p);
        if (encima != null) encima.setLayoutParams(new FrameLayout.LayoutParams(p));
    }

    void girado() { marco.post(new Runnable() { @Override public void run() { encajar(); } }); }

    private void sigue() {
        if (mp == null || !listo) return;
        if (tele != null) { mp.sigue(); return; } // no suena aquí: ni cascos ni otras apps
        if (sonido.requestAudioFocus(foco, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { mp.pausa(); pagina.js("motorVa(" + mp.posicion() + ",false)"); return; }
        if (!oyendo) { act.registerReceiver(cascos, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); oyendo = true; }
        mp.sigue();
    }

    void pausa() { quiere = false; if (mp != null && listo && (tele != null || mp.andando())) { mp.pausa(); guardar(mp.posicion()); } }

    private final AudioManager.OnAudioFocusChangeListener foco = new AudioManager.OnAudioFocusChangeListener() { @Override public void onAudioFocusChange(int c) { if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { pausa(); pagina.js("motorPausa()"); } } };
    private boolean oyendo;
    /** Al quitarte los cascos se para, para que no suene por el altavoz. */
    private final BroadcastReceiver cascos = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { pausa(); pagina.js("motorPausa()"); } };

    void mandar(String que, String v) {
        if (que.equals("vol") && mp instanceof Tele) { ((Tele) mp).volumen(Float.parseFloat(v)); return; }
        if (que.equals("vol")) { sonido.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(Float.parseFloat(v) * sonido.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0); return; }
        if (que.equals("sigue") || que.equals("pausa")) quiere = que.equals("sigue"); // aunque aún esté cargando
        if (mp == null || !listo) return;
        prisa = 8; reloj.removeCallbacks(latido); reloj.postDelayed(latido, 150);
        if (que.equals("sigue")) { if (terminado) { terminado = false; } sigue(); }
        else if (que.equals("pausa")) pausa();
        else if (que.equals("a")) { terminado = false; mp.ir(Long.parseLong(v)); }
        else if (que.equals("aud")) { int i = Integer.parseInt(v); if (i >= 0 && i < mp.idiomas.size()) try { mp.audio(i); final String k = "audio|" + f.grupo(), d = i + "|" + mp.idiomas.get(i); new Thread() { @Override public void run() { datos.guardarDato(k, d); } }.start(); } catch (RuntimeException e) { pagina.js("aviso('No se puede cambiar el audio')"); } }
    }

    /** Un paso de volumen sin la ventana de Android. Si no sube y no está al máximo es que Android quiere avisar de que suena muy alto con cascos: entonces sí se deja salir. */
    float tecla(boolean sube) {
        if (mp instanceof Tele) { ((Tele) mp).volumen(volumen() + (sube ? .05f : -.05f)); return volumen(); }
        int antes = sonido.getStreamVolume(AudioManager.STREAM_MUSIC), que = sube ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        sonido.adjustStreamVolume(AudioManager.STREAM_MUSIC, que, 0);
        if (sube && sonido.getStreamVolume(AudioManager.STREAM_MUSIC) == antes && antes < sonido.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) sonido.adjustStreamVolume(AudioManager.STREAM_MUSIC, que, AudioManager.FLAG_SHOW_UI);
        return volumen();
    }

    float volumen() { return mp instanceof Tele ? ((Tele) mp).volumen() : sonido.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) sonido.getStreamMaxVolume(AudioManager.STREAM_MUSIC); }

    /** Ya está marcado como visto: a partir de aquí no se toca el minuto, solo se cuenta el rato. */
    void visto(String clave) { if (f != null && f.clave().equals(clave)) visto = true; }

    private void guardar(final long pos) {
        final Ficha x = f;
        if (x == null) return;
        contar();
        final long r = rato, i = inicio;
        new Thread() { @Override public void run() { if (f == x) apuntar(datos, x, pos, r, i, visto); } }.start();
    }

    private static synchronized void apuntar(Datos datos, Ficha f, long pos, long rato, long inicio, boolean visto) {
        if (!visto) { f.posicion = pos; f.visto = false; f.ultima = System.currentTimeMillis(); datos.guardar(f); }
        if (rato >= 30000) datos.actividad(f.tipo, f.titulo, f.episodio() ? f.etiqueta() : "", inicio, rato, "video", String.valueOf(inicio));
    }

    /** Deja apuntado el vídeo que estaba puesto. */
    private void rematar(int umbral) {
        if (f == null || mp == null || !listo) return;
        contar();
        long pos = mp.posicion();
        apuntar(datos, f, pos, rato, inicio, visto);
        if (!visto && Motor.juzgar(pos, f.duracion, rato + desde, terminado, umbral) == Motor.VISTO) datos.marcar(f, true);
    }

    void cerrar(int umbral) {
        if (f == null) return;
        rematar(umbral);
        soltar();
        f = null; tele = null;
        refresco(0);
    }

    /** Una peli va a 24 imágenes por segundo: con la pantalla a 90 o 120 Hz solo se gasta batería. 0 la deja como estaba. */
    private void refresco(float hz) {
        WindowManager.LayoutParams p = act.getWindow().getAttributes();
        if (p.preferredRefreshRate == hz) return;
        p.preferredRefreshRate = hz;
        act.getWindow().setAttributes(p);
    }

    private void soltar() {
        reloj.removeCallbacks(latido);
        reloj.removeCallbacks(tarda); reloj.removeCallbacks(seguro);
        if (oyendo) { act.unregisterReceiver(cascos); oyendo = false; }
        sonido.abandonAudioFocus(foco);
        if (mp != null) { mp.soltar(); mp = null; }
        if (vista != null) { vista.getHolder().removeCallback(this); marco.removeView(vista); vista = null; }
        if (encima != null) { marco.removeView(encima); encima = null; }
        listo = false; tic = 0;
    }

    @Override public void surfaceCreated(SurfaceHolder h) { if (f == null) return; if (mp == null) preparar(); else mp.superficie(true); }
    @Override public void surfaceChanged(SurfaceHolder h, int q, int w, int a) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { if (mp == null) return; if (listo) pausa(); mp.superficie(false); }
}
