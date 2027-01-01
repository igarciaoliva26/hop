package es.ivan.hop;

import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Un cómic en PDF. Lo abre el propio Android; cada página se le da al lector como imagen, igual que las de un .cbz. */
final class Pdf {
    private final PdfRenderer r;
    /** El lector vuelve a pedir la de delante y la de detrás en cada paso: las últimas se guardan hechas. */
    private final LinkedHashMap<Integer, byte[]> hechas = new LinkedHashMap<Integer, byte[]>(16, .75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> e) { return size() > 6; } };

    static boolean es(String n) { return n.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"); }

    Pdf(ParcelFileDescriptor p) throws IOException {
        PdfRenderer x = null;
        try { x = new PdfRenderer(p); }
        catch (SecurityException e) { throw new IOException("tiene contraseña"); }
        catch (RuntimeException e) { throw new IOException("el PDF está dañado"); }
        finally { if (x == null) p.close(); }
        r = x;
    }

    synchronized int paginas() { return r.getPageCount(); }

    /** Android solo deja tener una página abierta a la vez: las demás esperan. */
    synchronized byte[] leer(int n) throws IOException {
        if (n < 0 || n >= r.getPageCount()) throw new IOException("no hay página " + n);
        byte[] ya = hechas.get(n);
        if (ya != null) return ya;
        PdfRenderer.Page p = null;
        Bitmap b = null;
        try {
            p = r.openPage(n);
            int[] m = medida(p.getWidth(), p.getHeight());
            b = Bitmap.createBitmap(m[0], m[1], Bitmap.Config.ARGB_8888);
            b.eraseColor(0xffffffff); // el papel no viene pintado
            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 20);
            b.compress(Bitmap.CompressFormat.JPEG, 90, o);
            hechas.put(n, ya = o.toByteArray());
            return ya;
        } catch (RuntimeException e) { throw new IOException("la página está dañada"); }
        catch (OutOfMemoryError e) { throw new IOException("la página es demasiado grande"); }
        finally { if (p != null) p.close(); if (b != null) b.recycle(); }
    }

    synchronized void cerrar() { r.close(); }

    /** El PDF no dice los píxeles. 1600 de ancho se ven nítidos aunque amplíes; una doble página lleva más y una tira muy larga, lo que quepa. */
    static int[] medida(int w, int h) {
        w = Math.max(1, w); h = Math.max(1, h);
        double k = (w > h ? 2400.0 : 1600.0) / w, tope = Math.sqrt(9e6 / ((double) w * h));
        k = Math.min(k, tope);
        return new int[] { Math.max(1, (int) Math.round(w * k)), Math.max(1, (int) Math.round(h * k)) };
    }
}
