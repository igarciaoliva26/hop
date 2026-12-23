package es.ivan.hop;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Las pantallas están en assets/index.html y se dibujan con el visor web de Android, sin conexión:
 * la página solo puede cargar lo que le da esta clase. Aquí se le pasan los datos y se atiende lo que tocas.
 */
public final class Inicio extends Activity {
    private static final String CASA = "https://hop.invalid/";
    private static final int CARPETA = 1, RESTAURAR = 20, BORRAR = 21, SUBTITULO = 22;
    private static final String[] CUALES = { "serie", "anime", "peli", Fuentes.MIHON, Fuentes.COPIAS };

    private final ExecutorService fondo = Executors.newSingleThreadExecutor();
    private WebView web;
    private Datos datos;
    private Fuentes fuentes;
    private Catalogo catalogo;
    private volatile Datos.Foto foto;
    private boolean lista;
    private int arriba, abajo; // lo que ocupan las barras de Android, en píxeles
    private String subDe; // el vídeo para el que se está eligiendo subtítulo

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        datos = Datos.de(this);
        fuentes = new Fuentes(this);
        catalogo = new Catalogo(this);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.fondo));
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        s.setUseWideViewPort(true); // respeta el ancho fijo de la página
        s.setLoadWithOverviewMode(true);
        web.addJavascriptInterface(new Puente(), "P");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest r) { return servir(r.getUrl().toString()); }
            @SuppressWarnings("deprecation") @Override public boolean shouldOverrideUrlLoading(WebView v, String u) { return true; } // la página no navega a ningún sitio
        });
        FrameLayout raiz = new FrameLayout(this);
        // La página llega hasta los bordes, por debajo de las barras de Android. Solo se encoge con el teclado
        raiz.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                boolean teclado = i.getSystemWindowInsetBottom() > i.getStableInsetBottom();
                v.setPadding(0, 0, 0, teclado ? i.getSystemWindowInsetBottom() : 0);
                arriba = i.getSystemWindowInsetTop();
                abajo = teclado ? 0 : i.getSystemWindowInsetBottom();
                margenes();
                return i.consumeSystemWindowInsets();
            }
        });
        try { android.view.Window.class.getMethod("setNavigationBarContrastEnforced", boolean.class).invoke(getWindow(), false); } // sin velo gris bajo los botones de Android
        catch (ReflectiveOperationException e) { /* solo cambia el aspecto de esa barra */ }
        raiz.setBackgroundColor(getColor(R.color.fondo));
        raiz.addView(web);
        setContentView(raiz);
        web.loadUrl(CASA + "index.html");
        if (!datos.puedeLeer()) requestPermissions(new String[] { Datos.permiso() }, 1);
    }

    /** En puntos de la página, que mide siempre 393 de ancho. */
    private void margenes() {
        int ancho = getResources().getDisplayMetrics().widthPixels;
        if (lista) js("margenes(" + Math.round(arriba * 393f / ancho) + "," + Math.round(abajo * 393f / ancho) + ")");
    }

    @Override protected void onResume() { super.onResume(); if (lista) cargar(); }
    @Override protected void onDestroy() { fondo.shutdownNow(); web.destroy(); super.onDestroy(); }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { cargar(); }

    @Override public void onBackPressed() {
        web.evaluateJavascript("atras()", new ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if (!"true".equals(v)) finish(); }
        });
    }

    // ---- Archivos que pide la página

    /** Responde a todo, aunque sea con un "no está": así el visor nunca sale a internet por su cuenta. */
    private WebResourceResponse servir(String url) {
        try {
            if (!url.startsWith(CASA)) return nada();
            String u = url.substring(CASA.length()).replaceFirst("[?#].*", "");
            if (u.equals("index.html")) return new WebResourceResponse("text/html", "UTF-8", getAssets().open("index.html"));
            if (u.matches("(portadas|fondos)/[0-9a-f]+\\.jpg")) return new WebResourceResponse("image/jpeg", null, new FileInputStream(new File(getFilesDir(), u)));
            if (u.matches("mini/\\d+")) {
                Bitmap b = Imagenes.de(this, Long.parseLong(u.substring(5)));
                if (b == null) return nada();
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, 85, o);
                return new WebResourceResponse("image/jpeg", null, new ByteArrayInputStream(o.toByteArray()));
            }
        } catch (IOException e) { return nada(); }
        return nada();
    }

    private static WebResourceResponse nada() {
        return new WebResourceResponse("text/plain", "UTF-8", 404, "No", new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    // ---- Datos hacia la página

    /** Primero lo que ya se sabe; luego relee Mihon, hace la copia y mira el catálogo, y si algo cambia lo vuelve a pintar. */
    private void cargar() {
        fondo.execute(new Runnable() {
            @Override public void run() {
                mandar();
                fuentes.actualizar();
                mandar();
                if (catalogo.actualizar(foto)) mandar();
                fuentes.lista(Calculo.lista(foto.obras, datos.deseos(), new SimpleDateFormat("d/M/yyyy", Locale.ROOT).format(new Date())));
                Widget.actualizar(Inicio.this);
            }
        });
    }

    private void mandar() {
        try {
            foto = datos.foto();
            js("llega(" + estado(foto) + ")");
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private void js(final String s) { runOnUiThread(new Runnable() { @Override public void run() { if (!isDestroyed()) web.evaluateJavascript(s, null); } }); }

    private JSONObject estado(Datos.Foto x) throws JSONException {
        SharedPreferences a = getSharedPreferences("ajustes", MODE_PRIVATE);
        JSONArray obras = new JSONArray();
        for (Obra o : x.obras) {
            Datos.Entrada e = x.catalogo.get(o.grupo);
            JSONObject j = new JSONObject().put("g", o.grupo).put("k", o.tipo).put("t", o.titulo).put("ult", o.ultima).put("ab", o.abandonada).put("hecha", o.hecha)
                    .put("vistos", o.vistos).put("quedan", o.quedan).put("quedaMs", o.quedaMs).put("fin", o.diasFin).put("rec", o.reciente).put("nor", o.normal).put("pun", o.puntos)
                    .put("anio", o.anio > 0 ? o.anio : e == null ? 0 : e.anio).put("sin", e == null ? "" : e.sinopsis).put("gen", e == null ? "" : e.generos);
            imagenes(j, o.grupo);
            if (o.sig != null) j.put("sig", o.sig.f.archivo).put("hueco", o.sig.falta);
            if (!o.faltan.isEmpty()) j.put("falta", new JSONObject().put("txt", Calculo.texto(o.faltan)).put("n", o.faltan.size()).put("by", o.bytesFaltan).put("dias", o.diasFalta)
                    .put("t", o.faltan.get(0)[0]).put("c", o.faltan.get(0)[1]));
            JSONArray t = new JSONArray();
            for (long[] h : o.temporadasHechas) t.put(new JSONArray().put(h[0]).put(h[1]));
            j.put("temps", t);
            JSONArray c = new JSONArray();
            for (Ficha f : o.caps) c.put(new JSONArray().put(f.archivo).put(f.temporada).put(f.capitulo).put(f.duracion).put(f.posicion).put(f.visto ? 1 : 0).put(f.ultima).put(f.bytes));
            for (int[] f : o.faltan) if (!tiene(o, f)) c.put(new JSONArray().put(-1).put(f[0]).put(f[1]).put(0).put(0).put(0).put(0).put(0));
            obras.put(j.put("caps", c));
        }
        JSONArray lecturas = new JSONArray();
        for (Datos.Leyendo l : x.leyendo) {
            long suyo = 0; int n = 0;
            for (Datos.Rato r : x.ratos) if (r.categoria.equals(l.categoria) && r.titulo.equals(l.titulo)) { suyo += r.duro; n++; }
            long queda = Math.max(0, l.total - l.hecho) * (n < 3 ? 8 * 60000L : suyo / n);
            double[] f = x.ritmo.estimar(l.categoria, l.titulo, queda);
            JSONObject j = new JSONObject().put("g", Catalogo.manga(l.titulo)).put("k", l.categoria).put("t", l.titulo).put("d", l.detalle).put("vistos", l.hecho).put("total", l.total).put("quedan", Math.max(0, l.total - l.hecho))
                    .put("ult", l.ultima).put("fin", (int) f[0]).put("rec", f[1]).put("nor", f[2]);
            imagenes(j, Catalogo.manga(l.titulo));
            lecturas.put(j);
        }
        JSONArray ratos = new JSONArray();
        for (Datos.Rato r : x.ratos) ratos.put(new JSONArray().put(r.id).put(r.categoria).put(r.titulo).put(r.detalle).put(r.inicio).put(r.duro).put(r.origen));
        JSONArray deseos = new JSONArray();
        for (String[] d : datos.deseos()) deseos.put(new JSONArray(Arrays.asList(d)));

        // Recomendaciones del catálogo según lo que más has visto, sin lo que ya tienes ni lo que ya has apuntado
        java.util.Set<String> fuera = new java.util.HashSet<String>();
        for (Obra o : x.obras) fuera.add(Nombres.normal(o.titulo));
        for (String[] d : datos.deseos()) fuera.add(Nombres.normal(d[0]));
        List<Obra> gustan = new ArrayList<Obra>();
        for (Obra o : x.obras) if (o.vistos > 0 && o.abandonada == 0) gustan.add(o);
        java.util.Collections.sort(gustan, new java.util.Comparator<Obra>() { @Override public int compare(Obra p, Obra q) { return Long.compare(q.ultima, p.ultima); } });
        JSONArray recs = new JSONArray();
        for (int vuelta = 0; vuelta < 3; vuelta++) for (Obra o : gustan) {
            Datos.Entrada e = x.catalogo.get(o.grupo);
            JSONArray l = e == null ? new JSONArray() : new JSONArray(e.recomienda);
            for (int i = 0; i < l.length() && recs.length() < 8; i++) {
                if (!fuera.add(Nombres.normal(l.getJSONObject(i).getString("t")))) continue;
                recs.put(l.getJSONObject(i).put("de", o.titulo));
                break;
            }
        }

        JSONObject aj = new JSONObject().put("umbral", a.getInt("umbral", 88)).put("clave", catalogo.clave().length() > 0).put("catalogo", a.getBoolean("catalogo", true))
                .put("error", a.getString("catalogo_error", "")).put("mihon", fuentes.estado(Fuentes.MIHON)).put("copias", fuentes.estado(Fuentes.COPIAS))
                .put("hayCopias", fuentes.carpeta(Fuentes.COPIAS) != null).put("version", version());
        for (int i = 0; i < 3; i++) { String r = Fuentes.ruta(this, CUALES[i]); aj.put(CUALES[i], r == null ? "" : r.replace("/storage/emulated/0/", "").replaceFirst("/$", "")); }
        JSONArray rep = new JSONArray();
        String[] nombres = { "Next Player", "Just Player", "mpv", "VLC" };
        String mio = a.getString("reproductor", Ver.REPRODUCTORES[0]);
        for (int i = 0; i < nombres.length; i++) if (instalada(Ver.REPRODUCTORES[i])) rep.put(new JSONArray().put(Ver.REPRODUCTORES[i]).put(nombres[i]).put(Ver.REPRODUCTORES[i].equals(mio)));
        StatFs disco = new StatFs(Environment.getExternalStorageDirectory().getPath());
        return new JSONObject().put("ahora", System.currentTimeMillis()).put("permiso", datos.puedeLeer()).put("libre", disco.getAvailableBytes()).put("disco", disco.getTotalBytes())
                .put("obras", obras).put("lecturas", lecturas).put("ratos", ratos).put("abiertas", datos.abiertas()).put("deseos", deseos).put("recs", recs).put("ajustes", aj.put("reproductores", rep));
    }

    private static boolean tiene(Obra o, int[] x) { for (Ficha f : o.caps) if (f.temporada == x[0] && f.capitulo == x[1]) return true; return false; }

    private void imagenes(JSONObject j, String g) throws JSONException {
        if (Catalogo.imagen(this, "portadas", g).exists()) j.put("img", "portadas/" + Catalogo.nombre(g) + ".jpg");
        if (Catalogo.imagen(this, "fondos", g).exists()) j.put("fondo", "fondos/" + Catalogo.nombre(g) + ".jpg");
    }

    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return ""; } }
    private boolean instalada(String p) { try { getPackageManager().getPackageInfo(p, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; } }

    // ---- Lo que tocas en la página

    private void hacer(final Runnable r) { runOnUiThread(r); }
    private void cambiar(final Runnable r) { fondo.execute(new Runnable() { @Override public void run() { r.run(); mandar(); Widget.actualizar(Inicio.this); } }); }
    private void abrir(Intent i) { try { startActivity(i); } catch (ActivityNotFoundException e) { avisar("No hay ninguna app para abrir eso"); } }
    private void avisar(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    public final class Puente {
        @JavascriptInterface public void lista() { hacer(new Runnable() { @Override public void run() { lista = true; margenes(); cargar(); } }); }
        @JavascriptInterface public void ver(final String id) { hacer(new Runnable() { @Override public void run() { startActivity(Ver.abrir(Inicio.this, Long.parseLong(id))); } }); }
        @JavascriptInterface public void verCon(final String id) { hacer(new Runnable() { @Override public void run() { startActivity(Ver.abrir(Inicio.this, Long.parseLong(id)).putExtra("elegir", true)); } }); }
        @JavascriptInterface public void subtitulo(final String id) {
            hacer(new Runnable() { @Override public void run() {
                subDe = id;
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), SUBTITULO); }
                catch (ActivityNotFoundException e) { avisar("Falta la app Archivos de Android"); }
            } });
        }
        @JavascriptInterface public void leer() { hacer(new Runnable() { @Override public void run() { startActivity(new Intent(Inicio.this, Ver.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("leer", "manga")); } }); }

        @JavascriptInterface public void marcar(final String grupo, final int t, final int c, final boolean visto) {
            cambiar(new Runnable() { @Override public void run() { Ficha f = ficha(grupo, t, c); if (f != null) datos.marcar(f, visto); } });
        }
        @JavascriptInterface public void anteriores(final String grupo, final int t, final int c) {
            cambiar(new Runnable() { @Override public void run() { Ficha f = ficha(grupo, t, c); if (f != null) datos.marcarAnteriores(f); } });
        }
        @JavascriptInterface public void corregir(final String id, final String nombre) {
            cambiar(new Runnable() { @Override public void run() { Ficha f = datos.buscar(Long.parseLong(id)); if (f != null) datos.corregir(f, nombre); } });
        }
        @JavascriptInterface public void abandonar(final String grupo, final boolean si) { cambiar(new Runnable() { @Override public void run() { datos.abandonar(grupo, si); } }); }
        @JavascriptInterface public void desear(final String titulo, final String tipo, final boolean si) { cambiar(new Runnable() { @Override public void run() { datos.desear(titulo, tipo, si); } }); }
        @JavascriptInterface public void abierta(final String k) { fondo.execute(new Runnable() { @Override public void run() { datos.abrir(k); } }); }
        @JavascriptInterface public void borrarRato(final String id) { cambiar(new Runnable() { @Override public void run() { datos.borrarRato(Long.parseLong(id)); } }); }
        @JavascriptInterface public void apuntar(final String cat, final String titulo, final String detalle, final int min, final String inicio) {
            cambiar(new Runnable() { @Override public void run() { datos.actividad(cat, titulo, detalle, Long.parseLong(inicio), min * 60000L, "manual", String.valueOf(System.currentTimeMillis())); } });
        }

        /** Grupos que encajan con la frase, en orden. */
        @JavascriptInterface public String buscar(String frase) {
            JSONArray r = new JSONArray();
            Datos.Foto x = foto;
            if (x != null) for (Motor.Propuesta p : Peticion.leer(frase, x.todas).filtrar(x.propuestas)) r.put(p.f.grupo());
            return r.toString();
        }

        @JavascriptInterface public void carpeta(final int n) {
            hacer(new Runnable() { @Override public void run() {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), CARPETA + n);
                } catch (ActivityNotFoundException e) { avisar("Falta la app Archivos de Android"); }
            } });
        }
        @JavascriptInterface public void ajuste(final String k, final String v) {
            cambiar(new Runnable() { @Override public void run() {
                SharedPreferences.Editor e = getSharedPreferences("ajustes", MODE_PRIVATE).edit();
                if (k.equals("umbral")) e.putInt(k, Integer.parseInt(v)); else if (k.equals("catalogo")) e.putBoolean(k, v.equals("1")); else if (k.equals("reproductor")) e.putString(k, v);
                e.apply();
            } });
        }
        @JavascriptInterface public void copiar() {
            fondo.execute(new Runnable() { @Override public void run() {
                fuentes.intentar(Fuentes.COPIAS);
                mandar();
                hacer(new Runnable() { @Override public void run() { avisar(fuentes.estado(Fuentes.COPIAS)); } });
            } });
        }
        @JavascriptInterface public void restaurar() {
            hacer(new Runnable() { @Override public void run() {
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), RESTAURAR); }
                catch (ActivityNotFoundException e) { avisar("Falta la app Archivos de Android"); }
            } });
        }
        @JavascriptInterface public void clave(final String c) {
            fondo.execute(new Runnable() { @Override public void run() {
                String e = catalogo.comprobar(c.trim());
                js("claveLista(" + (e == null ? "null" : JSONObject.quote(e)) + ")");
                if (e == null) cargar();
            } });
        }
        @JavascriptInterface public void tmdb() { hacer(new Runnable() { @Override public void run() { abrir(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.themoviedb.org/signup"))); } }); }
        @JavascriptInterface public void portapapeles(final String s) {
            hacer(new Runnable() { @Override public void run() { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("texto", s)); } });
        }
        @JavascriptInterface public void permiso() {
            hacer(new Runnable() { @Override public void run() {
                if (shouldShowRequestPermissionRationale(Datos.permiso())) requestPermissions(new String[] { Datos.permiso() }, 1);
                else abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
            } });
        }
        /** Android enseña su propia confirmación antes de borrar nada. */
        @JavascriptInterface public void borrar(final String ids) {
            hacer(new Runnable() { @Override public void run() {
                List<Uri> l = new ArrayList<Uri>();
                for (String s : ids.split(",")) l.add(Datos.uri(Long.parseLong(s)));
                try {
                    // createDeleteRequest existe desde Android 11 y aquí se compila contra uno anterior
                    PendingIntent p = (PendingIntent) MediaStore.class.getMethod("createDeleteRequest", ContentResolver.class, java.util.Collection.class).invoke(null, getContentResolver(), l);
                    startIntentSenderForResult(p.getIntentSender(), BORRAR, null, 0, 0, 0);
                } catch (ReflectiveOperationException e) { avisar("Android no ha dejado borrar"); }
                catch (IntentSender.SendIntentException e) { avisar("Android no ha dejado borrar"); }
            } });
        }
    }

    private Ficha ficha(String grupo, int t, int c) {
        Ficha r = null;
        for (Ficha f : datos.todo()) if (f.grupo().equals(grupo) && f.temporada == t && f.capitulo == c && (r == null || f.archivo >= 0)) r = f;
        return r;
    }

    @Override protected void onActivityResult(final int que, int r, Intent d) {
        super.onActivityResult(que, r, d);
        if (r != RESULT_OK) return;
        if (que == BORRAR) { cargar(); return; }
        if (d == null || d.getData() == null) return;
        if (que == SUBTITULO) {
            Ficha f = subDe == null ? null : datos.buscar(Long.parseLong(subDe));
            if (f == null) { avisar("Vuelve a elegirlo"); return; } // Android cerró la app mientras elegías
            try { fuentes.elegirSubtitulo(f.clave(), d.getData()); avisar("Subtítulo puesto en " + f.titulo + (f.episodio() ? " " + f.etiqueta() : "")); }
            catch (SecurityException e) { avisar("Android no deja usar ese archivo"); }
            return;
        }
        if (que == RESTAURAR) { restaurar(d.getData()); return; }
        String cual = CUALES[que - CARPETA];
        try {
            if (que - CARPETA < 3) { if (!fuentes.elegirVideo(cual, d.getData())) avisar("Elige una carpeta de la memoria del móvil"); }
            else fuentes.elegir(cual, d.getData());
        } catch (SecurityException e) { avisar("Android no deja usar esa carpeta"); }
        cargar();
    }

    private void restaurar(final Uri u) {
        fondo.execute(new Runnable() { @Override public void run() {
            String m;
            try {
                InputStream i = getContentResolver().openInputStream(u);
                if (i == null) throw new IOException("no se puede leer");
                try { datos.importar(new String(Mihon.todo(i), "UTF-8")); } finally { i.close(); }
                m = "Copia recuperada";
            } catch (IOException e) { m = "No se ha cambiado nada: " + e.getMessage(); }
            catch (JSONException e) { m = "No se ha cambiado nada: " + e.getMessage(); }
            final String s = m;
            hacer(new Runnable() { @Override public void run() { avisar(s); cargar(); } });
        } });
    }
}
