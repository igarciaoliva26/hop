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
import android.view.View;
import android.widget.RemoteViews;

import java.util.Calendar;
import java.util.List;

/** Lo último visto en grande, el resto de categorías en pequeño y las horas de la semana. */
public final class Widget extends AppWidgetProvider {
    private static final String OTRA = "es.ivan.hop.OTRA", VISTO = "es.ivan.hop.VISTO";
    static final String[] CATEGORIAS = { "serie", "anime", "peli", "manga" }, NOMBRES = { "Series", "Anime", "Pelis", "Manga y cómic" };
    static final int[] COLORES = { 0xFFE8FF3A, 0xFFFF8A5C, 0xFF7CC4FF, 0xFFB79CFF };
    private static final int[] PASTILLAS = { R.drawable.p_serie, R.drawable.p_anime, R.drawable.p_peli, R.drawable.p_manga };

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { aparte(c, true, null); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { aparte(c, false, null); }

    @Override public void onReceive(Context c, Intent i) {
        if (OTRA.equals(i.getAction()) || VISTO.equals(i.getAction())) aparte(c, false, i);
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
        if (VISTO.equals(i.getAction())) {
            Ficha f = Datos.de(c).buscar(i.getLongExtra("archivo", -1));
            if (f != null) Datos.de(c).marcar(f, true);
        } else {
            SharedPreferences a = c.getSharedPreferences("widget", Context.MODE_PRIVATE);
            String k = i.getStringExtra("cual");
            a.edit().putInt(k, a.getInt(k, 0) + 1).putLong(k + "_dia", hoy()).apply();
        }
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

    private static RemoteViews vistas(Context c, Datos.Foto x, int ancho, int alto) {
        float dp = c.getResources().getDisplayMetrics().density;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_marco);
        v.setOnClickPendingIntent(R.id.semana_caja, PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class), PendingIntent.FLAG_IMMUTABLE));

        // Lo último: el título con historial más reciente que se puede seguir ahora mismo
        Obra obra = null;
        for (Obra q : x.obras) if (q.sig != null && q.abandonada == 0 && q.ultima > 0 && (obra == null || q.ultima > obra.ultima)) obra = q;
        Datos.Leyendo leo = null;
        for (Datos.Leyendo l : x.leyendo) if (l.categoria.equals("manga") && l.hecho < l.total && (leo == null || l.ultima > leo.ultima)) leo = l;
        boolean manga = leo != null && (obra == null || leo.ultima > obra.ultima);
        boolean primeraVez = obra == null && !manga;
        if (primeraVez) obra = sugerida(c, x.obras, null, 0);

        int filas = 0, grande = -1;
        v.removeAllViews(R.id.filas);
        for (int i = 0; i < 4; i++) {
            if (manga ? i == 3 : obra != null && CATEGORIAS[i].equals(obra.tipo)) { grande = i; continue; }
            RemoteViews f = fila(c, x, i, dp);
            if (f != null) { v.addView(R.id.filas, f); filas++; }
        }
        if (grande < 0) {
            v.setTextViewText(R.id.cat, "Hop");
            v.setTextColor(R.id.cat, 0xFFB9BDC7);
            v.setTextViewText(R.id.titulo, "Aún no hay nada");
            v.setTextViewText(R.id.detalle, "Toca para elegir tus carpetas");
            v.setViewVisibility(R.id.visto, View.GONE);
            v.setViewVisibility(R.id.seguir, View.GONE);
            v.setViewVisibility(R.id.imagen, View.GONE);
            v.setViewVisibility(R.id.barra, View.GONE);
            v.setOnClickPendingIntent(R.id.grande, PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class), PendingIntent.FLAG_IMMUTABLE));
        } else {
            v.setTextViewText(R.id.cat, (primeraVez ? "Para empezar · " : "") + NOMBRES[grande]);
            v.setTextColor(R.id.cat, COLORES[grande]);
            v.setInt(R.id.seguir, "setBackgroundResource", PASTILLAS[grande]);
            int w = Math.max(120, ancho - 24), h = Math.max(90, alto - 24 - 77 - 10 - filas * 88 - 64); // lo que sobra
            Bitmap b; int tanto; PendingIntent abre;
            if (manga) {
                b = Imagenes.archivo(Catalogo.imagen(c, "portadas", Catalogo.manga(leo.titulo)));
                tanto = leo.total == 0 ? 0 : leo.hecho * 100 / leo.total;
                abre = leer(c);
                v.setTextViewText(R.id.titulo, leo.titulo);
                v.setTextViewText(R.id.detalle, leo.detalle);
                v.setViewVisibility(R.id.visto, View.GONE);
            } else {
                b = Imagenes.archivo(Catalogo.imagen(c, "fondos", obra.grupo));
                if (b == null) b = Imagenes.de(c, obra.sig.f.archivo);
                tanto = obra.sig.f.empezado() ? obra.sig.f.porcentaje() : 0;
                abre = ver(c, obra.sig.f.archivo);
                v.setTextViewText(R.id.titulo, obra.titulo);
                v.setTextViewText(R.id.detalle, Textos.detalle(obra.sig));
                v.setViewVisibility(R.id.visto, View.VISIBLE);
                v.setOnClickPendingIntent(R.id.visto, PendingIntent.getBroadcast(c, 0, new Intent(c, Widget.class).setAction(VISTO)
                        .setData(Uri.parse("hop:visto/" + obra.sig.f.archivo)).putExtra("archivo", obra.sig.f.archivo), PendingIntent.FLAG_IMMUTABLE));
            }
            // Límite de memoria de los widgets: la foto grande va a 1,5 puntos por dp
            v.setImageViewBitmap(R.id.imagen, Imagenes.recortar(b, w * 3 / 2, h * 3 / 2, 27, 27, 0));
            v.setImageViewBitmap(R.id.barra, Imagenes.barra(tanto, COLORES[grande]));
            v.setOnClickPendingIntent(R.id.grande, abre);
            v.setOnClickPendingIntent(R.id.seguir, abre);
        }

        long[] dias = new long[7];
        String[] letras = new String[7];
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        long fin = Long.MAX_VALUE, total = 0;
        for (int i = 6; i >= 0; i--) {
            long d = k.getTimeInMillis();
            letras[i] = "DLMXJVS".substring(k.get(Calendar.DAY_OF_WEEK) - 1, k.get(Calendar.DAY_OF_WEEK));
            for (Datos.Rato r : x.ratos) if (r.inicio >= d && r.inicio < fin) dias[i] += r.duro;
            total += dias[i];
            fin = d;
            k.add(Calendar.DAY_OF_YEAR, -1);
        }
        v.setTextViewText(R.id.horas, total == 0 ? "0 min" : Textos.tiempo(total));
        v.setImageViewBitmap(R.id.semana, Imagenes.semana(dias, letras, Math.min(2.5f, dp)));
        return v;
    }

    /** Una categoría en pequeño: lo que tienes a medias en ella o, si no hay nada, el botón de recomendar. */
    private static RemoteViews fila(Context c, Datos.Foto x, int i, float dp) {
        String cat = CATEGORIAS[i];
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_fila);
        v.setTextViewText(R.id.cat, NOMBRES[i]);
        v.setTextColor(R.id.cat, COLORES[i]);
        v.setInt(R.id.play, "setColorFilter", COLORES[i]);
        v.setInt(R.id.recomendar, "setBackgroundResource", PASTILLAS[i]);
        Bitmap b = null; int tanto = 0; PendingIntent abre = null; String t = "Nada a medias", d;
        boolean otra = false, recomendar = false;
        if (cat.equals("manga")) {
            Datos.Leyendo l = null;
            for (Datos.Leyendo q : x.leyendo) if (q.categoria.equals(cat) && q.hecho < q.total && (l == null || q.ultima > l.ultima)) l = q;
            if (l == null) { d = "Toca para abrir Mihon"; abre = leer(c); }
            else {
                t = l.titulo; d = l.detalle; tanto = l.total == 0 ? 0 : l.hecho * 100 / l.total; abre = leer(c);
                b = Imagenes.archivo(Catalogo.imagen(c, "portadas", Catalogo.manga(l.titulo)));
            }
        } else {
            Obra o = null;
            int sinVer = 0;
            for (Obra q : x.obras) {
                if (!q.tipo.equals(cat) || q.sig == null || q.abandonada > 0) continue;
                if (q.ultima == 0) sinVer++;
                else if (o == null || q.ultima > o.ultima) o = q;
            }
            SharedPreferences a = c.getSharedPreferences("widget", Context.MODE_PRIVATE);
            if (o == null && a.getInt(cat, 0) > 0 && a.getLong(cat + "_dia", 0) == hoy()) { o = sugerida(c, x.obras, cat, a.getInt(cat, 0) - 1); otra = o != null && sinVer > 1; }
            if (o == null) { d = sinVer == 0 ? "No tienes nada sin ver" : "Tienes " + sinVer + " sin ver"; recomendar = sinVer > 0; }
            else {
                t = o.titulo; d = Textos.detalle(o.sig); abre = ver(c, o.sig.f.archivo);
                if (o.sig.f.empezado()) tanto = o.sig.f.porcentaje();
                b = Imagenes.archivo(Catalogo.imagen(c, "portadas", o.grupo));
                if (b == null) b = Imagenes.de(c, o.sig.f.archivo);
            }
        }
        v.setTextViewText(R.id.titulo, t);
        v.setTextColor(R.id.titulo, abre == null ? 0xFFB9BDC7 : 0xFFF2F3EE);
        v.setTextViewText(R.id.detalle, d);
        v.setImageViewBitmap(R.id.imagen, Imagenes.recortar(b, (int) (52 * dp), (int) (80 * dp), 18 * dp, 0, 18 * dp));
        v.setViewVisibility(R.id.barra, tanto > 0 ? View.VISIBLE : View.GONE);
        if (tanto > 0) v.setImageViewBitmap(R.id.barra, Imagenes.barra(tanto, COLORES[i]));
        PendingIntent pide = PendingIntent.getBroadcast(c, 0, new Intent(c, Widget.class).setAction(OTRA).setData(Uri.parse("hop:otra/" + cat)).putExtra("cual", cat), PendingIntent.FLAG_IMMUTABLE);
        v.setViewVisibility(R.id.recomendar, recomendar ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.otra, otra ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.play, abre == null ? View.GONE : View.VISIBLE);
        v.setOnClickPendingIntent(R.id.recomendar, pide);
        v.setOnClickPendingIntent(R.id.otra, pide);
        if (abre != null) v.setOnClickPendingIntent(R.id.fila, abre);
        return v;
    }

    /** Algo del móvil sin empezar, por puntos: lo que sueles ver a esta hora y lo recién añadido. Null si no hay. */
    private static Obra sugerida(Context c, List<Obra> obras, String tipo, int vuelta) {
        java.util.ArrayList<Obra> l = new java.util.ArrayList<Obra>();
        for (Obra o : obras) if (o.sig != null && o.abandonada == 0 && o.ultima == 0 && (tipo == null || o.tipo.equals(tipo))) l.add(o);
        if (l.isEmpty()) return null;
        java.util.Collections.sort(l, new java.util.Comparator<Obra>() { @Override public int compare(Obra a, Obra b) { return Double.compare(b.puntos, a.puntos); } });
        return l.get(vuelta % l.size());
    }

    private static PendingIntent ver(Context c, long archivo) { return PendingIntent.getActivity(c, 0, Ver.abrir(c, archivo), PendingIntent.FLAG_IMMUTABLE); }
    private static PendingIntent leer(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, Ver.class).setData(Uri.parse("hop:leer")).putExtra("leer", "manga").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
    }
}
