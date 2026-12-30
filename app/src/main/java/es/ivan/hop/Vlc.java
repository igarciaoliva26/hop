package es.ivan.hop;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.SurfaceView;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IMedia;
import org.videolan.libvlc.interfaces.IVLCVout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** El motor de VLC, dentro de Hop. Pone la imagen y el sonido; los mandos y los subtítulos son los de siempre. */
final class Vlc extends Maquina implements MediaPlayer.EventListener, IVLCVout.OnNewVideoLayoutListener {
    private static LibVLC vlc;

    /** Lo carga la primera vez que hace falta, que tarda un poco. Falso si no puede. Vale desde cualquier hilo. */
    static synchronized boolean arrancar(Context c) {
        if (vlc != null) return true;
        try {
            // LibVLC cierra la app si falta algo: se prueba antes
            System.loadLibrary("c++_shared"); System.loadLibrary("vlc"); System.loadLibrary("vlcjni");
            vlc = new LibVLC(c.getApplicationContext(), new ArrayList<String>(Arrays.asList("--no-video-title-show", "--no-stats")));
            return true;
        } catch (LinkageError e) { return false; }
        catch (RuntimeException e) { return false; }
    }

    private final MediaPlayer mp = new MediaPlayer(vlc);
    private final Reloj reloj = new Reloj();
    private final List<Integer> pistas = new ArrayList<Integer>();
    private Context c;
    private Uri uri;
    private SurfaceView vista, encima;
    private ParcelFileDescriptor archivo;
    private boolean listo, acabado, vuelve;
    private long duracion;
    private int w, h;

    Vlc(Oyente o) { super(o); }

    @Override void abrir(Context c, Uri u, SurfaceView vista, SurfaceView encima, long desde) throws IOException {
        this.c = c; uri = u; this.vista = vista; this.encima = encima;
        mp.setEventListener(this);
        enganchar();
        poner(desde);
        mp.play(); // espera sola a que haya dónde pintar
    }

    private void poner(long desde) throws IOException {
        ParcelFileDescriptor antes = archivo;
        archivo = c.getContentResolver().openFileDescriptor(uri, "r");
        if (archivo == null) throw new IOException();
        Media m = new Media(vlc, archivo.getFileDescriptor());
        try {
            if (desde > 0) m.addOption(":start-time=" + desde / 1000 + "." + String.valueOf(1000 + desde % 1000).substring(1));
            m.addOption(":no-spu"); // los subtítulos los pone la página
            m.addOption(":no-sub-autodetect-file");
            mp.setMedia(m);
        } finally { m.release(); }
        if (antes != null) antes.close();
        acabado = false;
        reloj.poner(desde, ya());
    }

    private void enganchar() {
        IVLCVout s = mp.getVLCVout();
        if (s.areViewsAttached()) return;
        s.setVideoView(vista);
        s.setSubtitlesView(encima); // no se usa, pero con ella VLC pinta directamente y gasta menos batería
        if (w > 0) s.setWindowSize(w, h);
        s.attachViews(this);
    }

    @Override public void onNewVideoLayout(IVLCVout s, int w, int h, int vw, int vh, int num, int den) {
        if (w * h == 0 || vw * vh == 0) { mp.setAspectRatio(null); mp.setScale(0); o.medidas(0, 0, 1, 1); return; }
        o.medidas(num == 0 || den == 0 ? vw : Math.round(vw * (float) num / den), vh, w / (float) vw, h / (float) vh);
    }

    @Override public void onEvent(MediaPlayer.Event e) {
        long ya = ya();
        if (e.type == MediaPlayer.Event.TimeChanged) reloj.dice(e.getTimeChanged(), ya);
        else if (e.type == MediaPlayer.Event.LengthChanged) { if (e.getLengthChanged() > 0) duracion = e.getLengthChanged(); }
        else if (e.type == MediaPlayer.Event.Vout) { if (e.getVoutCount() > 0) o.imagen(); }
        else if (e.type == MediaPlayer.Event.Paused) reloj.andar(false, ya);
        else if (e.type == MediaPlayer.Event.EncounteredError) o.fallo();
        else if (e.type == MediaPlayer.Event.EndReached) { reloj.andar(false, ya); if (!listo) { o.fallo(); return; } acabado = true; reloj.poner(duracion(), ya); o.fin(); }
        else if (e.type == MediaPlayer.Event.Playing) { reloj.andar(true, ya); if (!listo) { listo = true; mirarPistas(); o.listo(); } }
    }

    private void mirarPistas() {
        MediaPlayer.TrackDescription[] l = mp.getAudioTracks();
        if (l == null) return;
        IMedia m = mp.getMedia();
        try {
            for (MediaPlayer.TrackDescription d : l) {
                if (d.id < 0) continue; // "sin sonido"
                String idioma = null;
                for (int i = 0; m != null && i < m.getTrackCount(); i++) { IMedia.Track t = m.getTrack(i); if (t != null && t.type == IMedia.Track.Type.Audio && t.id == d.id) idioma = t.language; }
                pistas.add(d.id); idiomas.add(idioma);
            }
        } finally { if (m != null) m.release(); }
    }

    /** Al volver a la app la superficie es otra. La imagen se queda en negro hasta un fotograma completo, y para eso se salta al mismo sitio al seguir. */
    @Override void superficie(boolean hay) { if (hay) enganchar(); else vuelve = true; }
    @Override void ventana(int w, int h) { this.w = w; this.h = h; mp.getVLCVout().setWindowSize(w, h); }
    @Override long posicion() { return reloj.va(ya()); }
    @Override long duracion() { return duracion > 0 ? duracion : Math.max(0, mp.getLength()); }
    @Override boolean andando() { return !acabado && mp.isPlaying(); }

    @Override void sigue() {
        if (acabado) { // terminado ya no admite saltos: se abre otra vez donde toque
            long a = reloj.va(ya());
            mp.stop();
            try { poner(a >= duracion() ? 0 : a); } catch (IOException e) { o.fallo(); return; }
        } else if (vuelve) mp.setTime(posicion());
        vuelve = false;
        if (!mp.isPlaying()) mp.play();
    }

    @Override void pausa() { if (mp.isPlaying()) mp.pause(); }
    @Override void ir(long ms) { reloj.poner(ms, ya()); if (!acabado) mp.setTime(ms); }
    @Override void saltar(long ms) { ir(ms); }
    @Override void callar(boolean si) { mp.setVolume(si ? 0 : 100); }
    @Override void audio(int i) { mp.setAudioTrack(pistas.get(i)); }

    @Override void soltar() {
        mp.setEventListener(null);
        mp.getVLCVout().detachViews();
        final ParcelFileDescriptor a = archivo;
        // Parar puede tardar: fuera del hilo principal para no congelar la pantalla
        new Thread() { @Override public void run() { mp.stop(); mp.release(); try { if (a != null) a.close(); } catch (IOException e) { /* ya estaba cerrado */ } } }.start();
    }

    private static long ya() { return SystemClock.elapsedRealtime(); }
}
