package es.ivan.hop;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Handler;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * El reproductor. El vídeo va en una superficie por debajo de la página, que es transparente y pone los mandos y los subtítulos.
 * Guarda el minuto cada pocos segundos y cuenta solo el tiempo que de verdad está en marcha. Se usa siempre desde el hilo principal.
 */
final class Reproductor implements SurfaceHolder.Callback {
    interface Pagina { void js(String s); }

    private final Activity act;
    private final Datos datos;
    private final Pagina pagina;
    private final FrameLayout marco;
    private final SurfaceView vista;
    private final AudioManager sonido;
    private final Handler reloj = new Handler();
    private MediaPlayer mp;
    private Ficha f;
    private boolean listo, conSuperficie, quiere, terminado;
    private volatile boolean visto;
    private int ancho, alto, vueltas;
    private long desde, inicio, rato, tic;
    private float velocidad = 1;
    private final List<Integer> audios = new ArrayList<Integer>();

    Reproductor(Activity a, FrameLayout marco, Pagina p) {
        act = a; this.marco = marco; pagina = p; datos = Datos.de(a);
        sonido = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        vista = new SurfaceView(a);
        vista.getHolder().addCallback(this);
    }

    boolean abierto() { return f != null; }

    void abrir(Ficha x, long ms, int umbral) {
        rematar(umbral);
        soltar();
        f = x; desde = ms; listo = false; quiere = true; terminado = false; visto = false; rato = 0; velocidad = 1; ancho = alto = 0;
        inicio = System.currentTimeMillis();
        if (vista.getParent() == null) marco.addView(vista, 0, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        else if (conSuperficie) preparar();
    }

    private void preparar() {
        mp = new MediaPlayer();
        mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() { @Override public void onPrepared(MediaPlayer m) { preparado(); } });
        mp.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener() { @Override public void onVideoSizeChanged(MediaPlayer m, int w, int h) { ancho = w; alto = h; encajar(); } });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { @Override public void onCompletion(MediaPlayer m) { terminado = true; quiere = false; contar(); pagina.js("motorFin()"); } });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() { @Override public boolean onError(MediaPlayer m, int q, int e) { fallo("Android no puede reproducir este vídeo"); return true; } });
        try {
            mp.setDisplay(vista.getHolder());
            mp.setDataSource(act, Datos.uri(f.archivo));
            mp.prepareAsync();
        } catch (IOException e) { fallo("No se puede abrir este vídeo"); }
        catch (RuntimeException e) { fallo("No se puede abrir este vídeo"); }
    }

    private void fallo(String s) { soltar(); pagina.js("motorFallo(" + JSONObject.quote(s) + ")"); }

    private void preparado() {
        listo = true;
        if (mp.getDuration() > 0) f.duracion = mp.getDuration();
        JSONArray a = new JSONArray();
        audios.clear();
        try {
            MediaPlayer.TrackInfo[] t = mp.getTrackInfo();
            for (int i = 0; i < t.length; i++) if (t[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) { a.put(new JSONArray().put(audios.size()).put(idioma(t[i].getLanguage(), audios.size())).put(t[i].getLanguage())); audios.add(i); }
        } catch (RuntimeException e) { /* sin lista de pistas se oye la primera */ }
        if (desde > 0) ir(desde);
        sigue();
        pagina.js("motorListo(" + f.duracion + "," + a + ")");
        reloj.removeCallbacks(latido);
        reloj.post(latido);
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
            pagina.js("motorVa(" + mp.getCurrentPosition() + "," + mp.isPlaying() + ")");
            if (++vueltas % 20 == 0) guardar(mp.getCurrentPosition()); // cada cinco segundos
            reloj.postDelayed(this, 250);
        }
    };

    private void contar() { long ya = android.os.SystemClock.elapsedRealtime(); if (tic > 0 && ya - tic < 2000) rato += ya - tic; tic = mp != null && listo && mp.isPlaying() ? ya : 0; }

    /** La media de pantalla más grande que quepa sin deformar la imagen. */
    private void encajar() {
        int w = marco.getWidth(), h = marco.getHeight();
        if (ancho == 0 || alto == 0 || w == 0 || h == 0) return;
        float k = Math.min(w / (float) ancho, h / (float) alto);
        vista.setLayoutParams(new FrameLayout.LayoutParams(Math.round(ancho * k), Math.round(alto * k), Gravity.CENTER));
    }

    void girado() { marco.post(new Runnable() { @Override public void run() { encajar(); } }); }

    private void ir(long ms) {
        // El salto exacto existe desde Android 8 y aquí se compila contra uno anterior; 3 es SEEK_CLOSEST
        try { MediaPlayer.class.getMethod("seekTo", long.class, int.class).invoke(mp, ms, 3); }
        catch (ReflectiveOperationException e) { mp.seekTo((int) ms); }
    }

    private void sigue() {
        if (mp == null || !listo) return;
        if (sonido.requestAudioFocus(foco, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { pagina.js("motorVa(" + mp.getCurrentPosition() + ",false)"); return; }
        if (!oyendo) { act.registerReceiver(cascos, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); oyendo = true; }
        mp.start();
        if (velocidad != 1) mp.setPlaybackParams(new PlaybackParams().setSpeed(velocidad));
    }

    void pausa() { quiere = false; if (mp != null && listo && mp.isPlaying()) { mp.pause(); guardar(mp.getCurrentPosition()); } }

    private final AudioManager.OnAudioFocusChangeListener foco = new AudioManager.OnAudioFocusChangeListener() { @Override public void onAudioFocusChange(int c) { if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { pausa(); pagina.js("motorPausa()"); } } };
    private boolean oyendo;
    /** Al quitarte los cascos se para, para que no suene por el altavoz. */
    private final BroadcastReceiver cascos = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { pausa(); pagina.js("motorPausa()"); } };

    void mandar(String que, String v) {
        if (que.equals("bri")) { WindowManager.LayoutParams p = act.getWindow().getAttributes(); p.screenBrightness = Math.max(.01f, Math.min(1, Float.parseFloat(v))); act.getWindow().setAttributes(p); return; }
        if (que.equals("vol")) { sonido.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(Float.parseFloat(v) * sonido.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0); return; }
        if (mp == null || !listo) return;
        if (que.equals("sigue")) { quiere = true; if (terminado) { terminado = false; } sigue(); }
        else if (que.equals("pausa")) pausa();
        else if (que.equals("a")) { terminado = false; ir(Long.parseLong(v)); }
        else if (que.equals("vel")) { velocidad = Float.parseFloat(v); if (mp.isPlaying()) mp.setPlaybackParams(new PlaybackParams().setSpeed(velocidad)); }
        else if (que.equals("aud")) { int i = Integer.parseInt(v); if (i >= 0 && i < audios.size()) try { mp.selectTrack(audios.get(i)); } catch (RuntimeException e) { pagina.js("aviso('No se puede cambiar el audio')"); } }
    }

    float volumen() { return sonido.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) sonido.getStreamMaxVolume(AudioManager.STREAM_MUSIC); }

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
        long pos = mp.getCurrentPosition();
        apuntar(datos, f, pos, rato, inicio, visto);
        if (!visto && Motor.juzgar(pos, f.duracion, rato + desde, terminado, umbral) == Motor.VISTO) datos.marcar(f, true);
    }

    void cerrar(int umbral) {
        if (f == null) return;
        rematar(umbral);
        soltar();
        f = null;
        marco.removeView(vista);
        WindowManager.LayoutParams p = act.getWindow().getAttributes();
        p.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        act.getWindow().setAttributes(p);
    }

    private void soltar() {
        reloj.removeCallbacks(latido);
        if (oyendo) { act.unregisterReceiver(cascos); oyendo = false; }
        sonido.abandonAudioFocus(foco);
        if (mp != null) { mp.release(); mp = null; }
        listo = false; tic = 0;
    }

    @Override public void surfaceCreated(SurfaceHolder h) { conSuperficie = true; if (f == null) return; if (mp == null) preparar(); else mp.setDisplay(h); }
    @Override public void surfaceChanged(SurfaceHolder h, int q, int w, int a) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { conSuperficie = false; if (mp != null) { mp.setDisplay(null); if (listo) pausa(); } }
}
