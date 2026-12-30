package es.ivan.hop;

import android.content.Context;
import android.media.MediaPlayer;
import android.media.AudioManager;
import android.net.Uri;
import android.view.SurfaceView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Lo que descodifica el vídeo. Hay dos: la de Android, que gasta menos, y la de VLC, que entiende todo lo demás. Desde el hilo principal. */
abstract class Maquina {
    interface Oyente {
        void listo();
        void fin();
        void fallo();
        /** Ya se ve el primer fotograma. */
        void imagen();
        /** Medidas de la imagen; los factores son lo que sobra por los bordes de lo descodificado. Con ceros se coloca sola. */
        void medidas(int ancho, int alto, float fx, float fy);
    }

    final Oyente o;
    /** Idiomas de las pistas de audio, en orden. */
    final List<String> idiomas = new ArrayList<String>();
    Maquina(Oyente o) { this.o = o; }

    abstract void abrir(Context c, Uri u, SurfaceView vista, SurfaceView encima, long desde) throws IOException;
    abstract void superficie(boolean hay);
    abstract void ventana(int w, int h);
    abstract long posicion();
    abstract long duracion();
    abstract boolean andando();
    abstract void sigue();
    abstract void pausa();
    abstract void ir(long ms);
    abstract void audio(int i);
    abstract void callar(boolean si);
    /** Salto rápido, al fotograma completo de antes: para empezar sin esperar. */
    abstract void saltar(long ms);
    abstract void soltar();

    static final class DeAndroid extends Maquina {
        private final MediaPlayer mp = new MediaPlayer();
        private final List<Integer> pistas = new ArrayList<Integer>();
        private SurfaceView vista;
        private long desde;

        DeAndroid(Oyente o) { super(o); }

        @Override void abrir(Context c, Uri u, SurfaceView v, SurfaceView encima, long ms) throws IOException {
            vista = v; desde = ms;
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() { @Override public void onPrepared(MediaPlayer m) { preparado(); } });
            mp.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener() { @Override public void onVideoSizeChanged(MediaPlayer m, int w, int h) { o.medidas(w, h, 1, 1); } });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { @Override public void onCompletion(MediaPlayer m) { o.fin(); } });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() { @Override public boolean onError(MediaPlayer m, int q, int e) { o.fallo(); return true; } });
            mp.setOnInfoListener(new MediaPlayer.OnInfoListener() { @Override public boolean onInfo(MediaPlayer m, int q, int e) { if (q == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) o.imagen(); return false; } });
            mp.setDisplay(v.getHolder());
            mp.setDataSource(c, u);
            mp.prepareAsync();
        }

        private void preparado() {
            try {
                MediaPlayer.TrackInfo[] t = mp.getTrackInfo();
                for (int i = 0; i < t.length; i++) if (t[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) { idiomas.add(t[i].getLanguage()); pistas.add(i); }
            } catch (RuntimeException e) { /* sin lista de pistas se oye la primera */ }
            if (desde > 0) saltar(desde);
            o.listo();
        }

        @Override void superficie(boolean hay) { mp.setDisplay(hay ? vista.getHolder() : null); }
        @Override void ventana(int w, int h) { }
        @Override long posicion() { return mp.getCurrentPosition(); }
        @Override long duracion() { return mp.getDuration(); }
        @Override boolean andando() { return mp.isPlaying(); }
        @Override void sigue() { mp.start(); }
        @Override void pausa() { if (mp.isPlaying()) mp.pause(); }
        @Override void ir(long ms) {
            // El salto exacto existe desde Android 8 y aquí se compila contra uno anterior; 3 es SEEK_CLOSEST
            try { MediaPlayer.class.getMethod("seekTo", long.class, int.class).invoke(mp, ms, 3); }
            catch (ReflectiveOperationException e) { mp.seekTo((int) ms); }
        }
        @Override void saltar(long ms) { mp.seekTo((int) ms); } // sin modo va al fotograma completo anterior
        @Override void callar(boolean si) { mp.setVolume(si ? 0 : 1, si ? 0 : 1); }
        @Override void audio(int i) { mp.selectTrack(pistas.get(i)); }
        @Override void soltar() { mp.release(); }
    }
}
