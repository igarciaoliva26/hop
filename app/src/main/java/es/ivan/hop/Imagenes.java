package es.ivan.hop;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.provider.MediaStore;

import java.io.File;

final class Imagenes {
    private Imagenes() { }

    /** Un fotograma del propio vídeo, para cuando no hay portada. */
    @SuppressWarnings("deprecation") // la alternativa solo existe desde Android 10
    static Bitmap de(Context c, long archivo) {
        try {
            return MediaStore.Video.Thumbnails.getThumbnail(c.getContentResolver(), archivo, MediaStore.Video.Thumbnails.MINI_KIND, null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static Bitmap archivo(File f) { return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null; }

    /** Una portada o foto como las de la app: esquinas redondas y, si está empezado, la barra encima. Medidas en dp. Sin imagen, la inicial. */
    static Bitmap tarjeta(Bitmap b, int ancho, int alto, String titulo, int tanto, int color) {
        final float e = 2; // puntos por dp: nítido y lejos del límite de memoria de los widgets
        ancho = Math.max(40, ancho); alto = Math.max(40, alto);
        Bitmap r = Bitmap.createBitmap((int) (ancho * e), (int) (alto * e), Bitmap.Config.ARGB_8888);
        r.setDensity(320); // así Android la pinta justo a ese tamaño en dp
        Canvas c = new Canvas(r);
        c.setDensity(0); if (b != null) b.setDensity(0);
        c.scale(e, e);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColor(0xFF2B2F39);
        RectF t = new RectF(0, 0, ancho, alto);
        c.drawRoundRect(t, 16, 16, p);
        if (b != null) {
            BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float k = Math.max(ancho / (float) b.getWidth(), alto / (float) b.getHeight());
            Matrix m = new Matrix();
            m.setScale(k, k);
            m.postTranslate((ancho - b.getWidth() * k) / 2, (alto - b.getHeight() * k) / 2);
            s.setLocalMatrix(m);
            p.setShader(s);
            c.drawRoundRect(t, 16, 16, p);
            p.setShader(null);
        } else if (titulo.length() > 0) {
            p.setColor(0xFFF2F3EE); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(48);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            c.drawText(titulo.substring(0, 1), ancho / 2f, alto / 2f + 17, p);
        }
        if (tanto > 0) {
            p.setColor(0xFF101216); c.drawRoundRect(new RectF(8, alto - 14, ancho - 8, alto - 8), 3, 3, p);
            p.setColor(color); c.drawRoundRect(new RectF(8, alto - 14, 8 + Math.max(6, (ancho - 16) * Math.min(100, tanto) / 100f), alto - 8), 3, 3, p);
        }
        return r;
    }

    /** Cuánto ocupa un título, en dp, con la letra estrecha del widget. */
    static float largo(String s, int letra) { Paint p = new Paint(); p.setTextSize(letra); p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD)); return p.measureText(s); }

    /** La barra de hoy, un trozo por categoría. */
    static Bitmap reparto(long[] por, int[] colores) {
        final int w = 960, h = 36, hueco = 9;
        Bitmap r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(r);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        long total = 0; int n = 0;
        for (long x : por) { total += x; if (x > 0) n++; }
        if (total == 0) { p.setColor(0xFF2B2F39); c.drawRoundRect(new RectF(0, 0, w, h), 15, 15, p); return r; }
        float x = 0;
        for (int i = 0; i < por.length; i++) if (por[i] > 0) {
            float a = (w - hueco * (n - 1f)) * por[i] / total;
            p.setColor(colores[i]); c.drawRoundRect(new RectF(x, 0, x + a, h), 15, 15, p);
            x += a + hueco;
        }
        return r;
    }
}
