package org.videolan.libvlc;

/** Hop coloca la imagen por su cuenta (Vlc.java) y no usa las pantallas de VLC. */
class VideoHelper {
    VideoHelper(MediaPlayer m, org.videolan.libvlc.util.VLCVideoLayout v, org.videolan.libvlc.util.DisplayManager d, boolean subtitulos, boolean textura) { }
    void attachViews() { }
    void release() { }
    void updateVideoSurfaces() { }
    void setVideoScale(MediaPlayer.ScaleType t) { }
    MediaPlayer.ScaleType getVideoScale() { return MediaPlayer.ScaleType.SURFACE_BEST_FIT; }
}
