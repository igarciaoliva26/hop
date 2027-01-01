package es.ivan.hop;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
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

    // Lo que tarda por la red va aparte, para que nunca haga esperar a lo que apuntas
    private final ExecutorService fondo = Executors.newSingleThreadExecutor(), red = Executors.newSingleThreadExecutor(),
            pide = Executors.newCachedThreadPool(), lento = Executors.newSingleThreadExecutor(); // lo que pides tú no espera a lo automático, y comprobar un subtítulo no hace esperar a nadie
    private WebView web;
    private Datos datos;
    private Fuentes fuentes;
    private Catalogo catalogo;
    private Lecturas lecturas;
    private final Map<String, String> obliga = new java.util.concurrent.ConcurrentHashMap<String, String>(); // categorías cambiadas a mano en Ordenar
    private String abre;      // lo que hay que abrir al arrancar desde el widget: un vídeo o algo de leer
    private Reproductor rep;
    private final java.util.concurrent.atomic.AtomicInteger turnos = new java.util.concurrent.atomic.AtomicInteger(); // por si cierras el vídeo mientras se está abriendo
    private FrameLayout raiz;
    private String[] version; // la que se ha encontrado en GitHub
    private volatile Datos.Foto foto;
    private volatile JSONArray llegado = new JSONArray(); // se mira al abrir la app, no con cada toque
    private boolean lista;
    private int arriba, abajo; // lo que ocupan las barras de Android, en píxeles
    private String subDe; // el vídeo para el que se está eligiendo subtítulo

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        datos = Datos.de(this);
        fuentes = new Fuentes(this);
        catalogo = new Catalogo(this);
        lecturas = new Lecturas(this, fuentes);
        Repaso.programar(this);
        if (b == null) abre = pide(getIntent());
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
        raiz = new FrameLayout(this);
        rep = new Reproductor(this, raiz, new Reproductor.Pagina() { @Override public void js(String s) { Inicio.this.js(s); } });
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
        fondo.execute(new Runnable() { @Override public void run() { foto = datos.foto(); } }); // mientras carga la página
        web.loadUrl(CASA + "index.html");
    }

    /** En puntos de la página, que mide siempre 393 de ancho. */
    private void margenes() {
        if (rep.abierto()) return; // tumbado, las barras están escondidas
        int ancho = getResources().getDisplayMetrics().widthPixels;
        if (lista) js("margenes(" + Math.round(arriba * 393f / ancho) + "," + Math.round(abajo * 393f / ancho) + ")");
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); abre = pide(i); }
    private static String pide(Intent i) { return i.hasExtra("leer") ? "abreDe(" + JSONObject.quote(i.getStringExtra("leer")) + ")" : i.hasExtra("ver") ? "abreVer(" + i.getLongExtra("ver", -1) + ")" : null; }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); if (rep.abierto()) rep.girado(); }
    @Override protected void onPause() { if (rep.enTele()) { super.onPause(); return; } // la tele sigue, y la página lleva la cuenta
        if (rep.abierto()) { rep.pausa(); js("motorPausa()"); } web.onPause(); super.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); if (lista) volver(); }

    private volatile long vista = -1, cuando, bajado; // en qué cambio iba el índice de archivos de Android al mirar las carpetas, y cuándo fue eso y lo de la red
    private volatile String mandado; // lo último que se le ha dado a la página
    private final java.util.concurrent.atomic.AtomicBoolean enRed = new java.util.concurrent.atomic.AtomicBoolean();

    /** Android lleva la cuenta de los cambios en los archivos del móvil. -1 si no lo dice. */
    private long cambios() {
        try { return (Long) android.provider.MediaStore.class.getMethod("getGeneration", android.content.Context.class, String.class).invoke(null, this, "external_primary"); }
        catch (ReflectiveOperationException e) { return -1; }
        catch (RuntimeException e) { return -1; }
    }

    /** Al volver a la app: si no ha cambiado ningún archivo no hace falta recorrer las carpetas ni preguntar otra vez a la red. */
    private void volver() {
        final long ya = android.os.SystemClock.elapsedRealtime(), n = cambios();
        if (n < 0 || n != vista || ya - cuando > 600000 || fondo.isShutdown()) { cargar(); return; }
        fondo.execute(new Runnable() { @Override public void run() {
            mandar(false);
            if (abre != null) { js(abre); abre = null; }
            if (ya - bajado > 900000) enLaRed();
        } });
    }
    @Override protected void onDestroy() { rep.cerrar(umbral()); if (teles != null) teles.parar(); fondo.shutdown(); red.shutdownNow(); pide.shutdownNow(); lento.shutdownNow(); web.destroy(); super.onDestroy(); }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { cargar(); }

    /**
     * Tumbado, sube la tecla que queda a la derecha y baja la de la izquierda, según hacia qué lado lo tengas girado. Los botones de unos cascos no se tocan.
     * Se mira la tecla de verdad (114 bajar, 115 subir) porque LineageOS tiene una opción que también las cambia y, si no, se anularían.
     */
    private boolean sube(android.view.KeyEvent e) {
        boolean si = e.getKeyCode() == android.view.KeyEvent.KEYCODE_VOLUME_UP;
        try { if (e.getDevice() == null || (Boolean) android.view.InputDevice.class.getMethod("isExternal").invoke(e.getDevice())) return si; }
        catch (ReflectiveOperationException x) { return si; }
        if (e.getScanCode() == 114 || e.getScanCode() == 115) si = e.getScanCode() == 115;
        return getWindowManager().getDefaultDisplay().getRotation() == android.view.Surface.ROTATION_90 ? !si : si; // con lo de arriba del móvil a la izquierda, la de subir queda a la izquierda
    }

    /** Viendo un vídeo, las teclas de volumen enseñan la línea de Hop en vez de la ventana de Android. */
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        int k = e.getKeyCode();
        if (rep == null || !rep.abierto() || k != android.view.KeyEvent.KEYCODE_VOLUME_UP && k != android.view.KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(e);
        if (e.getAction() == android.view.KeyEvent.ACTION_DOWN) js("nivel('vol'," + rep.tecla(sube(e)) + ")");
        return true;
    }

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
            if (u.matches("pag/[0-9a-f]+/\\d+")) { String[] x = u.split("/"); return imagen(lecturas.pagina(x[1], Integer.parseInt(x[2]))); }
            if (u.matches("libro/[0-9a-f]+/.+")) { String[] x = u.split("/", 3); return imagen(lecturas.imagen(x[1], Uri.decode(x[2]))); }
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

    /** El tipo se saca de los primeros bytes: el nombre dentro del archivo puede mentir. */
    private static WebResourceResponse imagen(byte[] b) {
        String t = b.length > 12 && b[0] == (byte) 0xff ? "jpeg" : b.length > 12 && b[0] == (byte) 0x89 ? "png" : b.length > 12 && b[0] == 'G' ? "gif" : b.length > 12 && b[0] == 'R' && b[8] == 'W' ? "webp" : b.length > 12 && b[4] == 'f' && b[5] == 't' ? "avif" : null;
        int f = b.length < 12 ? 0 : (b[0] & 0xff) << 24 | (b[1] & 0xff) << 16 | (b[2] & 0xff) << 8 | b[3] & 0xff; // las letras que trae un libro
        if (f == 0x00010000 || f == 0x74727565 || f == 0x4f54544f || f == 0x774f4646 || f == 0x774f4632) return new WebResourceResponse("font/" + (f == 0x774f4632 ? "woff2" : f == 0x774f4646 ? "woff" : f == 0x4f54544f ? "otf" : "ttf"), null, new ByteArrayInputStream(b));
        return t == null ? nada() : new WebResourceResponse("image/" + t, null, new ByteArrayInputStream(b));
    }

    private static WebResourceResponse nada() {
        return new WebResourceResponse("text/plain", "UTF-8", 404, "No", new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    // ---- Datos hacia la página

    /** Primero lo que ya se sabe; luego mira las carpetas, hace la copia y consulta el catálogo, y si algo cambia lo vuelve a pintar. */
    private void cargar() {
        if (fondo.isShutdown()) return;
        fondo.execute(new Runnable() {
            @Override public void run() {
                if (mandado == null) mandar();
                long n = cambios();
                fuentes.preparar();
                lecturas.mirar();
                fuentes.actualizar();
                llegar();
                mandar(false);
                vista = n; cuando = android.os.SystemClock.elapsedRealtime();
                if (abre != null) { js(abre); abre = null; }
                lista();
                Widget.actualizar(Inicio.this);
                enLaRed();
            }
        });
    }

    /** Portadas, datos y subtítulos. Si ya hay una vuelta esperando no se apunta otra. */
    private void enLaRed() {
        if (Repaso.wifi(this) && !red.isShutdown() && !enRed.getAndSet(true)) red.execute(new Runnable() { @Override public void run() {
            enRed.set(false);
            android.os.Process.setThreadPriority(5); // que no le quite el sitio a lo que estás tocando
            boolean c = catalogo.actualizar(foto);
            if (c && !fondo.isShutdown()) fondo.execute(new Runnable() { @Override public void run() { mandar(false); } });
            Subtitulos.repasar(getApplicationContext(), datos, fuentes);
            if (foto != null) catalogo.temporadas(foto, null);
            bajado = android.os.SystemClock.elapsedRealtime();
            if (fondo.isShutdown()) return;
            fondo.execute(new Runnable() { @Override public void run() { if (mandar(false)) { lista(); Widget.actualizar(Inicio.this); } } });
        } });
    }

    private java.util.concurrent.Future<?> oyendo;
    /** La primera vez que ves un vídeo con un subtítulo recién bajado, mira si va a tiempo y lo recoloca sobre la marcha. Ya queda así para las siguientes. */
    private synchronized void comprobar(final Ficha f) {
        if (oyendo != null) oyendo.cancel(true);
        oyendo = f == null || lento.isShutdown() ? null : lento.submit(new Runnable() { @Override public void run() {
            try { for (int i = 0; i < 40 && !rep.seVe(); i++) Thread.sleep(150); } catch (InterruptedException e) { return; } // primero la imagen
            if (Subtitulos.comprobar(getApplicationContext(), f, datos, fuentes)) js("subAjustado(" + JSONObject.quote(String.valueOf(f.archivo)) + ")");
        } });
    }
    private void lista() { fuentes.lista(Calculo.lista(foto.obras, datos.deseos(), new SimpleDateFormat("d/M/yyyy", Locale.ROOT).format(new Date()))); }

    private void mandar() { mandar(true); }

    /** Lo que se hace solo no vuelve a pintar la pantalla si todo sigue igual. Lo que tocas tú, siempre. */
    private boolean mandar(boolean siempre) {
        try {
            foto = datos.foto();
            JSONObject e = estado(foto);
            Object ahora = e.remove("ahora"), libre = e.remove("libre"); // cambian a cada momento
            String s = new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date()) + e;
            if (!siempre && s.equals(mandado)) { js("if (S) { S.ahora = " + ahora + "; S.libre = " + libre + "; }"); return false; }
            mandado = s;
            js("llega(" + s.substring(8, s.length() - 1) + ",\"ahora\":" + ahora + ",\"libre\":" + libre + "})");
            return true;
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private void js(final String s) { runOnUiThread(new Runnable() { @Override public void run() { if (!isDestroyed()) web.evaluateJavascript(s, null); } }); }

    private JSONObject estado(Datos.Foto x) throws JSONException {
        SharedPreferences a = getSharedPreferences("ajustes", MODE_PRIVATE);
        JSONArray obras = new JSONArray();
        Map<String, String> saltos = datos.datos("saltos|"), negros = datos.datos("fondo|");
        for (Obra o : x.obras) {
            Datos.Entrada e = x.catalogo.get(o.grupo);
            JSONObject j = new JSONObject().put("g", o.grupo).put("k", o.tipo).put("t", o.titulo).put("ult", o.ultima).put("ab", o.abandonada).put("hecha", o.hecha)
                    .put("vistos", o.vistos).put("quedan", o.quedan).put("quedaMs", o.quedaMs).put("fin", o.diasFin).put("rec", o.reciente).put("nor", o.normal).put("pun", o.puntos)
                    .put("anio", o.anio > 0 ? o.anio : e == null ? 0 : e.anio).put("sin", e == null ? "" : e.sinopsis).put("gen", e == null ? "" : e.generos);
            imagenes(j, o.grupo);
            if (o.sig != null) j.put("sig", o.sig.f.archivo).put("hueco", o.sig.falta);
            if (!o.faltan.isEmpty()) j.put("falta", new JSONObject().put("txt", Calculo.texto(o.faltan)).put("n", o.faltan.size()).put("by", o.bytesFaltan).put("dias", o.diasFalta)
                    .put("t", o.faltan.get(0)[0]).put("c", o.faltan.get(0)[1]));
            if (o.info != null) { JSONArray p = new JSONArray(); for (int n : o.info.temporadas) p.put(n); j.put("tem", p); }
            if (o.corrido) { JSONArray p = new JSONArray(); for (int n : o.info.temporadas) p.put(n); j.put("corr", p); }
            JSONArray t = new JSONArray();
            for (long[] h : o.temporadasHechas) t.put(new JSONArray().put(h[0]).put(h[1]));
            j.put("temps", t);
            JSONArray c = new JSONArray();
            String sal = saltos.get("saltos|" + o.grupo);
            j.put("saltos", new JSONArray("[" + (sal == null ? "" : sal) + "]")).put("neg", "1".equals(negros.get("fondo|" + o.grupo)));
            for (Ficha f : o.caps) if (f.archivo >= 0 && Nombres.deYoutube(f.ruta)) { j.put("yt", 1); break; }
            for (Ficha f : o.caps) c.put(new JSONArray().put(f.archivo).put(f.temporada).put(f.capitulo).put(f.duracion).put(f.posicion).put(f.visto ? 1 : 0).put(f.ultima).put(f.bytes));
            for (int[] f : o.faltan) if (!tiene(o, f)) c.put(new JSONArray().put(-1).put(f[0]).put(f[1]).put(0).put(0).put(0).put(0).put(0));
            obras.put(j.put("caps", c));
        }
        JSONArray leo = lecturas.json(x.ritmo);
        for (int i = 0; i < leo.length(); i++) imagenes(leo.getJSONObject(i), leo.getJSONObject(i).getString("g"));
        JSONArray ratos = new JSONArray();
        for (Datos.Rato r : x.ratos) ratos.put(new JSONArray().put(r.id).put(r.categoria).put(r.titulo).put(r.detalle).put(r.inicio).put(r.duro).put(r.origen));
        JSONArray deseos = new JSONArray();
        for (String[] d : datos.deseos()) deseos.put(new JSONArray(Arrays.asList(d)));

        JSONArray recs = Calculo.recomendar(x.obras, x.catalogo, datos.deseos());

        JSONObject aj = new JSONObject().put("umbral", a.getInt("umbral", 88)).put("clave", catalogo.clave().length() > 0).put("catalogo", a.getBoolean("catalogo", true))
                .put("error", a.getString("catalogo_error", "")).put("subsSolos", a.getBoolean("subs_solos", true)).put("entrada", fuentes.camino(Fuentes.ENTRADA)).put("fallos", lecturas.fallos).put("subs", Subtitulos.clave(this).length() > 0).put("osub", Subtitulos.respaldo(this).length() > 0).put("subsAuto", a.getBoolean("subs_auto", true)).put("subsEstado", a.getString("subs_estado", "")).put("copias", fuentes.estadoCopias())
                .put("hayCopias", fuentes.hayCopias()).put("instala", puedeInstalar()).put("widget", AppWidgetManager.getInstance(this).getAppWidgetIds(new ComponentName(this, Widget.class)).length > 0).put("configurado", a.getBoolean("configurado", false)).put("version", version());
        StatFs disco = new StatFs(Environment.getExternalStorageDirectory().getPath());
        return new JSONObject().put("ahora", System.currentTimeMillis()).put("permiso", datos.puedeLeer()).put("libre", disco.getAvailableBytes()).put("disco", disco.getTotalBytes())
                .put("obras", obras).put("lecturas", leo).put("entrada", llegado).put("sueltos", sueltos()).put("ajenos", nombres(ajenos)).put("letra", datos.dato("letra", "")).put("sub", subs()).put("ratos", ratos).put("abiertas", datos.abiertas()).put("deseos", deseos).put("recs", recs).put("dobles", dobles(x.todas)).put("ajustes", aj.put("vlc", instalada(Ver.VLC)));
    }

    /** Lo que espera en la carpeta de entrada: {documento, nombre, categoría, título, detalle, bytes, a dónde va o "" si falta elegirla, subtítulos}. */
    private JSONArray entrada(Datos.Foto x) throws JSONException {
        JSONArray r = new JSONArray();
        for (Fuentes.Llegado l : fuentes.entrada(tuyos(x), obliga, x.todas, sueltos = new ArrayList<Fuentes.Suelto>(), ajenos = new ArrayList<Fuentes.Archivo>())) {
            String c = fuentes.camino(Fuentes.ENTRADA) + "/" + Fuentes.dentroDe(l.d.k);
            r.put(new JSONArray().put(l.a.id).put(l.a.nombre).put(l.d.k).put(l.d.titulo).put(l.d.etiqueta).put(l.a.bytes).put(c + (l.d.carpeta.length() > 0 ? "/" + l.d.carpeta : "")).put(l.subs.size()));
        }
        return r;
    }

    /** Lo que tienes dos veces y aún no has decidido: [título, detalle, [[id, archivo, calidad, bytes, duración]...]]. Primero lo último que ha llegado. */
    private JSONArray dobles(List<Ficha> todas) throws JSONException {
        JSONArray r = new JSONArray();
        Map<String, String> vistos = datos.datos("dobles|");
        for (List<Ficha> l : Calculo.dobles(todas)) {
            JSONArray v = new JSONArray();
            boolean nuevo = false;
            for (Ficha f : l) { v.put(new JSONArray().put(f.archivo).put(f.ruta.substring(f.ruta.lastIndexOf('/') + 1)).put(f.alto).put(f.bytes).put(f.duracion)); if (!vistos.containsKey("dobles|" + f.archivo)) nuevo = true; }
            if (nuevo) r.put(new JSONArray().put(l.get(0).titulo).put(l.get(0).episodio() ? l.get(0).etiqueta() : "").put(v));
        }
        return r;
    }

    /** Cómo es el subtítulo que se ha bajado para cada capítulo. */
    private JSONObject subs() throws JSONException {
        JSONObject r = new JSONObject();
        for (Map.Entry<String, String> e : datos.datos("sub|").entrySet()) if (!e.getValue().startsWith("no")) r.put(e.getKey().substring(4), e.getValue());
        return r;
    }

    private volatile List<Fuentes.Suelto> sueltos = new ArrayList<Fuentes.Suelto>();
    private volatile List<Fuentes.Archivo> ajenos = new ArrayList<Fuentes.Archivo>();

    private JSONArray sueltos() throws JSONException {
        JSONArray r = new JSONArray();
        for (Fuentes.Suelto s : sueltos) {
            JSONArray o = new JSONArray();
            for (String[] x : s.opciones) o.put(new JSONArray(Arrays.asList(x)));
            r.put(new JSONArray().put(s.a.id).put(s.a.nombre).put(s.para).put(o));
        }
        return r;
    }

    private void llegar() { try { llegado = entrada(foto); } catch (JSONException e) { throw new IllegalStateException(e); } }

    private static JSONArray nombres(List<Fuentes.Archivo> l) { JSONArray r = new JSONArray(); for (Fuentes.Archivo a : l) r.put(a.nombre); return r; }

    private static Map<String, String> tuyos(Datos.Foto x) {
        Map<String, String> r = new HashMap<String, String>();
        String e = "/storage/emulated/0/";
        for (Obra o : x.obras) for (Ficha f : o.caps) if (f.ultima > 0 || f.ruta.startsWith(e)) { if (!r.containsKey(o.grupo) || f.ultima > 0) r.put(o.grupo, o.tipo); }
        return r;
    }

    private static boolean tiene(Obra o, int[] x) { for (Ficha f : o.caps) if (f.temporada == x[0] && f.capitulo == x[1]) return true; return false; }

    private void imagenes(JSONObject j, String g) throws JSONException {
        if (Catalogo.imagen(this, "portadas", g).exists()) j.put("img", "portadas/" + Catalogo.nombre(g) + ".jpg");
        if (Catalogo.imagen(this, "fondos", g).exists()) j.put("fondo", "fondos/" + Catalogo.nombre(g) + ".jpg");
    }

    private int umbral() { return getSharedPreferences("ajustes", MODE_PRIVATE).getInt("umbral", 88); }

    /** Vídeo: tumbado y sin barras, con la página transparente encima. Lector: de pie, sin que se apague. */
    @SuppressWarnings("deprecation") private void ponerPantalla(String modo) {
        boolean video = modo.equals("video");
        if (modo.length() > 0) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(video ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        getWindow().getDecorView().setSystemUiVisibility(video ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION : 0);
        web.setBackgroundColor(video ? 0 : getColor(R.color.fondo));
        raiz.setBackgroundColor(video ? 0xFF000000 : getColor(R.color.fondo));
    }

    /** Si Android ya deja a Hop instalar sus actualizaciones. Existe desde Android 8 y aquí se compila contra uno anterior. */
    private boolean puedeInstalar() { try { return (Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(getPackageManager()); } catch (ReflectiveOperationException e) { return true; } }

    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return ""; } }
    private boolean instalada(String p) { try { getPackageManager().getPackageInfo(p, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; } }

    // ---- Lo que tocas en la página

    private Teles teles;
    private final java.util.concurrent.atomic.AtomicInteger pedidoTele = new java.util.concurrent.atomic.AtomicInteger();
    private void cuentaTeles() {
        JSONArray a = new JSONArray();
        for (Tele.Destino d : teles.hay.values()) a.put(new JSONArray().put(d.id).put(d.nombre));
        js("telesHay(" + a + "," + teles.buscando + "," + JSONObject.quote(teles.cuenta) + ")");
    }

    private void hacer(final Runnable r) { runOnUiThread(r); }
    private void cambiar(final Runnable r) { fondo.execute(new Runnable() { @Override public void run() { r.run(); mandar(); Widget.actualizar(Inicio.this); } }); }
    private void abrir(Intent i) { try { startActivity(i); } catch (ActivityNotFoundException e) { avisar("No hay ninguna app para abrir eso"); } }
    /** Lo enseña la página, por encima de la barra de abajo; Android no deja elegir dónde salen sus avisos. */
    private void avisar(String s) { if (lista) js("cartel(" + JSONObject.quote(s) + ")"); else Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    public final class Puente {
        @JavascriptInterface public void lista() { hacer(new Runnable() { @Override public void run() { lista = true; mandado = null; margenes(); cargar(); } }); }
        @JavascriptInterface public void ver(final String id) { hacer(new Runnable() { @Override public void run() { startActivity(Ver.abrir(Inicio.this, Long.parseLong(id))); } }); }
        @JavascriptInterface public void subtitulo(final String id) {
            hacer(new Runnable() { @Override public void run() {
                subDe = id;
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra("android.provider.extra.INITIAL_URI", fuentes.desde()), SUBTITULO); }
                catch (ActivityNotFoundException e) { avisar("Falta la app Archivos de Android"); }
            } });
        }
        /** {puesto: nombre o "", hay: [[cuál, nombre, dónde]]} */
        @JavascriptInterface public String cercaSubs(String id) {
            Ficha f = datos.buscar(Long.parseLong(id));
            try {
                JSONArray l = new JSONArray();
                if (f == null) return "{}";
                for (String[] x : fuentes.cerca(f.ruta)) l.put(new JSONArray(Arrays.asList(x)));
                String s = fuentes.subtitulo(f.ruta);
                return new JSONObject().put("puesto", s == null ? "" : s.substring(s.lastIndexOf('/') + 1)).put("alcanza", fuentes.alcanza(f.ruta)).put("hay", l).toString();
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }
        @JavascriptInterface public void tieneSubs(final String id) {
            pide.execute(new Runnable() { @Override public void run() {
                Ficha f = datos.buscar(Long.parseLong(id));
                if (f != null) js("tieneSubs(" + JSONObject.quote(id) + "," + JSONObject.quote(Subtitulos.tiene(Inicio.this, f, fuentes)) + ")");
            } });
        }
        @JavascriptInterface public void usarSub(final String id, final String cual) {
            fondo.execute(new Runnable() { @Override public void run() {
                Ficha f = datos.buscar(Long.parseLong(id));
                String e = f == null ? "Ese vídeo ya no está" : fuentes.usar(f.ruta, cual);
                js("subUsado(" + (e == null ? "null" : JSONObject.quote(e)) + ")");
                llegar(); mandar();
            } });
        }
        // ---- Lectores
        @JavascriptInterface public void pantalla(final String modo) { hacer(new Runnable() { @Override public void run() { ponerPantalla(modo); } }); }
        /** Hora y batería en oscuro cuando debajo hay papel o blanco. */
        @SuppressWarnings("deprecation") @JavascriptInterface public void barra(final boolean oscura) {
            hacer(new Runnable() { @Override public void run() {
                View v = getWindow().getDecorView();
                int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                v.setSystemUiVisibility(oscura ? v.getSystemUiVisibility() | f : v.getSystemUiVisibility() & ~f);
            } });
        }
        @JavascriptInterface public String idioma(String g) { return lecturas.idioma(g); }
        @JavascriptInterface public String capitulo(String g, int i) { return lecturas.capitulo(g, i); }
        @JavascriptInterface public void pagina(final String g, final String clave, final String nombre, final int n, final int paginas) { fondo.execute(new Runnable() { @Override public void run() { datos.leido(g, clave, nombre, n, false, paginas); } }); }
        @JavascriptInterface public void leido(final String g, final String clave, final String nombre, final int paginas, final boolean si) { fondo.execute(new Runnable() { @Override public void run() { datos.leido(g, clave, nombre, 0, si, paginas); repasar(); } }); }
        @JavascriptInterface public void libro(final String g, final String titulo, final double pos, final boolean acabado) { fondo.execute(new Runnable() { @Override public void run() { datos.leido(g, "libro", titulo, pos, acabado, 0); } }); }
        /** El rato que llevas leyendo: se guarda en cada página, así que no se pierde aunque Android cierre la app. */
        @JavascriptInterface public void leyendo(final String k, final String titulo, final String detalle, final String inicio, final int ms) { fondo.execute(new Runnable() { @Override public void run() { datos.actividad(k, titulo, detalle, Long.parseLong(inicio), ms, "lectura", inicio); } }); }
        @JavascriptInterface public void dato(final String k, final String v) { if (k.matches("(sentido|vel|saltos|dobles|fondo|elige)\\|.*|letra")) fondo.execute(new Runnable() { @Override public void run() { datos.guardarDato(k, v); } }); }
        @JavascriptInterface public void cerrado() { fondo.execute(new Runnable() { @Override public void run() { repasar(); } }); }

        // ---- Reproductor
        // ---- Ver en la tele
        @JavascriptInterface public void teles(final boolean si) { hacer(new Runnable() { @Override public void run() {
            if (teles == null) teles = new Teles(Inicio.this, new Teles.Avisa() { @Override public void hay() { cuentaTeles(); } });
            if (si) { teles.buscar(); cuentaTeles(); } else teles.parar();
        } }); }
        /** A la tele con ese id; vacío para volver al móvil. */
        @JavascriptInterface public void llevar(final String id) { hacer(new Runnable() { @Override public void run() { if (id.length() == 0) rep.llevar(null); else if (teles != null && teles.hay.get(id) != null) rep.llevar(teles.hay.get(id)); } }); }
        /** Los subtítulos que tiene que poner la tele, con el ajuste que lleven en ese momento. Sin cual, ninguno. */
        @JavascriptInterface public void teleSubs(final String id, final String cual, final double escala, final int ms, final boolean negro) {
            final int t = pedidoTele.incrementAndGet();
            new Thread() { @Override public void run() {
                List<Srt.Frase> l = cual.length() == 0 ? new java.util.ArrayList<Srt.Frase>() : Srt.mover(frasesDe(Long.parseLong(id), cual), escala, ms);
                final byte[] b = l.isEmpty() ? null : Srt.vtt(l).getBytes(java.nio.charset.Charset.forName("UTF-8"));
                hacer(new Runnable() { @Override public void run() { if (t == pedidoTele.get()) rep.texto(id, b, Cast.estilo(negro)); } });
            } }.start();
        }
        @JavascriptInterface public String volumen() { return String.valueOf(rep.volumen()); }
        @JavascriptInterface public void abrirVideo(final String id, final int ms) {
            final int turno = turnos.incrementAndGet();
            fondo.execute(new Runnable() { @Override public void run() {
                final Ficha f = datos.buscar(Long.parseLong(id));
                final boolean vlc = f != null && Dentro.pega(Inicio.this, f.archivo) != null;
                if (vlc) Vlc.arrancar(Inicio.this); // que tarde aquí y no en el hilo de la pantalla
                hacer(new Runnable() { @Override public void run() { if (turno != turnos.get()) return; if (f == null) js("motorFallo('Ese vídeo ya no está en el móvil')"); else { rep.abrir(f, ms, umbral(), vlc); comprobar(f); } } });
            } });
        }
        @JavascriptInterface public void motor(final String que, final String v) { hacer(new Runnable() { @Override public void run() { rep.mandar(que, v); } }); }
        @JavascriptInterface public void cerrarVideo() { turnos.incrementAndGet(); comprobar(null); hacer(new Runnable() { @Override public void run() { rep.cerrar(umbral()); fondo.execute(new Runnable() { @Override public void run() { mandar(); Widget.actualizar(Inicio.this); } }); } }); }
        /** Qué subtítulos hay para este vídeo y cuál conviene poner. */
        @JavascriptInterface public void subsDe(final String id) { new Thread() { @Override public void run() { subsHay(Long.parseLong(id)); } }.start(); }
        @JavascriptInterface public void frases(final String id, final String cual) {
            new Thread() { @Override public void run() {
                JSONArray r = new JSONArray();
                for (Srt.Frase f : frasesDe(Long.parseLong(id), cual)) r.put(new JSONArray().put(f.de).put(f.a).put(f.texto));
                js("frasesListas(" + JSONObject.quote(id) + "," + JSONObject.quote(cual) + "," + r + ")");
            } }.start();
        }
        /** Compara con los otros subtítulos del vídeo o con su sonido. */
        @JavascriptInterface public void recolocar(final String id, final String cual) {
            new Thread() { @Override public void run() {
                long n = Long.parseLong(id);
                List<Srt.Frase> l = frasesDe(n, cual);
                Sincro.Ajuste ya = Dentro.deprisa(Inicio.this, n, l, cual.startsWith("m") ? Integer.parseInt(cual.substring(1)) : -1, new java.util.ArrayList<Sincro.Muestra>());
                if (ya != null && Sincro.poco(ya, l)) { js("recolocado(" + JSONObject.quote(id) + "," + ya.escala + "," + ya.ms + ")"); return; }
                boolean[] ref = null; // con unos trozos no está claro, o sale mucho: ahora sí, entero
                for (Mkv.Pista p : Dentro.pistas(Inicio.this, n, true)) if (ref == null && p.deTexto() && !p.carteles() && p.frases.size() > 40 && !cual.equals("m" + p.numero)) ref = Sincro.habla(p.frases);
                Sincro.Ajuste a = ref == null ? null : Sincro.buscar(ref, frasesDe(n, cual));
                if (a == null) { ref = Dentro.oir(Inicio.this, n); a = ref == null ? null : Sincro.buscar(ref, frasesDe(n, cual)); }
                js("recolocado(" + JSONObject.quote(id) + "," + (a == null ? "null,0" : a.escala + "," + a.ms) + ")");
            } }.start();
        }
        /** Deja el subtítulo ya colocado junto al vídeo, para que la próxima vez salga bien. */
        @JavascriptInterface public void guardarAjuste(final String id, final String cual, final double escala, final int ms) {
            fondo.execute(new Runnable() { @Override public void run() {
                Ficha f = datos.buscar(Long.parseLong(id));
                if (f == null) return;
                try { Subtitulos.guardar(fuentes, f, Srt.mover(frasesDe(f.archivo, cual), escala, ms)); datos.guardarDato("sub|" + f.clave(), "a mano"); }
                catch (final IOException e) { hacer(new Runnable() { @Override public void run() { avisar(e.getMessage()); } }); }
            } });
        }

        // ---- Ordenar lo que llega por cable
        @JavascriptInterface public void obligar(final String id, final String k) { obliga.put(id, k); cambiar(new Runnable() { @Override public void run() { llegar(); } }); }
        @JavascriptInterface public void ordenar(final String ids, final String subs) {
            fondo.execute(new Runnable() { @Override public void run() {
                List<Fuentes.Llegado> l = new ArrayList<Fuentes.Llegado>();
                int puestos = 0, fallan = 0;
                try {
                    JSONArray j = new JSONArray(ids);
                    java.util.Set<String> si = new java.util.HashSet<String>();
                    for (int i = 0; i < j.length(); i++) si.add(j.getString(i));
                    List<Fuentes.Suelto> s = new ArrayList<Fuentes.Suelto>();
                    for (Fuentes.Llegado x : fuentes.entrada(tuyos(foto), obliga, foto.todas, s, null)) if (si.contains(x.a.id)) l.add(x);
                    JSONObject para = new JSONObject(subs);
                    for (Fuentes.Suelto x : s) {
                        String p = para.optString(x.a.id);
                        if (p.startsWith("e")) { for (Fuentes.Llegado v : l) if (v.a.id.equals(p.substring(1))) v.subs.add(x.a); }
                        else if (p.startsWith("v")) { Ficha f = datos.buscar(Long.parseLong(p.substring(1))); if (f != null && fuentes.llevarSub(x.a, f.ruta)) puestos++; else fallan++; }
                    }
                } catch (JSONException e) { throw new IllegalStateException(e); }
                final String m = (l.isEmpty() ? "" : fuentes.mover(l) + (puestos + fallan > 0 ? ". " : "")) + (puestos > 0 ? (puestos == 1 ? "1 subtítulo puesto" : puestos + " subtítulos puestos") : "") + (fallan > 0 ? (puestos > 0 ? ". " : "") + fallan + " subtítulos no se han podido mover" : "");
                hacer(new Runnable() { @Override public void run() { avisar(m); cargar(); } });
            } });
        }

        // ---- Subtítulos de OpenSubtitles
        @JavascriptInterface public void buscarSubs(final String id) {
            pide.execute(new Runnable() { @Override public void run() {
                String r, e = null;
                try {
                    Ficha f = datos.buscar(Long.parseLong(id));
                    if (f == null) throw new IOException("404");
                    r = Subtitulos.buscar(Inicio.this, f, datos).toString();
                } catch (IOException x) { r = "[]"; e = Subtitulos.error(x); }
                catch (JSONException x) { r = "[]"; e = "Respuesta de SubDL que no entiendo"; }
                js("subsLista(" + JSONObject.quote(id) + "," + r + "," + (e == null ? "null" : JSONObject.quote(e)) + "," + JSONObject.quote(Subtitulos.rastro) + ")");
            } });
        }
        @JavascriptInterface public void bajarSub(final String id, final String sub) {
            pide.execute(new Runnable() { @Override public void run() {
                String e = null;
                try {
                    Ficha f = datos.buscar(Long.parseLong(id));
                    if (f == null) e = "Ese vídeo ya no está";
                    else if (!fuentes.alcanza(f.ruta)) e = "Este vídeo está fuera de la carpeta de Hop. Muévelo dentro";
                    else { if (Subtitulos.elegido(Inicio.this, f, sub, fuentes, datos) == null) e = "Ese archivo no trae subtítulos que se puedan leer"; else if (datos.dato("elige|" + f.grupo(), "").length() > 0) datos.guardarDato("elige|" + f.grupo(), "x|"); }
                } catch (IOException x) { e = Subtitulos.error(x); }
                catch (JSONException x) { e = "Respuesta de SubDL que no entiendo"; }
                js("subPuesto(" + (e == null ? "null" : JSONObject.quote(e)) + ")");

                if (e == null) cambiar(new Runnable() { @Override public void run() { } });
            } });
        }
        @JavascriptInterface public void claveSubs(final String clave) {
            pide.execute(new Runnable() { @Override public void run() {
                String e = Subtitulos.comprobar(Inicio.this, clave.trim());
                js("claveLista(" + (e == null ? "null" : JSONObject.quote(e)) + ")");
                if (e == null) hacer(new Runnable() { @Override public void run() { cargar(); } });
            } });
        }

        @JavascriptInterface public void claveRespaldo(final String clave) {
            pide.execute(new Runnable() { @Override public void run() {
                String e = Subtitulos.ponerRespaldo(Inicio.this, clave.trim());
                js("claveLista(" + (e == null ? "null" : JSONObject.quote(e)) + ")");
                if (e == null) hacer(new Runnable() { @Override public void run() { cargar(); } });
            } });
        }

        /** Busca ahora mismo todo lo que falte, sin esperar a cuando le toque. */
        @JavascriptInterface public void actualizarTodo() {
            pide.execute(new Runnable() { @Override public void run() {
                final Subtitulos.Paso p = new Subtitulos.Paso() { @Override public void va(String s) { js("actualizando(" + JSONObject.quote(s) + ")"); } };
                String e = null;
                if (Subtitulos.pedido) return;
                if (!Repaso.wifi(Inicio.this)) e = "Hace falta wifi";
                else try {
                    Subtitulos.pedido = true;
                    p.va("Mirando tu carpeta");
                    lecturas.mirar(); fuentes.actualizar();
                    foto = datos.foto();
                    catalogo.actualizar(foto, p);
                    if (!fondo.isShutdown()) fondo.execute(new Runnable() { @Override public void run() { mandar(); } });
                    Subtitulos.yaMismo(Inicio.this);
                    Subtitulos.repasar(getApplicationContext(), datos, fuentes, p);
                    catalogo.temporadas(foto, p);
                } finally { Subtitulos.pedido = false; }
                final String fin = "actualizado(" + (e == null ? "null" : JSONObject.quote(e)) + ")";
                if (fondo.isShutdown()) return;
                fondo.execute(new Runnable() { @Override public void run() { mandar(); lista(); Widget.actualizar(Inicio.this); js(fin); } });
            } });
        }

        // ---- Versiones nuevas
        @JavascriptInterface public void buscarVersion() {
            pide.execute(new Runnable() { @Override public void run() {
                String[] v = null; String e = null;
                try { v = Actualizar.mirar(); } catch (IOException x) { e = String.valueOf(x.getMessage()).matches("\\d{3}") ? "GitHub ha respondido con el error " + x.getMessage() : "No he podido conectar. Comprueba el wifi"; }
                catch (JSONException x) { e = "Respuesta de GitHub que no entiendo"; }
                version = v != null && Actualizar.nueva(v[0], version()) ? v : null;
                js("versionLista(" + (version == null ? "null,null" : JSONObject.quote(v[0]) + "," + JSONObject.quote(v[1])) + "," + (e == null ? "null" : JSONObject.quote(e)) + ")");
            } });
        }
        @JavascriptInterface public void instalar() {
            pide.execute(new Runnable() { @Override public void run() {
                final String[] v = version;
                if (v == null) return;
                try { fuentes.intentar(Fuentes.COPIAS); Actualizar.instalar(Inicio.this, v[2], v[3]); }
                catch (IOException e) { hacer(new Runnable() { @Override public void run() { avisar("No se ha podido descargar"); } }); }
            } });
        }

        @JavascriptInterface public void marcar(final String grupo, final int t, final int c, final boolean visto) {
            cambiar(new Runnable() { @Override public void run() { final Ficha f = ficha(grupo, t, c); if (f == null) return; if (visto) hacer(new Runnable() { @Override public void run() { rep.visto(f.clave()); } }); datos.marcar(f, visto); } });
        }
        @JavascriptInterface public void anteriores(final String grupo, final int t, final int c) {
            cambiar(new Runnable() { @Override public void run() { Ficha f = ficha(grupo, t, c); if (f != null) datos.marcarAnteriores(f); } });
        }
        @JavascriptInterface public void corregir(final String id, final String nombre) {
            cambiar(new Runnable() { @Override public void run() { Ficha f = datos.buscar(Long.parseLong(id)); if (f != null) { datos.corregir(f, nombre); renombrado(f); } } });
            fondo.execute(new Runnable() { @Override public void run() { enLaRed(); } }); // la portada, ya
        }
        /** De Pelis o de una serie otra vez a YouTube. La serie vuelve entera. */
        @JavascriptInterface public void aYoutube(final String id) {
            cambiar(new Runnable() { @Override public void run() {
                Ficha f = datos.buscar(Long.parseLong(id));
                if (f == null) return;
                List<Ficha> l = new ArrayList<Ficha>();
                for (Ficha x : datos.todo()) if (x.archivo >= 0 && x.grupo().equals(f.grupo()) && Nombres.deYoutube(x.ruta)) l.add(x);
                if (f.episodio()) datos.guardarDato(Datos.SERIE_YT + Nombres.normal(f.titulo), "");
                for (Ficha x : l) datos.sinCorregir(x);
                for (Ficha x : l) renombrado(x);
            } });
        }
        /** Un vídeo de YouTube es de una serie: lo dice su título, y con él entran los demás capítulos que haya y los que lleguen. */
        @JavascriptInterface public void esSerie(final String id) {
            cambiar(new Runnable() { @Override public void run() {
                Ficha f = datos.buscar(Long.parseLong(id)), e = f == null ? null : Nombres.capituloYoutube(f.ruta);
                if (f == null) return;
                if (e == null) { js("pideCapitulo(" + JSONObject.quote(id) + ")"); return; }
                enSerie(f, e.titulo, e.temporada, e.capitulo);
            } });
            fondo.execute(new Runnable() { @Override public void run() { enLaRed(); } });
        }
        /** Lo mismo cuando el título no lo decía y lo has escrito tú. */
        @JavascriptInterface public void esCapitulo(final String id, final String serie, final int t, final int c) {
            cambiar(new Runnable() { @Override public void run() {
                Ficha f = datos.buscar(Long.parseLong(id));
                if (f == null) return;
                enSerie(f, serie.replace('/', '-').trim(), t, c);
            } });
            fondo.execute(new Runnable() { @Override public void run() { enLaRed(); } });
        }
        @JavascriptInterface public void olvidar(final String grupo) { cambiar(new Runnable() { @Override public void run() { datos.olvidar(grupo); } }); }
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

        @JavascriptInterface public void carpeta() {
            hacer(new Runnable() { @Override public void run() {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                            .putExtra("android.provider.extra.INITIAL_URI", fuentes.crear()), CARPETA);
                } catch (ActivityNotFoundException e) { avisar("Falta la app Archivos de Android"); }
            } });
        }
        @JavascriptInterface public void ajuste(final String k, final String v) {
            cambiar(new Runnable() { @Override public void run() {
                SharedPreferences.Editor e = getSharedPreferences("ajustes", MODE_PRIVATE).edit();
                if (k.equals("umbral")) e.putInt(k, Integer.parseInt(v)); else if (k.equals("catalogo") || k.equals("subs_auto") || k.equals("subs_solos") || k.equals("configurado")) e.putBoolean(k, v.equals("1"));
                e.apply();
            } });
        }
        @JavascriptInterface public void copiar() {
            fondo.execute(new Runnable() { @Override public void run() {
                fuentes.intentar(Fuentes.COPIAS);
                mandar();
                hacer(new Runnable() { @Override public void run() { avisar(fuentes.estadoCopias()); } });
            } });
        }
        @JavascriptInterface public void restaurar() {
            hacer(new Runnable() { @Override public void run() {
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), RESTAURAR); }
                catch (ActivityNotFoundException e) { avisar("Falta la app Archivos de Android"); }
            } });
        }
        @JavascriptInterface public void clave(final String c) {
            pide.execute(new Runnable() { @Override public void run() {
                String e = catalogo.comprobar(c.trim());
                js("claveLista(" + (e == null ? "null" : JSONObject.quote(e)) + ")");
                if (e == null) cargar();
            } });
        }
        @JavascriptInterface public void web(final String cual) { hacer(new Runnable() { @Override public void run() { abrir(new Intent(Intent.ACTION_VIEW, Uri.parse(cual.equals("subs") ? "https://subdl.com/panel/api" : cual.equals("osub") ? "https://www.opensubtitles.com/es/consumers" : cual.equals("osub_alta") ? "https://www.opensubtitles.com/es/users/sign_up" : cual.equals("subdl") ? "https://subdl.com" : cual.equals("tmdb_api") ? "https://www.themoviedb.org/settings/api" : "https://www.themoviedb.org/signup"))); } }); }
        /** Lo que hay copiado, para no tener que pegar a mano una clave de 32 letras. */
        @JavascriptInterface public String pegar() {
            try { ClipData c = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip(); return c == null || c.getItemCount() == 0 ? "" : String.valueOf(c.getItemAt(0).coerceToText(Inicio.this)).trim(); }
            catch (RuntimeException e) { return ""; }
        }
        @JavascriptInterface public void permisoInstalar() { hacer(new Runnable() { @Override public void run() { abrir(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.fromParts("package", getPackageName(), null))); } }); }
        /** Android enseña el widget y pregunta si se añade. */
        @JavascriptInterface public void ponerWidget() {
            hacer(new Runnable() { @Override public void run() {
                boolean si = false;
                try { si = (Boolean) AppWidgetManager.class.getMethod("requestPinAppWidget", ComponentName.class, Bundle.class, PendingIntent.class).invoke(AppWidgetManager.getInstance(Inicio.this), new ComponentName(Inicio.this, Widget.class), null, null); }
                catch (ReflectiveOperationException e) { si = false; }
                if (!si) avisar("Tu pantalla de inicio no deja hacerlo desde aquí. Mantén pulsado un hueco y entra en Widgets");
            } });
        }
        @JavascriptInterface public void portapapeles(final String s) {
            hacer(new Runnable() { @Override public void run() { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("texto", s)); } });
        }
        @JavascriptInterface public void permiso() {
            hacer(new Runnable() { @Override public void run() {
                // Android solo deja preguntar un par de veces; después hay que ir a sus ajustes
                SharedPreferences a = getSharedPreferences("ajustes", MODE_PRIVATE);
                boolean nunca = !a.getBoolean("permiso_pedido", false);
                a.edit().putBoolean("permiso_pedido", true).apply();
                if (nunca || shouldShowRequestPermissionRationale(Datos.permiso())) requestPermissions(new String[] { Datos.permiso() }, 1);
                else abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
            } });
        }
        /** Se queda con una de las que tienes repetidas. Si tu minuto estaba guardado en la otra, pasa a esta antes de borrarla. */
        @JavascriptInterface public void sustituir(final String queda, final String otras) {
            fondo.execute(new Runnable() { @Override public void run() {
                Ficha q = datos.buscar(Long.parseLong(queda));
                if (q == null) return;
                for (String s : otras.split(",")) {
                    Ficha f = datos.buscar(Long.parseLong(s));
                    if (f != null && !f.clave().equals(q.clave()) && f.ultima > q.ultima) { datos.corregir(q, f.titulo + (f.anio > 0 ? " (" + f.anio + ")" : "")); q = datos.buscar(q.archivo); }
                }
                borrar(otras);
            } });
        }
        /** Lo que está en la carpeta de Hop se borra con sus subtítulos. Para lo de fuera, Android enseña su propia confirmación. */
        @JavascriptInterface public void borrar(final String ids) {
            fondo.execute(new Runnable() { @Override public void run() {
                final List<Uri> fuera = new ArrayList<Uri>();
                long by = 0;
                int bien = 0, mal = 0;
                for (String s : ids.split(",")) {
                    Ficha f = datos.buscar(Long.parseLong(s));
                    if (f == null) continue;
                    if (!fuentes.alcanza(f.ruta)) { fuera.add(Datos.uri(f.archivo)); continue; }
                    if (fuentes.borrar(f)) { bien++; by += f.bytes; datos.guardarDato("sub|" + f.clave(), ""); } // si lo vuelves a meter, se buscan otra vez
                    else { mal++; fuera.add(Datos.uri(f.archivo)); }
                }
                mandar();
                Widget.actualizar(Inicio.this);
                if (bien > 0) { final String m = "Borrado: " + String.format(new Locale("es"), by < 1e9 ? "%.0f MB" : "%.1f GB", by < 1e9 ? by / 1e6 : by / 1e9) + " libres más"; hacer(new Runnable() { @Override public void run() { avisar(m); } }); }
                if (!fuera.isEmpty()) hacer(new Runnable() { @Override public void run() { pedirBorrar(fuera); } });
            } });
        }
    }

    private void pedirBorrar(List<Uri> l) {
        try {
            // createDeleteRequest existe desde Android 11 y aquí se compila contra uno anterior
            PendingIntent p = (PendingIntent) MediaStore.class.getMethod("createDeleteRequest", ContentResolver.class, java.util.Collection.class).invoke(null, getContentResolver(), l);
            startIntentSenderForResult(p.getIntentSender(), BORRAR, null, 0, 0, 0);
        } catch (ReflectiveOperationException e) { avisar("Android no ha dejado borrarlo" + (e.getCause() == null || e.getCause().getMessage() == null ? "" : ": " + e.getCause().getMessage())); }
        catch (IntentSender.SendIntentException e) { avisar("Android no ha dejado borrarlo"); }
    }

    /** Este entra porque lo dices tú; los demás, solo los que no dejan dudas. */
    private void enSerie(Ficha este, String titulo, int t, int c) {
        List<Ficha> antes = datos.todo();
        String ya = datos.dato(Datos.SERIE_YT + Nombres.normal(titulo), ""), tipo = ya.length() > 0 ? ya.substring(0, ya.indexOf('|')) : Ficha.SERIE, grupo = "s|" + Nombres.normal(titulo);
        for (Ficha f : antes) if (ya.length() == 0 && f.grupo().equals(grupo) && f.archivo >= 0 && !Nombres.deYoutube(f.ruta)) { tipo = f.tipo; titulo = f.titulo; } // ya la tenías de otro sitio
        datos.serieYoutube(titulo, tipo, ya.length() > 0 ? Long.parseLong(ya.split("\\|", 3)[1]) : este.duracion);
        Ficha y = datos.buscar(este.archivo);
        if (y == null || !y.grupo().equals(grupo) || y.capitulo != c || y.temporada != t) datos.corregir(este, String.format(Locale.ROOT, "%s S%02dE%02d", titulo, t, c));
        int n = 0, dudas = 0;
        for (Ficha f : antes) if (f.archivo >= 0 && Nombres.deYoutube(f.ruta)) {
            Ficha d = datos.buscar(f.archivo);
            if (d == null) continue;
            if (!d.grupo().equals(grupo)) { Ficha q = Nombres.capituloYoutube(f.ruta); if (q != null && q.grupo().equals(grupo)) dudas++; continue; }
            datos.pasarHistoria(f, d);
            n++;
        }
        final String m = (n == 1 ? "1 capítulo de " : n + " capítulos de ") + titulo + (dudas == 0 ? "" : dudas == 1 ? ". Otro que no tengo claro se queda en YouTube" : ". Otros " + dudas + " que no tengo claros se quedan en YouTube");
        js("enSerie(" + JSONObject.quote(grupo) + ")");
        hacer(new Runnable() { @Override public void run() { avisar(m); } });
    }

    private void renombrado(Ficha antes) { Ficha f = datos.buscar(antes.archivo); if (f != null) datos.pasarHistoria(antes, f); }

    private void subsHay(long id) {
        Ficha f = datos.buscar(id);
        if (f == null) return;
        JSONArray r = new JSONArray();
        String pon = "", suelto = fuentes.subtitulo(f.ruta), espanol = "";
        int rp = -9, re = -9; // de qué español es cada uno: el de España pasa delante
        boolean oido = false; // la primera pista de audio es la que suena
        boolean bueno = Subtitulos.vale(suelto, fuentes);
        try {
            if (suelto != null) { boolean v = bueno; r.put(new JSONArray().put("x").put(!v ? "Archivo" : Srt.region(frasesDe(id, "x")) < 0 ? "Español latino" : "Español")); if (v) espanol = "x"; }
            boolean primera = true;
            for (Mkv.Pista p : Dentro.pistas(this, id, false)) {
                if (p.tipo == 2 && primera) { oido = p.espanol(); primera = false; }
                if (!p.deTexto()) continue;
                String n = Reproductor.idioma(p.idioma, r.length()) + (p.carteles() ? ", solo carteles" : p.nombre.length() > 0 && p.nombre.length() < 24 ? ", " + p.nombre : "");
                r.put(new JSONArray().put("m" + p.numero).put(n));
                if (!p.espanol() || espanol.equals("x") && !p.carteles()) continue;
                if (!p.carteles()) { if (p.region() > re) { re = p.region(); espanol = "m" + p.numero; } } else if (oido && p.region() > rp) { rp = p.region(); pon = "m" + p.numero; }
            }
        } catch (RuntimeException e) { return; }
        js("subsHay(" + JSONObject.quote(String.valueOf(id)) + "," + r + "," + JSONObject.quote(bueno ? "x" : oido ? pon : espanol.length() == 0 && suelto != null ? "x" : espanol) + "," + JSONObject.quote(elegido(datos.dato("elige|" + f.grupo(), ""), r, suelto != null && datos.dato("sub|" + f.clave(), "").equals("a mano"))) + ")"); // el que has dejado junto al vídeo va puesto siempre
    }

    /** Los que elegiste la última vez en este título, "m3|Español": el mismo o, en otro capítulo, el que se llame igual. Si los moviste a mano, los que dejaste. Vacío si no has elegido o no están. */
    static String elegido(String dato, JSONArray hay, boolean aMano) {
        if (dato.equals("0")) return "0";
        String[] x = dato.split("\\|", 2);
        if (x.length < 2) return "";
        if (aMano) return "x";
        String igual = "";
        for (int i = 0; i < hay.length(); i++) {
            JSONArray s = hay.optJSONArray(i);
            boolean n = s.optString(1).equals(x[1]);
            if (s.optString(0).equals(x[0]) && (n || x[0].equals("x"))) return x[0];
            if (n && igual.length() == 0) igual = s.optString(0);
        }
        return igual;
    }

    private List<Srt.Frase> frasesDe(long id, String cual) {
        if (cual.equals("x")) {
            Ficha f = datos.buscar(id);
            String s = f == null ? null : fuentes.subtitulo(f.ruta);
            try { return s == null ? new ArrayList<Srt.Frase>() : Srt.leer(Srt.texto(fuentes.leer(s))); } catch (IOException e) { return new ArrayList<Srt.Frase>(); }
        }
        for (Mkv.Pista p : Dentro.pistas(this, id, true)) if (cual.equals("m" + p.numero)) return p.frases;
        return new ArrayList<Srt.Frase>();
    }

    private void repasar() { lecturas.progreso(); mandar(); Widget.actualizar(this); }

    private Ficha ficha(String grupo, int t, int c) {
        Ficha r = null;
        for (Ficha f : datos.todo()) if (f.grupo().equals(grupo) && f.temporada == t && f.capitulo == c && (r == null || f.archivo >= 0)) r = f;
        Datos.Foto x = foto;
        if (r == null && x != null && c > 0) for (Obra o : x.obras) if (o.grupo.equals(grupo)) { r = new Ficha(); r.tipo = o.tipo; r.titulo = o.titulo; r.temporada = t; r.capitulo = c; } // uno que no tienes: también se puede marcar
        return r;
    }

    @Override protected void onActivityResult(final int que, int r, Intent d) {
        super.onActivityResult(que, r, d);
        if (r != RESULT_OK) return;
        if (que == BORRAR) { cargar(); return; }
        if (d == null || d.getData() == null) return;
        if (que == SUBTITULO) {
            final String id = subDe;
            final Uri u = d.getData();
            if (id == null) { avisar("Vuelve a elegirlo"); return; } // Android cerró la app mientras elegías
            fondo.execute(new Runnable() { @Override public void run() {
                Ficha f = datos.buscar(Long.parseLong(id));
                String e = f == null ? "Ese vídeo ya no está" : fuentes.ponerSubtitulo(f.ruta, u);
                final String m = e != null ? e : "Subtítulo puesto en " + f.titulo + (f.episodio() ? " " + f.etiqueta() : "");
                hacer(new Runnable() { @Override public void run() { avisar(m); } });
                js("if(V)P.subsDe(" + JSONObject.quote(id) + ");P.tieneSubs(" + JSONObject.quote(id) + ")");
            } });
            return;
        }
        if (que == RESTAURAR) { restaurar(d.getData()); return; }
        try {
            if (fuentes.elegirHop(d.getData())) obliga.clear(); else avisar("Elige una carpeta que esté dentro del almacenamiento interno");
        } catch (SecurityException e) { avisar("Android no deja usar esa carpeta"); }
        cargar();
    }

    private void restaurar(final Uri u) {
        fondo.execute(new Runnable() { @Override public void run() {
            String m;
            try {
                InputStream i = getContentResolver().openInputStream(u);
                if (i == null) throw new IOException("no se puede leer");
                try { datos.importar(new String(Zip.todo(i), "UTF-8")); } finally { i.close(); }
                m = "Copia recuperada";
            } catch (IOException e) { m = "No se ha cambiado nada: " + e.getMessage(); }
            catch (JSONException e) { m = "No se ha cambiado nada: " + e.getMessage(); }
            final String s = m;
            hacer(new Runnable() { @Override public void run() { avisar(s); cargar(); } });
        } });
    }
}
