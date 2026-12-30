package es.ivan.hop;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;

/** Mira dentro de un vídeo: qué pistas trae, si Android sabe reproducirlas y cuándo se habla. */
final class Dentro {
    private Dentro() { }

    private static long ultimo = -1;
    private static List<Mkv.Pista> suyas;
    private static boolean conFrases;

    /** Pistas de un .mkv; vacío en otros formatos. Con frases, lee también los subtítulos que lleva. Recuerda el último vídeo. */
    static List<Mkv.Pista> pistas(Context c, long archivo, boolean frases) {
        synchronized (Dentro.class) { if (archivo == ultimo && (conFrases || !frases)) return suyas; }
        List<Mkv.Pista> r = new ArrayList<Mkv.Pista>();
        try {
            ParcelFileDescriptor p = c.getContentResolver().openFileDescriptor(Datos.uri(archivo), "r");
            if (p != null) {
                FileInputStream i = new ParcelFileDescriptor.AutoCloseInputStream(p);
                try { if (Mkv.es(i.getChannel())) { Mkv m = new Mkv(i.getChannel()); if (frases) m.frases(); r = m.pistas; } } finally { i.close(); }
            }
        } catch (IOException e) { r = new ArrayList<Mkv.Pista>(); }
        // Leer las frases de una peli grande puede llevar minutos: se hace sin cerrar el paso a quien solo quiere saber qué pistas hay
        if (Thread.currentThread().isInterrupted()) return r; // a medias no se recuerda
        synchronized (Dentro.class) { ultimo = archivo; suyas = r; conFrases = frases; }
        return r;
    }

    static boolean audioEspanol(Context c, long archivo) {
        MediaExtractor x = new MediaExtractor();
        try {
            x.setDataSource(c, Datos.uri(archivo), null);
            for (int i = 0; i < x.getTrackCount(); i++) { MediaFormat f = x.getTrackFormat(i); if (f.getString(MediaFormat.KEY_MIME).startsWith("audio/") && f.containsKey(MediaFormat.KEY_LANGUAGE) && f.getString(MediaFormat.KEY_LANGUAGE).matches("(es|spa|esp)([-_].*)?")) return true; }
        } catch (IOException e) { return false; }
        catch (RuntimeException e) { return false; }
        finally { x.release(); }
        return false;
    }

    /** Null si Android puede con este vídeo; si no, qué le falta. */
    static String pega(Context c, long archivo) {
        MediaExtractor x = new MediaExtractor();
        try {
            x.setDataSource(c, Datos.uri(archivo), null);
            MediaCodecList l = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            boolean video = false, audio = false, algunAudio = false;
            String que = "";
            for (int i = 0; i < x.getTrackCount(); i++) {
                MediaFormat f = x.getTrackFormat(i);
                String m = f.getString(MediaFormat.KEY_MIME);
                boolean puede = m.equals("audio/raw") || l.findDecoderForFormat(f) != null;
                if (m.startsWith("video/")) { video |= puede; if (!puede) que = "La imagen va en " + m.substring(6); }
                if (m.startsWith("audio/")) { algunAudio = true; audio |= puede; if (!puede && que.length() == 0) que = "El sonido va en " + nombre(m); }
            }
            // El lector de Android se salta las pistas que no conoce, como DTS: se compara con lo que dice el propio archivo
            if (!algunAudio) for (Mkv.Pista p : pistas(c, archivo, false)) if (p.tipo == 2) { algunAudio = true; que = "El sonido va en " + nombre(p.formato); }
            return video && (audio || !algunAudio) ? null : que.length() > 0 ? que : "No reconozco el formato";
        } catch (IOException e) { return "No se puede abrir"; }
        catch (RuntimeException e) { return "No se puede abrir"; }
        finally { x.release(); }
    }

    private static String nombre(String m) {
        m = m.toLowerCase(java.util.Locale.ROOT);
        return m.contains("eac3") ? "Dolby Digital Plus" : m.contains("ac3") ? "Dolby Digital" : m.contains("dts") ? "DTS" : m.contains("truehd") ? "Dolby TrueHD" : m.replaceFirst("^(audio/|a_)", "");
    }

    static final int PRISA = 4000; // milésimas que puede tardar en saber si un subtítulo va a tiempo

    /** Lo mismo que oír el vídeo entero, pero con unos trozos y en menos de cinco segundos. Primero con los subtítulos que lleve dentro; si no tiene, con el sonido. Null si no está claro. Lo que va mirando lo deja en vistas, para comparar otro subtítulo sin volver a mirar. */
    static Sincro.Ajuste deprisa(Context c, long archivo, List<Srt.Frase> sub, int menos, List<Sincro.Muestra> vistas) {
        if (!vistas.isEmpty()) {
            for (Sincro.Muestra m : vistas) { Sincro.Ajuste a = Sincro.buscar(m, sub); if (a != null) return a; }
            return null;
        }
        long tope = System.currentTimeMillis() + PRISA;
        try {
            ParcelFileDescriptor p = c.getContentResolver().openFileDescriptor(Datos.uri(archivo), "r");
            if (p != null) {
                FileInputStream i = new ParcelFileDescriptor.AutoCloseInputStream(p);
                try {
                    if (Mkv.es(i.getChannel())) {
                        Mkv k = new Mkv(i.getChannel());
                        boolean hay = false;
                        for (Mkv.Pista q : k.pistas) hay |= q.deTexto() && !q.forzados && q.numero != menos;
                        if (hay) {
                            Sincro.Muestra t = new Sincro.Muestra();
                            k.trozos(t, 8, tope - PRISA / 2);
                            for (Mkv.Pista q : k.pistas) if (q.deTexto() && !q.forzados && q.numero != menos && q.frases.size() > 25) {
                                Sincro.Muestra m = t.con(Sincro.habla(q.frases));
                                vistas.add(m);
                                Sincro.Ajuste a = Sincro.buscar(m, sub);
                                if (a != null) return a;
                            }
                        }
                    }
                } finally { i.close(); }
            }
        } catch (IOException e) { /* queda el sonido */ }
        if (Thread.currentThread().isInterrupted()) return null;
        Sincro.Muestra m = aTrozos(c, archivo, tope - 500);
        vistas.add(m);
        return Sincro.buscar(m, sub);
    }

    /** Cuatro a la vez, cada uno su parte del vídeo: descodificar solo el sonido va muy por encima de la velocidad normal. */
    private static Sincro.Muestra aTrozos(final Context c, final long archivo, final long tope) {
        final Sincro.Muestra m = new Sincro.Muestra();
        List<Thread> l = new ArrayList<Thread>();
        for (int i = 0; i < 4; i++) { final int cual = i; Thread t = new Thread() { @Override public void run() { oir(c, archivo, m, cual, tope); } }; t.start(); l.add(t); }
        try { for (Thread t : l) t.join(Math.max(1, tope + 300 - System.currentTimeMillis())); } catch (InterruptedException e) { for (Thread t : l) t.interrupt(); Thread.currentThread().interrupt(); }
        return m;
    }

    /** Descodifica el sonido entero, sin que suene, para saber cuándo se habla. Null si no se puede. */
    static boolean[] oir(Context c, long archivo) { return oir(c, archivo, null, 0, Long.MAX_VALUE); }

    private static boolean[] oir(Context c, long archivo, Sincro.Muestra m, int cual, long tope) {
        MediaExtractor x = new MediaExtractor();
        MediaCodec k = null;
        try {
            x.setDataSource(c, Datos.uri(archivo), null);
            MediaFormat f = null;
            for (int i = 0; i < x.getTrackCount() && f == null; i++) if (x.getTrackFormat(i).getString(MediaFormat.KEY_MIME).startsWith("audio/")) { f = x.getTrackFormat(i); x.selectTrack(i); }
            if (f == null) return null;
            long primero = -1, largo = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 0;
            if (m != null) { if (largo < 600000000L) return null; x.seekTo(largo / 4 * cual + largo / 16, MediaExtractor.SEEK_TO_CLOSEST_SYNC); }
            k = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            k.configure(f, null, null, 0);
            k.start();
            int canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT), quieto = 0;
            Sincro.Oido o = new Sincro.Oido(f.getInteger(MediaFormat.KEY_SAMPLE_RATE));
            MediaCodec.BufferInfo b = new MediaCodec.BufferInfo();
            boolean dado = false;
            while (quieto < 500) {
                if (m != null && System.currentTimeMillis() > tope) break;
                if (Thread.interrupted()) { Thread.currentThread().interrupt(); return null; }
                if (!dado) {
                    int e = k.dequeueInputBuffer(5000);
                    if (e >= 0) {
                        int n = x.readSampleData(k.getInputBuffer(e), 0);
                        if (n < 0) { k.queueInputBuffer(e, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); dado = true; }
                        else { k.queueInputBuffer(e, 0, n, x.getSampleTime(), 0); x.advance(); }
                    }
                }
                int s = k.dequeueOutputBuffer(b, 5000);
                if (s == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat g = k.getOutputFormat();
                    if (g.getInteger(MediaFormat.KEY_CHANNEL_COUNT) != canales || g.getInteger(MediaFormat.KEY_SAMPLE_RATE) != f.getInteger(MediaFormat.KEY_SAMPLE_RATE)) { canales = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT); o = new Sincro.Oido(g.getInteger(MediaFormat.KEY_SAMPLE_RATE)); }
                } else if (s >= 0) {
                    quieto = 0;
                    if (primero < 0 && b.size > 0) primero = b.presentationTimeUs / 1000;
                    if (m != null && b.presentationTimeUs / 1000 - primero > 420000) break; // siete minutos de cada parte bastan
                    ByteBuffer d = k.getOutputBuffer(s);
                    d.position(b.offset); d.limit(b.offset + b.size);
                    ShortBuffer w = d.order(ByteOrder.nativeOrder()).asShortBuffer();
                    // En 5.1 las voces van en el canal central, que es el tercero
                    while (w.remaining() >= canales) {
                        double v = 0;
                        for (int i = 0; i < canales; i++) { short z = w.get(); if (canales < 6) v += z / (double) canales; else if (i == 2) v = z; }
                        o.oir(v);
                    }
                    k.releaseOutputBuffer(s, false);
                    if ((b.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                } else quieto++;
            }
            boolean[] h = o.habla();
            if (m != null && primero >= 0 && h.length > 3000) m.meter(primero, h);
            return h;
        } catch (IOException e) { return null; }
        catch (RuntimeException e) { return null; }
        finally { if (k != null) k.release(); x.release(); }
    }
}
