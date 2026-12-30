package es.ivan.hop;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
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

    static final int BARRA = 11; // lo que ocupa la barra de progreso debajo, con su hueco

    /** Una portada o foto como las de la app, con la barra debajo si está empezada. Medidas en dp. Entera: sin recortar. Los libros, con esquinas rectas, lomo y canto. Sin imagen, la inicial. */
    static Bitmap tarjeta(Bitmap b, int ancho, int alto, String titulo, int tanto, boolean entera, boolean libro) {
        final float e = 2; // puntos por dp: nítido y lejos del límite de memoria de los widgets
        ancho = Math.max(40, ancho); alto = Math.max(40, alto);
        Bitmap r = Bitmap.createBitmap((int) (ancho * e), (int) (alto * e), Bitmap.Config.ARGB_8888);
        r.setDensity(320); // así Android la pinta justo a ese tamaño en dp
        Canvas c = new Canvas(r);
        c.setDensity(0); if (b != null) b.setDensity(0);
        c.scale(e, e);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float h = alto - (tanto > 0 ? BARRA : 0) - (libro ? 3 : 0), w = ancho - (libro ? 3 : 0), x = 0, y = 0;
        if (entera && b != null) {
            float k = Math.min(w / b.getWidth(), h / b.getHeight()), a = b.getWidth() * k, l = b.getHeight() * k;
            x = (w - a) / 2; y = (h - l) / 2; w = a; h = l;
        }
        RectF t = new RectF(x, y, x + w, y + h);
        float ra = libro ? 1 : 16;
        if (libro) { p.setColor(0x73101216); c.drawRect(x + 3, y + 3, x + w + 3, y + h + 3, p); p.setColor(0xFFF2F3EE); c.drawRect(x + 2, y + 2, x + w + 2, y + h + 2, p); }
        p.setColor(0xFF2B2F39);
        c.drawRoundRect(t, ra, ra, p);
        if (b != null) {
            BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float k = Math.max(w / b.getWidth(), h / b.getHeight());
            Matrix m = new Matrix();
            m.setScale(k, k);
            m.postTranslate(x + (w - b.getWidth() * k) / 2, y + (h - b.getHeight() * k) / 2);
            s.setLocalMatrix(m);
            p.setShader(s);
            c.drawRoundRect(t, ra, ra, p);
            p.setShader(null);
        } else if (titulo.length() > 0) {
            p.setColor(0xFFF2F3EE); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(48);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            c.drawText(titulo.substring(0, 1), x + w / 2, y + h / 2 + 17, p);
        }
        if (libro) {
            p.setShader(new LinearGradient(x, 0, x + w / 10, 0, new int[] { 0x47000000, 0x38FFFFFF, 0x33000000, 0 }, new float[] { 0, .3f, .6f, 1 }, Shader.TileMode.CLAMP));
            c.drawRect(x, y, x + w / 10, y + h, p);
            p.setShader(null);
        }
        if (tanto > 0) {
            float s = y + h + (libro ? 3 : 0) + BARRA - 4;
            p.setColor(0x33101216); c.drawRoundRect(new RectF(x, s, x + w, s + 4), 2, 2, p);
            p.setColor(0xFF101216); c.drawRoundRect(new RectF(x, s, x + Math.max(4, w * Math.min(100, tanto) / 100f), s + 4), 2, 2, p);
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
