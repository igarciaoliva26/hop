package es.ivan.hop;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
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

    /** Recorta a w x h y redondea las esquinas de la izquierda y de la derecha de arriba. Sin imagen, un fondo liso. */
    static Bitmap recortar(Bitmap b, int w, int h, float arribaIzq, float arribaDer, float abajoIzq) {
        Bitmap r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (b == null) p.setColor(0xFF2B2F39);
        else {
            BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float k = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
            Matrix m = new Matrix();
            m.setScale(k, k);
            m.postTranslate((w - b.getWidth() * k) / 2, (h - b.getHeight() * k) / 2);
            s.setLocalMatrix(m);
            p.setShader(s);
        }
        Path f = new Path();
        f.addRoundRect(new RectF(0, 0, w, h), new float[] { arribaIzq, arribaIzq, arribaDer, arribaDer, 0, 0, abajoIzq, abajoIzq }, Path.Direction.CW);
        new Canvas(r).drawPath(f, p);
        return r;
    }

    static Bitmap barra(int tanto, int color) {
        Bitmap r = Bitmap.createBitmap(200, 1, Bitmap.Config.ARGB_8888);
        for (int x = 0; x < 200; x++) r.setPixel(x, 0, x < tanto * 2 ? color : 0xFF3A3F4A);
        return r;
    }

    /** Los últimos siete días; el último es hoy. */
    static Bitmap semana(long[] ms, String[] letras, float dp) {
        Bitmap r = Bitmap.createBitmap((int) (140 * dp), (int) (50 * dp), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(r);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(11 * dp);
        p.setTypeface(Typeface.SANS_SERIF);
        long mayor = 1;
        for (long x : ms) mayor = Math.max(mayor, x);
        for (int i = 0; i < 7; i++) {
            float x = (3 + i * 20) * dp, alto = Math.max(3, 32f * ms[i] / mayor) * dp;
            p.setColor(i == 6 ? 0xFFF2F3EE : 0xFF6B7280);
            c.drawRoundRect(new RectF(x, 35 * dp - alto, x + 14 * dp, 35 * dp), 3 * dp, 3 * dp, p);
            p.setColor(0xFFA9AEB9);
            c.drawText(letras[i], x + 7 * dp, 47 * dp, p);
        }
        return r;
    }
}
