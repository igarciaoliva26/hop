package es.ivan.hop;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.FileInputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Subtítulos en español de OpenSubtitles.com, con tu clave gratuita. */
final class Subtitulos {
    private Subtitulos() { }

    private static final String API = "https://api.opensubtitles.com/api/v1/";

    /** La huella que usa OpenSubtitles: tamaño más los primeros y los últimos 64 KB. Identifica tu archivo exacto, así que el subtítulo ya viene sincronizado. */
    static String huella(FileChannel c) throws IOException {
        long n = c.size(), h = n;
        if (n < 131072) return null;
        for (long desde : new long[] { 0, n - 65536 }) {
            ByteBuffer b = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN);
            while (b.hasRemaining()) if (c.read(b, desde + b.position()) <= 0) throw new IOException("archivo cortado");
            b.flip();
            while (b.remaining() >= 8) h += b.getLong();
        }
        return String.format("%016x", h);
    }

    /** Los parámetros van en orden alfabético y en minúsculas, como pide su documentación. */
    static String consulta(Ficha f, String huella) {
        try {
            return "subtitles?" + (f.episodio() ? "episode_number=" + f.capitulo + "&" : "") + "languages=es" + (huella == null ? "" : "&moviehash=" + huella)
                    + "&query=" + URLEncoder.encode(f.titulo.toLowerCase(java.util.Locale.ROOT), "UTF-8") + (f.episodio() ? "&season_number=" + f.temporada : "") + "&type=" + (f.episodio() ? "episode" : "movie") + (!f.episodio() && f.anio > 0 ? "&year=" + f.anio : "");
        } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    private static SharedPreferences ajustes(Context c) { return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE); }
    static boolean lista(Context c) { return ajustes(c).getString("opensubtitles", "").length() > 0; }

    /** El subtítulo que ya tiene este vídeo vale si es tuyo, si está en español o si no dice en qué idioma está. */
    static boolean vale(String sub) {
        if (sub == null) return false;
        String n = sub.substring(sub.lastIndexOf('/') + 1);
        return n.contains(".hop.") || Nombres.espanol(n) || !(" " + Nombres.normal(n) + " ").matches(".* (en|eng|english|ingles|fr|fre|french|pt|por|br|portuguese|it|ita|italian|de|ger|german|ja|jpn|japanese) (sdh |cc |forced )?(srt|ass|ssa|vtt|ttml) ");
    }

    /** Null si va bien. Con usuario, OpenSubtitles deja bajar más al día. Todo se guarda solo en este móvil y no entra en las copias. */
    static String comprobar(Context c, String clave, String usuario, String pase) {
        if (!clave.matches("[A-Za-z0-9]{16,64}")) return "Eso no parece la clave: son letras y números seguidos";
        try {
            Red.pedir(API + "subtitles?languages=es&query=dune", null, cabeceras(c, clave, null));
            String t = usuario.length() == 0 ? "" : entrar(c, clave, usuario, pase);
            ajustes(c).edit().putString("opensubtitles", clave).putString("os_usuario", usuario).putString("os_pase", usuario.length() == 0 ? "" : pase).putString("os_paso", t).putLong("os_fecha", System.currentTimeMillis()).remove("subs_espera").apply();
            return null;
        } catch (IOException e) { return error(e); }
        catch (JSONException e) { return "Respuesta de OpenSubtitles que no entiendo"; }
    }

    private static String entrar(Context c, String clave, String usuario, String pase) throws IOException, JSONException {
        try { return new JSONObject(Red.pedir(API + "login", new JSONObject().put("username", usuario).put("password", pase).toString(), cabeceras(c, clave, null))).getString("token"); }
        catch (IOException e) { throw "401".equals(e.getMessage()) ? new IOException("usuario") : e; }
    }

    /** El permiso de la cuenta dura un día. */
    private static String paso(Context c) throws IOException, JSONException {
        SharedPreferences a = ajustes(c);
        String u = a.getString("os_usuario", "");
        if (u.length() == 0) return null;
        if (System.currentTimeMillis() - a.getLong("os_fecha", 0) > 20 * 3600000L) a.edit().putString("os_paso", entrar(c, a.getString("opensubtitles", ""), u, a.getString("os_pase", ""))).putLong("os_fecha", System.currentTimeMillis()).apply();
        return a.getString("os_paso", null);
    }

    static JSONArray buscar(Context c, Ficha f) throws IOException, JSONException {
        String h = null;
        try {
            ParcelFileDescriptor p = c.getContentResolver().openFileDescriptor(Datos.uri(f.archivo), "r");
            if (p != null) { FileInputStream i = new ParcelFileDescriptor.AutoCloseInputStream(p); try { h = huella(i.getChannel()); } finally { i.close(); } }
        } catch (IOException e) { h = null; } // sin huella se busca por el nombre
        return ordenar(new JSONObject(Red.pedir(API + consulta(f, h), null, cabeceras(c, ajustes(c).getString("opensubtitles", ""), null))), f.ruta);
    }

    /** Si el propio vídeo ya lleva español, hablado o escrito, no hace falta bajar nada. */
    private static boolean enEspanol(Context c, Ficha f) {
        if ((" " + Nombres.normal(f.ruta.substring(f.ruta.lastIndexOf('/') + 1)) + " ").matches(".* (castellano|spanish|espanol|latino|esp|spa) .*")) return true;
        MediaExtractor x = new MediaExtractor();
        try {
            x.setDataSource(c, Datos.uri(f.archivo), null);
            for (int i = 0; i < x.getTrackCount(); i++) { String l = x.getTrackFormat(i).getString(MediaFormat.KEY_LANGUAGE); if (l != null && l.toLowerCase(java.util.Locale.ROOT).matches("(es|spa|esp)([-_].*)?")) return true; }
        } catch (IOException e) { return false; }
        catch (RuntimeException e) { return false; } // no sabe leer ese vídeo: mejor que sobre un subtítulo
        finally { x.release(); }
        return false;
    }

    /**
     * Con wifi, baja lo que falta para que luego esté sin conexión. Primero lo siguiente de lo que tienes a medias y después el resto.
     * Se para al llegar al límite del día y sigue al siguiente; lo que no encuentra lo vuelve a buscar a la semana.
     */
    static synchronized boolean repasar(Context c, Datos datos, Fuentes fuentes) {
        SharedPreferences a = ajustes(c);
        long ahora = System.currentTimeMillis();
        if (!lista(c) || !a.getBoolean("subs_auto", true) || ahora < a.getLong("subs_espera", 0) || !Repaso.wifi(c)) return false;
        List<Ficha> l = pendientes(datos.todo());
        int puestos = 0, quedan = 0, sin = 0;
        String error = null;
        for (Ficha f : l) {
            if (!fuentes.alcanza(f.ruta)) continue;
            String antes = datos.dato("sub|" + f.clave(), "");
            if (antes.equals("no hace falta") || vale(fuentes.subtitulo(f.ruta))) continue;
            if (antes.startsWith("no|") && ahora - Long.parseLong(antes.substring(3)) < 7 * 86400000L) { sin++; continue; }
            if (error != null) { quedan++; continue; }
            if (enEspanol(c, f)) { datos.guardarDato("sub|" + f.clave(), "no hace falta"); continue; }
            try {
                JSONArray r = buscar(c, f);
                JSONObject m = r.length() == 0 ? null : r.getJSONObject(0);
                if (m == null || m.getBoolean("auto")) { datos.guardarDato("sub|" + f.clave(), "no|" + ahora); sin++; continue; }
                String e = fuentes.ponerSubtitulo(f.ruta, bajar(c, m.getLong("id")), "srt");
                if (e != null) { error = e; quedan++; continue; }
                datos.guardarDato("sub|" + f.clave(), m.getBoolean("exacto") ? "exacto" : "parecido");
                puestos++;
                Thread.sleep(1500); // sin prisa: su servicio limita las peticiones seguidas
            } catch (IOException e) {
                error = error(e); quedan++;
                if ("406".equals(e.getMessage())) a.edit().putLong("subs_espera", ahora + 20 * 3600000L).apply();
            } catch (JSONException e) { error = "Respuesta de OpenSubtitles que no entiendo"; quedan++; }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        a.edit().putString("subs_estado", quedan > 0 ? "Faltan " + quedan + ". " + error : sin > 0 ? "Listo. " + sin + (sin == 1 ? " no está" : " no están") + " en OpenSubtitles" : "Listo, no falta ninguno").apply();
        return puestos > 0;
    }

    /** Lo que no has visto, con lo que tienes entre manos delante y cada serie en su orden. */
    static List<Ficha> pendientes(List<Ficha> todas) {
        final java.util.Map<String, Long> ultima = new java.util.HashMap<String, Long>();
        for (Ficha f : todas) { Long u = ultima.get(f.grupo()); if (u == null || f.ultima > u) ultima.put(f.grupo(), f.ultima); }
        List<Ficha> l = new ArrayList<Ficha>();
        for (Ficha f : todas) if (f.archivo >= 0 && !f.visto) l.add(f);
        Collections.sort(l, new Comparator<Ficha>() {
            @Override public int compare(Ficha a, Ficha b) {
                int c = Long.compare(ultima.get(b.grupo()), ultima.get(a.grupo()));
                if (c == 0) c = a.grupo().compareTo(b.grupo());
                return c != 0 ? c : a.temporada != b.temporada ? a.temporada - b.temporada : a.capitulo - b.capitulo;
            }
        });
        return l;
    }

    /** Primero el de tu archivo exacto; luego los de la misma versión y los más descargados. Los traducidos por una máquina, al final. */
    static JSONArray ordenar(JSONObject r, String ruta) throws JSONException {
        String mio = " " + Nombres.normal(ruta.substring(ruta.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "")) + " ";
        final List<Object[]> l = new ArrayList<Object[]>();
        JSONArray d = r.optJSONArray("data");
        for (int i = 0; d != null && i < d.length(); i++) {
            JSONObject a = d.getJSONObject(i).getJSONObject("attributes");
            JSONArray fs = a.optJSONArray("files");
            if (fs == null || fs.length() != 1) continue; // partidos en varios trozos: no sirven para un solo vídeo
            boolean exacto = a.optBoolean("moviehash_match"), auto = a.optBoolean("ai_translated") || a.optBoolean("machine_translated");
            String v = a.isNull("release") ? "" : a.optString("release");
            int comun = 0;
            for (String p : Nombres.normal(v).split(" ")) if (p.length() > 1 && mio.contains(" " + p + " ")) comun++;
            double puntos = (exacto ? 1e9 : 0) - (auto ? 1e8 : 0) + comun * 1e6 + Math.min(999999, a.optInt("download_count"));
            l.add(new Object[] { puntos, new JSONObject().put("id", fs.getJSONObject(0).getLong("file_id")).put("v", v).put("n", a.optInt("download_count")).put("exacto", exacto).put("auto", auto).put("sordos", a.optBoolean("hearing_impaired")) });
        }
        Collections.sort(l, new Comparator<Object[]>() { @Override public int compare(Object[] a, Object[] b) { return Double.compare((Double) b[0], (Double) a[0]); } });
        JSONArray s = new JSONArray();
        for (int i = 0; i < Math.min(12, l.size()); i++) s.put(l.get(i)[1]);
        return s;
    }

    static byte[] bajar(Context c, long id) throws IOException, JSONException {
        JSONObject r = new JSONObject(Red.pedir(API + "download", new JSONObject().put("file_id", id).put("sub_format", "srt").toString(), cabeceras(c, ajustes(c).getString("opensubtitles", ""), paso(c))));
        return Red.leer(r.getString("link"), null, "User-Agent", agente(c));
    }

    private static String agente(Context c) { try { return "Hop v" + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return "Hop v1"; } }
    private static String[] cabeceras(Context c, String clave, String paso) {
        return paso == null || paso.length() == 0 ? new String[] { "Api-Key", clave, "User-Agent", agente(c), "Accept", "application/json" } : new String[] { "Api-Key", clave, "User-Agent", agente(c), "Accept", "application/json", "Authorization", "Bearer " + paso };
    }

    static String error(IOException e) {
        String m = String.valueOf(e.getMessage());
        return m.equals("usuario") ? "Usuario o contraseña incorrectos" : m.equals("401") || m.equals("403") ? "OpenSubtitles no acepta la clave" : m.equals("406") ? "Has llegado al límite de descargas de hoy" : m.equals("429") ? "OpenSubtitles pide ir más despacio. Prueba en un rato" : m.matches("\\d{3}") ? "OpenSubtitles ha respondido con el error " + m : "No he podido conectar. Comprueba la wifi";
    }
}
