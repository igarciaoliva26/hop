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
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Como la pestaña Hoy: lo último en grande, las demás categorías debajo y lo que llevas hoy. */
public final class Widget extends AppWidgetProvider {
    private static final String OTRA = "es.ivan.hop.OTRA";
    static final String[] CATEGORIAS = { "serie", "anime", "peli", "manga", "youtube" }, NOMBRES = { "Series", "Anime", "Pelis", "Lectura", "YouTube" };
    static final int[] COLORES = { 0xFFF6E36F, 0xFFFFB3A8, 0xFF8FC7F5, 0xFFC9B8F5, 0xFFA6E5CB };
    private static final int[] TARJETAS = { R.drawable.c_serie, R.drawable.c_anime, R.drawable.c_peli, R.drawable.c_libro, R.drawable.c_youtube }, PALOS = { R.drawable.palo_serie, R.drawable.palo_anime, R.drawable.palo_peli, R.drawable.palo_libro, R.drawable.palo_youtube };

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

    private static final java.util.concurrent.atomic.AtomicBoolean espera = new java.util.concurrent.atomic.AtomicBoolean();

    /** Varios cambios seguidos se pintan de una vez. */
    static void actualizar(final Context c) {
        if (espera.getAndSet(true)) return;
        new Thread() { @Override public void run() { try { Thread.sleep(600); } catch (InterruptedException e) { /* se pinta ya */ } espera.set(false); pintar(c.getApplicationContext()); } }.start();
    }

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

    /** Lo que se escribe en una tarjeta. */
    private static final class Hueco {
        int color, tanto;
        String cat, titulo, grupo, uno = "", dos = ""; // el detalle, en dos trozos: van en dos líneas o seguidos
        long archivo = -1;
        boolean propuesta, otra;
        PendingIntent abre, pide; // abre es null si no está en el móvil
        String seguido() { return dos.length() == 0 ? uno : uno.length() == 0 ? dos : uno + ", " + dos; }
        String partido() { return dos.length() == 0 ? uno : uno.length() == 0 ? dos : uno + "\n" + dos; }
        boolean lee() { return color == 3; }
    }

    private static List<Hueco> huecos(Context c, Datos.Foto x) {
        SharedPreferences a = c.getSharedPreferences("widget", Context.MODE_PRIVATE);
        Map<String, Integer> vueltas = new HashMap<String, Integer>();
        for (String k : Huecos.CATEGORIAS) if (a.getLong(k + "_dia", 0) == hoy()) vueltas.put(k, a.getInt(k, 0));
        List<Hueco> r = new ArrayList<Hueco>();
        for (Huecos.Hueco q : Huecos.elegir(x.obras, x.leyendo, vueltas, fuera(c, x))) {
            Hueco h = new Hueco();
            h.propuesta = q.propuesta; h.otra = q.otra;
            h.color = q.cual;
            String k = Huecos.CATEGORIAS[q.cual];
            if (q.titulo != null) { h.titulo = q.titulo; h.cat = "Para descargar"; h.uno = q.de == null ? "Lo tienes apuntado" : "Si te gustó " + q.de; }
            else {
                h.cat = q.propuesta ? "Te propongo" : q.leo != null ? "Lectura" : NOMBRES[q.cual];
                if (q.otra) h.pide = PendingIntent.getBroadcast(c, 0, new Intent(c, Widget.class).setAction(OTRA).setData(Uri.parse("hop:otra/" + k)).putExtra("cual", k), PendingIntent.FLAG_IMMUTABLE);
                if (q.obra != null) poner(c, h, q.obra); else poner(c, h, q.leo);
            }
            r.add(h);
        }
        return r;
    }

    /** Lo que podrías descargar: primero lo que apuntaste en Quiero ver y luego lo que recomienda el catálogo. */
    private static List<String[]> fuera(Context c, Datos.Foto x) {
        List<String[]> r = new ArrayList<String[]>(), deseos = Datos.de(c).deseos();
        for (String[] d : deseos) r.add(new String[] { d[0], d[1], null });
        try {
            JSONArray l = Calculo.recomendar(x.obras, x.catalogo, deseos);
            for (int i = 0; i < l.length(); i++) { JSONObject o = l.getJSONObject(i); r.add(new String[] { o.getString("t"), o.optString("k"), o.getString("de") }); }
        } catch (JSONException e) { /* sin recomendaciones */ }
        return r;
    }

    private static void poner(Context c, Hueco h, Datos.Leyendo l) {
        h.titulo = l.titulo; h.grupo = grupo(l); h.abre = leer(c, h.grupo);
        h.tanto = l.total == 0 ? 0 : l.hecho * 100 / l.total;
        String[] p = l.detalle.split(", ", 2);
        h.uno = p[0]; if (p.length > 1) h.dos = p[1];
    }

    private static void poner(Context c, Hueco h, Obra o) {
        Ficha f = o.sig.f;
        h.titulo = o.titulo; h.grupo = o.grupo; h.archivo = f.archivo; h.abre = ver(c, f.archivo);
        h.tanto = f.empezado() ? f.porcentaje() : 0;
        h.uno = f.episodio() ? o.etiqueta(f) : "";
        if (f.duracion > 0) h.dos = f.empezado() ? "quedan " + corto(f.queda()) : corto(f.duracion);
    }

    /** "1 h 12" en vez de "1 h 12 min", para que no se parta en dos líneas. */
    private static String corto(long ms) { return Textos.tiempo(ms).replaceFirst("( h \\d+) min$", "$1"); }

    private static RemoteViews vistas(Context c, Datos.Foto x, int ancho, int alto) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_marco);
        PendingIntent app = PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class), PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.hoy, app);
        List<Hueco> l = huecos(c, x);
        boolean nada = l.isEmpty() || l.get(0).abre == null; // nada que poner: arriba va un aviso
        if (nada) l.add(0, null);
        // Qué cabe, por orden de importancia. La tarjeta grande se queda con lo que sobra
        int n = l.size(), queda = alto - 16;
        // Lo que llevas hoy sale siempre: entero, en una línea o en el cuadro de la derecha
        int menos = nada ? 150 : 126;
        boolean fino = ancho < 280, dos = !fino && n > 2 && queda >= menos + 148 + 36, uso = !fino && !dos && n > 1 && queda >= menos + 148;
        boolean par = dos || uso, dia = !uso && queda - (dos ? 148 : 0) >= Math.max(130, menos) + 100, corto = !dia && !uso;
        queda -= (par ? 148 : 0) + (dia ? 100 : corto ? 36 : 0);
        boolean fila = (fino ? n > 1 : n > 3 && dia) && queda - 76 >= 126; if (fila) queda -= 76; // estrecho, no caben dos cuadros juntos
        v.setViewVisibility(R.id.corto, corto ? View.VISIBLE : View.GONE);
        v.setOnClickPendingIntent(R.id.corto, app);
        v.setViewVisibility(R.id.par, par ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.hoy, dia ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.filas, fila ? View.VISIBLE : View.GONE);
        for (int id : new int[] { R.id.grande, R.id.par1, R.id.par2, R.id.filas }) v.removeAllViews(id);
        v.addView(R.id.grande, nada ? vacio(c, x, app, queda) : grande(c, l.get(0), ancho - 16, queda));
        if (par) { v.addView(R.id.par1, chica(c, l.get(1), R.layout.w_medio, app)); v.addView(R.id.par2, dos ? chica(c, l.get(2), R.layout.w_medio, app) : uso(c, x.ratos, app)); }
        if (fila) v.addView(R.id.filas, chica(c, l.get(fino ? 1 : 3), R.layout.w_fila, app));
        hoy(v, x.ratos, dia ? 0 : corto ? 1 : 3);
        v.setViewVisibility(R.id.semana, fino ? View.GONE : View.VISIBLE);
        return v;
    }

    /** El tiempo de hoy en un cuadro, cuando no hay otra cosa que poner a la derecha. */
    private static RemoteViews uso(Context c, List<Datos.Rato> ratos, PendingIntent app) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_uso);
        v.setOnClickPendingIntent(R.id.tarjeta, app);
        hoy(v, ratos, 2);
        return v;
    }

    private static RemoteViews vacio(Context c, Datos.Foto x, PendingIntent app, int alto) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_vacio);
        boolean estreno = x.obras.isEmpty() && x.leyendo.isEmpty();
        v.setViewVisibility(R.id.imagen, alto < 240 ? View.GONE : View.VISIBLE);
        v.setTextViewText(R.id.titulo, estreno ? "Aún no hay nada" : "Lo has acabado todo");
        v.setTextViewText(R.id.detalle, estreno ? "Ábreme y preparo la carpeta para tus vídeos y libros" : "No te queda nada por ver ni leer en el móvil");
        v.setTextViewText(R.id.seguir, estreno ? "Empezar" : "Abrir Hop");
        v.setOnClickPendingIntent(R.id.tarjeta, app);
        v.setOnClickPendingIntent(R.id.seguir, app);
        return v;
    }

    /** Con sitio, la imagen arriba: apaisada o, si el hueco es más alto que ancho, la portada. Sin él, la portada a la izquierda. */
    private static RemoteViews grande(Context c, Hueco h, int w, int alto) {
        Bitmap fondo = h.lee() || alto < 230 ? null : Imagenes.archivo(Catalogo.imagen(c, "fondos", h.grupo)), portada = Imagenes.archivo(Catalogo.imagen(c, "portadas", h.grupo));
        int iw = w - 16, lineas = alto > 400 && Imagenes.largo(h.titulo, 32) > iw - (h.otra ? 128 : 84) ? 2 : 1, ih = alto - 16 - (lineas == 2 ? 124 : 86);
        boolean alta = ih > iw * 1.1f, arriba = alta || fondo != null;
        RemoteViews v = new RemoteViews(c.getPackageName(), arriba ? R.layout.w_foto : R.layout.w_portada);
        Bitmap b = arriba && !alta || portada == null ? fondo : portada;
        if (b == null && h.archivo >= 0) b = Imagenes.de(c, h.archivo);
        if (arriba) {
            v.setImageViewBitmap(R.id.imagen, Imagenes.tarjeta(b, iw, ih, h.titulo, h.tanto, b != null && b == portada, h.lee()));
            v.setInt(R.id.titulo, "setMaxLines", lineas);
        } else {
            float ra = b != null && b == portada ? Math.max(1.2f, Math.min(1.8f, b.getHeight() / (float) b.getWidth())) : 1.45f;
            int barra = h.tanto > 0 ? Imagenes.BARRA : 0, pw = Math.round(Math.min((alto - 20 - barra) / ra, w / (w < 264 ? 3.4f : alto > 290 ? 2 : 2.5f)));
            v.setImageViewBitmap(R.id.imagen, Imagenes.tarjeta(b, pw, Math.round(pw * ra) + barra, h.titulo, h.tanto, b != null && b == portada, h.lee()));
            if (alto < 134 || w < 264) v.setTextViewTextSize(R.id.titulo, TypedValue.COMPLEX_UNIT_SP, 22);
            v.setInt(R.id.titulo, "setMaxLines", alto < 150 ? 1 : alto < 230 ? 2 : 4);
        }
        v.setTextViewText(R.id.cat, h.propuesta ? "Para empezar" : h.lee() ? "Sigue leyendo" : "Sigue viendo");
        v.setTextViewText(R.id.titulo, h.titulo);
        v.setTextViewText(R.id.detalle, arriba ? h.seguido() : h.partido());
        v.setInt(R.id.tarjeta, "setBackgroundResource", TARJETAS[h.color]);
        botones(v, h, 0xFF101216);
        return v;
    }

    private static void botones(RemoteViews v, Hueco h, int tinta) {
        v.setViewVisibility(R.id.otra, h.otra ? View.VISIBLE : View.GONE);
        v.setInt(R.id.otra, "setColorFilter", tinta);
        if (h.pide != null) v.setOnClickPendingIntent(R.id.otra, h.pide);
        v.setViewVisibility(R.id.play, h.abre == null ? View.GONE : View.VISIBLE);
        v.setImageViewResource(R.id.play, h.lee() ? R.drawable.i_libro : R.drawable.i_play_claro);
        v.setInt(R.id.play, "setColorFilter", COLORES[h.color]);
        if (h.abre == null) return;
        v.setOnClickPendingIntent(R.id.play, h.abre);
        v.setOnClickPendingIntent(R.id.tarjeta, h.abre);
    }

    /** Las del medio van en su color, o en gris si aún no está en el móvil. La fila de abajo, en gris con el palo de color, como en la app. */
    private static RemoteViews chica(Context c, Hueco h, int cual, PendingIntent app) {
        RemoteViews v = new RemoteViews(c.getPackageName(), cual);
        boolean fila = cual == R.layout.w_fila, claro = fila || h.abre == null;
        if (h.abre == null) v.setOnClickPendingIntent(R.id.tarjeta, app);
        if (fila) v.setInt(R.id.palo, "setBackgroundResource", PALOS[h.color]);
        else {
            v.setTextViewText(R.id.cat, h.cat);
            v.setTextColor(R.id.cat, claro ? COLORES[h.color] : 0xFF101216);
            v.setTextColor(R.id.titulo, claro ? 0xFFF2F3EE : 0xFF101216);
            v.setTextColor(R.id.detalle, claro ? 0xFFB9BDC7 : 0xFF101216);
            v.setInt(R.id.tarjeta, "setBackgroundResource", claro ? R.drawable.caja : TARJETAS[h.color]);
        }
        v.setTextViewText(R.id.titulo, h.titulo);
        v.setTextViewText(R.id.detalle, fila ? (h.propuesta ? h.cat + ". " : "") + h.seguido() : h.partido());
        botones(v, h, claro ? 0xFFF2F3EE : 0xFF101216);
        return v;
    }

    /** Lo que llevas hoy, repartido por categorías, y el total de los últimos siete días. */
    private static void hoy(RemoteViews v, List<Datos.Rato> ratos, int como) {
        if (como == 3) return;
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
            for (int i = 0; i < 5; i++) if (r.categoria.equals(CATEGORIAS[i]) || i == 3 && r.categoria.equals("libro")) por[i] += r.duro;
        }
        String t = total == 0 ? "0 min" : Textos.tiempo(total);
        if (como == 1) { v.setTextViewText(R.id.horas2, t + " hoy"); v.setImageViewBitmap(R.id.reparto2, Imagenes.reparto(por, COLORES)); return; }
        v.setTextViewText(R.id.horas, como == 2 ? t : t + " hoy");
        v.setTextViewText(R.id.semana, semana == 0 ? "" : Textos.tiempo(semana) + " en 7 días");
        v.setImageViewBitmap(R.id.reparto, Imagenes.reparto(por, COLORES));
        if (como == 2) return;
        SpannableStringBuilder s = new SpannableStringBuilder();
        for (int i = 0; i < 5; i++) if (por[i] > 0) {
            int de = s.length();
            s.append(de > 0 ? "    " : "").append(NOMBRES[i].split(" ")[0]).append(" ").append(Textos.tiempo(por[i]).replaceFirst(" min$", ""));
            s.setSpan(new ForegroundColorSpan(COLORES[i]), de, s.length(), 0);
        }
        v.setTextViewText(R.id.leyenda, s.length() == 0 ? "Aún no has visto ni leído nada hoy" : s);
    }

    private static PendingIntent ver(Context c, long archivo) { return PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class).setData(Uri.parse("hop:ver/" + archivo)).putExtra("ver", archivo), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); }
    private static boolean libro(Datos.Leyendo l) { return l.categoria.equals("libro"); }
    private static String grupo(Datos.Leyendo l) { return libro(l) ? Lecturas.grupoLibro(l.titulo) : Catalogo.manga(l.titulo); }
    /** Abre el lector por donde ibas. */
    private static PendingIntent leer(Context c, String grupo) {
        return PendingIntent.getActivity(c, 0, new Intent(c, Inicio.class).setData(Uri.parse("hop:leer/" + Uri.encode(grupo))).putExtra("leer", grupo), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
