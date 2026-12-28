package es.ivan.hop;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Como la pestaña Hoy: lo último en grande, las demás categorías debajo y lo que llevas hoy. */
public final class Widget extends AppWidgetProvider {
    private static final String OTRA = "es.ivan.hop.OTRA";
    static final String[] CATEGORIAS = { "serie", "anime", "peli", "manga" }, NOMBRES = { "Series", "Anime", "Pelis", "Manga y cómic", "Libros" };
    static final int[] COLORES = { 0xFFF6E36F, 0xFFFFB3A8, 0xFF8FC7F5, 0xFFA6E5CB, 0xFFC9B8F5 };
    private static final int[] PASTILLAS = { R.drawable.p_serie, R.drawable.p_anime, R.drawable.p_peli, R.drawable.p_manga, R.drawable.p_libro },
            TARJETAS = { R.drawable.c_serie, R.drawable.c_anime, R.drawable.c_peli, R.drawable.c_manga, R.drawable.c_libro }, PALOS = { R.drawable.palo_serie, R.drawable.palo_anime, R.drawable.palo_peli, R.drawable.palo_manga, R.drawable.palo_libro };

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { aparte(c, true, null); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { aparte(c, false, null); }

    @Override public void onReceive(Context c, Intent i) {
        if (OTRA.equals(i.getAction())) aparte(c, false, i);
        else super.onReceive(c, i);
    }

    /** Leer la base de datos y las imágenes no puede hacerse en el hilo de Android que llama aquí. */
    private void aparte(final Context c, final boolean releer, final Intent i) {
        final BroadcastReceiver.PendingResult r = goAsync();
        new Thread() {
            @Override public void run() {
                try {
                    if (i != null) pulsado(c, i);
                    if (releer) new Fuentes(c).actualizar();
                    pintar(c);
                } finally { if (r != null) r.finish(); }
            }
        }.start();
    }

    private static void pulsado(Context c, Intent i) {
        SharedPreferences a = c.getSharedPreferences("widget", Context.MODE_PRIVATE);
        String k = i.getStringExtra("cual");
        a.edit().putInt(k, a.getInt(k, 0) + 1).putLong(k + "_dia", hoy()).apply();
    }

    private static long hoy() { Calendar k = Calendar.getInstance(); return k.get(Calendar.YEAR) * 1000L + k.get(Calendar.DAY_OF_YEAR); }

    static void actualizar(final Context c) { new Thread() { @Override public void run() { pintar(c.getApplicationContext()); } }.start(); }

    private static synchronized void pintar(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, Widget.class));
        if (ids.length == 0) return;
        Datos.Foto x = Datos.de(c).foto();
        for (int id : ids) {
            Bundle o = m.getAppWidgetOptions(id);
            m.updateAppWidget(id, vistas(c, x, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 360), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 600)));
        }
    }

    /** Una categoría: lo que tienes a medias en ella, una propuesta o el botón de pedirla. */
    private static final class Hueco {
        int color, tanto;
        String cat, titulo, grupo, uno, dos = ""; // el detalle, en dos trozos: van en dos líneas o seguidos
        long ultima, archivo = -1;
        boolean otra, recomendar;
        PendingIntent abre;
        String seguido() { return dos.length() == 0 ? uno : uno.length() == 0 ? dos : uno + ", " + dos; }
        String partido() { return dos.length() == 0 ? uno : uno.length() == 0 ? dos : uno + "\n" + dos; }
        boolean lee() { return color > 2; }
    }

    /** Primero lo que tienes a medias, de lo más reciente a lo más antiguo; luego lo demás. Lo que no tiene nada no ocupa sitio. */
    private static List<Hueco> huecos(Context c, Datos.Foto x) {
        List<Hueco> r = new ArrayList<Hueco>();
        SharedPreferences a = c.getSharedPreferences("widget", Context.MODE_PRIVATE);
        for (int i = 0; i < 3; i++) {
            Obra o = null; int sinVer = 0;
            for (Obra q : x.obras) {
                if (!q.tipo.equals(CATEGORIAS[i]) || q.sig == null || q.abandonada > 0) continue;
                if (q.ultima == 0) sinVer++; else if (o == null || q.ultima > o.ultima) o = q;
            }
            Hueco h = new Hueco();
            h.color = i; h.cat = NOMBRES[i];
            if (o != null) h.ultima = o.ultima;
            else if (sinVer == 0) continue;
            else if (a.getInt(CATEGORIAS[i], 0) > 0 && a.getLong(CATEGORIAS[i] + "_dia", 0) == hoy()) { o = sugerida(c, x.obras, CATEGORIAS[i], a.getInt(CATEGORIAS[i], 0) - 1); h.otra = sinVer > 1; h.cat = "Te propongo"; }
            if (o == null) { h.recomendar = true; h.titulo = "Nada a medias"; h.uno = "Tienes " + sinVer + " sin ver"; }
            else poner(c, h, o);
            r.add(h);
        }
        for (int i = 3; i < 5; i++) {
            Datos.Leyendo l = null;
            for (Datos.Leyendo q : x.leyendo) if (libro(q) == (i == 4) && q.ultima > 0 && q.hecho < q.total && (l == null || q.ultima > l.ultima)) l = q;
            if (l == null) continue;
            Hueco h = new Hueco();
            h.color = i; h.cat = i == 4 ? "Libros" : "Manga"; h.ultima = l.ultima; h.titulo = l.titulo; h.grupo = grupo(l); h.abre = leer(c, h.grupo);
            h.tanto = l.total == 0 ? 0 : l.hecho * 100 / l.total;
            String[] p = l.detalle.split(", ", 2);
            h.uno = p[0]; if (p.length > 1) h.dos = p[1];
            r.add(h);
        }
        Collections.sort(r, new Comparator<Hueco>() { @Override public int compare(Hueco p, Hueco q) { return p.ultima != q.ultima ? q.ultima > p.ultima ? 1 : -1 : (p.abre == null ? 1 : 0) - (q.abre == null ? 1 : 0); } });
        return r;
    }

    private static void poner(Context c, Hueco h, Obra o) {
        Ficha f = o.sig.f;
        h.titulo = o.titulo; h.grupo = o.grupo; h.archivo = f.archivo; h.abre = ver(c, f.archivo);
        h.tanto = f.empezado() ? f.porcentaje() : 0;
        h.uno = f.episodio() ? f.etiqueta() : "";
        if (f.duracion > 0) h.dos = f.empezado() ? "quedan " + corto(f.queda()) : corto(f.duracion);
    }

    /** "1 h 12" en vez de "1 h 12 min", para que no se parta en dos líneas. */
    private static String corto(long ms) { return Textos.tiempo(ms).replaceFirst("( h \\d+) min$", "$1"); }

    private static RemoteViews vistas(Context c, Datos.Foto x, int ancho, int alto) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_marco);
        PendingIntent app = PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class), PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.hoy, app);
        List<Hueco> l = huecos(c, x);
        if (!l.isEmpty() && l.get(0).recomendar) { // aún no has empezado nada: arriba va una propuesta, no un botón
            Obra o = sugerida(c, x.obras, null, 0);
            for (Hueco h : l) if (o != null && CATEGORIAS[h.color].equals(o.tipo)) { l.remove(h); h.recomendar = false; h.cat = "Para empezar"; poner(c, h, o); l.add(0, h); break; }
        }
        // Qué cabe, por orden de importancia. La tarjeta grande se queda con lo que sobra
        int n = l.size(), queda = alto - 16;
        boolean par = n > 2 && queda - 148 >= 130; if (par) queda -= 148;
        boolean dia = queda - 100 >= 130; if (dia) queda -= 100;
        boolean fila = (n == 2 || n > 3 && par) && queda - 76 >= 130; if (fila) queda -= 76;
        v.setViewVisibility(R.id.par, par ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.hoy, dia ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.filas, fila ? View.VISIBLE : View.GONE);
        for (int id : new int[] { R.id.grande, R.id.par1, R.id.par2, R.id.filas }) v.removeAllViews(id);
        v.addView(R.id.grande, n == 0 ? vacio(c, app) : grande(c, l.get(0), ancho - 16, queda));
        if (par) { v.addView(R.id.par1, chica(c, l.get(1), R.layout.w_medio)); v.addView(R.id.par2, chica(c, l.get(2), R.layout.w_medio)); }
        if (fila) v.addView(R.id.filas, chica(c, l.get(n == 2 ? 1 : 3), R.layout.w_fila));
        if (dia) hoy(v, x.ratos);
        return v;
    }

    private static RemoteViews vacio(Context c, PendingIntent app) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_medio);
        v.setInt(R.id.tarjeta, "setBackgroundResource", R.drawable.caja);
        v.setTextViewText(R.id.cat, "Hop"); v.setTextColor(R.id.cat, 0xFFB9BDC7);
        v.setTextViewText(R.id.titulo, "Aún no hay nada"); v.setTextColor(R.id.titulo, 0xFFF2F3EE);
        v.setTextViewText(R.id.detalle, "Toca para elegir tus carpetas"); v.setTextColor(R.id.detalle, 0xFFB9BDC7);
        for (int id : new int[] { R.id.play, R.id.recomendar, R.id.otra }) v.setViewVisibility(id, View.GONE);
        v.setOnClickPendingIntent(R.id.tarjeta, app);
        return v;
    }

    /** Con sitio y foto apaisada, la foto arriba. Si no, la portada a la izquierda. */
    private static RemoteViews grande(Context c, Hueco h, int w, int alto) {
        Bitmap b = h.lee() || alto < 230 ? null : Imagenes.archivo(Catalogo.imagen(c, "fondos", h.grupo));
        boolean foto = b != null;
        RemoteViews v = new RemoteViews(c.getPackageName(), foto ? R.layout.w_foto : R.layout.w_portada);
        if (foto) v.setImageViewBitmap(R.id.imagen, Imagenes.tarjeta(b, w - 16, alto - 16 - 86, h.titulo, h.tanto, COLORES[h.color]));
        else {
            b = Imagenes.archivo(Catalogo.imagen(c, "portadas", h.grupo));
            if (b == null && h.archivo >= 0) b = Imagenes.de(c, h.archivo);
            int pw = Math.round(Math.min((alto - 20) / 1.45f, w / (alto > 290 ? 2 : 2.5f)));
            v.setImageViewBitmap(R.id.imagen, Imagenes.tarjeta(b, pw, Math.min(alto - 20, Math.round(pw * (alto > 290 ? 1.7f : 1.45f))), h.titulo, h.tanto, COLORES[h.color]));
            v.setInt(R.id.titulo, "setMaxLines", alto < 165 ? 1 : alto < 230 ? 2 : 4);
        }
        v.setTextViewText(R.id.cat, h.cat.equals("Para empezar") ? h.cat : h.lee() ? "Sigue leyendo" : "Sigue viendo");
        v.setTextViewText(R.id.titulo, h.titulo);
        v.setTextViewText(R.id.detalle, foto ? h.seguido() : h.partido());
        v.setInt(R.id.tarjeta, "setBackgroundResource", TARJETAS[h.color]);
        boton(v, h);
        return v;
    }

    private static void boton(RemoteViews v, Hueco h) {
        v.setImageViewResource(R.id.play, h.lee() ? R.drawable.i_libro : R.drawable.i_play_claro);
        v.setInt(R.id.play, "setColorFilter", COLORES[h.color]);
        v.setOnClickPendingIntent(R.id.play, h.abre);
        v.setOnClickPendingIntent(R.id.tarjeta, h.abre);
    }

    /** Las del medio van en su color; la fila de abajo, en gris con el palo de color, como en la app. */
    private static RemoteViews chica(Context c, Hueco h, int cual) {
        RemoteViews v = new RemoteViews(c.getPackageName(), cual);
        boolean fila = cual == R.layout.w_fila, claro = fila || h.abre == null;
        if (fila) v.setInt(R.id.palo, "setBackgroundResource", PALOS[h.color]);
        else {
            v.setTextViewText(R.id.cat, h.cat);
            v.setTextColor(R.id.cat, claro ? COLORES[h.color] : 0xFF101216);
            v.setTextColor(R.id.titulo, claro ? 0xFFF2F3EE : 0xFF101216);
            v.setTextColor(R.id.detalle, claro ? 0xFFB9BDC7 : 0xFF101216);
            v.setInt(R.id.tarjeta, "setBackgroundResource", claro ? R.drawable.caja : TARJETAS[h.color]);
        }
        v.setTextViewText(R.id.titulo, fila && h.recomendar ? NOMBRES[h.color] : h.titulo);
        if (!fila) v.setInt(R.id.titulo, "setMaxLines", h.recomendar ? 1 : 2);
        v.setTextViewText(R.id.detalle, fila ? (h.otra ? h.cat + ". " : "") + h.seguido() : h.partido());
        v.setInt(R.id.recomendar, "setBackgroundResource", PASTILLAS[h.color]);
        v.setInt(R.id.otra, "setColorFilter", claro ? 0xFFF2F3EE : 0xFF101216);
        v.setViewVisibility(R.id.recomendar, h.recomendar ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.otra, h.otra ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.play, h.abre == null ? View.GONE : View.VISIBLE);
        if (h.recomendar || h.otra) {
            String k = CATEGORIAS[h.color];
            PendingIntent pide = PendingIntent.getBroadcast(c, 0, new Intent(c, Widget.class).setAction(OTRA).setData(Uri.parse("hop:otra/" + k)).putExtra("cual", k), PendingIntent.FLAG_IMMUTABLE);
            v.setOnClickPendingIntent(R.id.recomendar, pide);
            v.setOnClickPendingIntent(R.id.otra, pide);
        }
        if (h.abre != null) boton(v, h);
        return v;
    }

    /** Lo que llevas hoy, repartido por categorías, y el total de los últimos siete días. */
    private static void hoy(RemoteViews v, List<Datos.Rato> ratos) {
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        long hoy = k.getTimeInMillis(), total = 0, semana = 0;
        k.add(Calendar.DAY_OF_YEAR, -6);
        long[] por = new long[5];
        for (Datos.Rato r : ratos) {
            if (r.inicio < k.getTimeInMillis()) continue;
            semana += r.duro;
            if (r.inicio < hoy) continue;
            total += r.duro;
            for (int i = 0; i < 5; i++) if (r.categoria.equals(i < 4 ? CATEGORIAS[i] : "libro")) por[i] += r.duro;
        }
        v.setTextViewText(R.id.horas, (total == 0 ? "0 min" : Textos.tiempo(total)) + " hoy");
        v.setTextViewText(R.id.semana, semana == 0 ? "" : Textos.tiempo(semana) + " en 7 días");
        v.setImageViewBitmap(R.id.reparto, Imagenes.reparto(por, COLORES));
        SpannableStringBuilder s = new SpannableStringBuilder();
        for (int i = 0; i < 5; i++) if (por[i] > 0) {
            int de = s.length();
            s.append(de > 0 ? "    " : "").append(NOMBRES[i].split(" ")[0]).append(" ").append(Textos.tiempo(por[i]).replaceFirst(" min$", ""));
            s.setSpan(new ForegroundColorSpan(COLORES[i]), de, s.length(), 0);
        }
        v.setTextViewText(R.id.leyenda, s.length() == 0 ? "Aún no has visto ni leído nada hoy" : s);
    }

    /** Algo del móvil sin empezar, por puntos: lo que sueles ver a esta hora y lo recién añadido. Null si no hay. */
    private static Obra sugerida(Context c, List<Obra> obras, String tipo, int vuelta) {
        java.util.ArrayList<Obra> l = new java.util.ArrayList<Obra>();
        for (Obra o : obras) if (o.sig != null && o.abandonada == 0 && o.ultima == 0 && (tipo == null || o.tipo.equals(tipo))) l.add(o);
        if (l.isEmpty()) return null;
        java.util.Collections.sort(l, new java.util.Comparator<Obra>() { @Override public int compare(Obra a, Obra b) { return Double.compare(b.puntos, a.puntos); } });
        return l.get(vuelta % l.size());
    }

    private static PendingIntent ver(Context c, long archivo) { return PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class).setData(Uri.parse("hop:ver/" + archivo)).putExtra("ver", archivo), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); }
    private static boolean libro(Datos.Leyendo l) { return l.categoria.equals("libro"); }
    private static String grupo(Datos.Leyendo l) { return libro(l) ? Lecturas.grupoLibro(l.titulo) : Catalogo.manga(l.titulo); }
    /** Abre el lector por donde ibas. */
    private static PendingIntent leer(Context c, String grupo) {
        return PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class).setData(Uri.parse("hop:leer/" + Uri.encode(grupo))).putExtra("leer", grupo), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
