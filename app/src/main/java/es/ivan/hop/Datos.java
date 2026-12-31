package es.ivan.hop;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tu historial (SQLite, nunca sale del móvil) cruzado con los vídeos que hay ahora en el móvil. */
final class Datos extends SQLiteOpenHelper {
    private static Datos unico;
    private final Context ctx;

    static synchronized Datos de(Context c) {
        if (unico == null) {
            antesDeActualizar(c.getApplicationContext());
            unico = new Datos(c.getApplicationContext());
        }
        return unico;
    }

    /**
     * La primera vez que arranca una versión nueva, y antes de que toque nada, guarda la base de datos tal como estaba.
     * Se conservan las dos últimas. Si no se puede copiar no se sigue: mejor un aviso que perder el historial.
     */
    private static void antesDeActualizar(Context c) {
        android.content.SharedPreferences a = c.getSharedPreferences("version", Context.MODE_PRIVATE);
        int ahora, antes = a.getInt("codigo", 0);
        try { ahora = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; }
        catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
        if (antes == ahora) return;
        java.io.File db = c.getDatabasePath("historial.db"), dir = new java.io.File(c.getFilesDir(), "antes");
        if (db.exists()) {
            try { Guarda.copiar(db, dir, "historial-" + antes + ".db", 2); }
            catch (java.io.IOException e) { throw new IllegalStateException("No hay sitio para guardar tu historial antes de actualizar", e); }
        }
        a.edit().putInt("codigo", ahora).commit();
    }

    private Datos(Context c) { super(c, "historial.db", null, 3); ctx = c; }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE historia(clave TEXT PRIMARY KEY, tipo TEXT NOT NULL, titulo TEXT NOT NULL, temporada INTEGER, capitulo INTEGER, anio INTEGER,"
                + " duracion INTEGER, posicion INTEGER NOT NULL DEFAULT 0, acumulado INTEGER NOT NULL DEFAULT 0, visto INTEGER NOT NULL DEFAULT 0, ultima INTEGER NOT NULL)");
        // Cada rato que dedicas a algo, venga de donde venga. "ref" evita apuntar dos veces lo mismo si se guarda varias veces.
        db.execSQL("CREATE TABLE actividad(id INTEGER PRIMARY KEY, categoria TEXT NOT NULL, titulo TEXT NOT NULL, detalle TEXT NOT NULL, inicio INTEGER NOT NULL,"
                + " duro INTEGER NOT NULL, origen TEXT NOT NULL, ref TEXT NOT NULL, UNIQUE(origen, ref))");
        db.execSQL("CREATE INDEX actividad_inicio ON actividad(inicio)");
        // Por dónde vas en manga y libros
        db.execSQL("CREATE TABLE lectura(categoria TEXT NOT NULL, titulo TEXT NOT NULL, detalle TEXT NOT NULL, hecho INTEGER NOT NULL, total INTEGER NOT NULL,"
                + " ultima INTEGER NOT NULL, PRIMARY KEY(categoria, titulo))");
        db.execSQL("CREATE TABLE correccion(ruta TEXT PRIMARY KEY, nombre TEXT NOT NULL)");
        dos(db);
        tres(db);
    }

    /** Tablas de la 0.9: por dónde vas en cada tomo o libro, y cosas sueltas (sentido de lectura, velocidad, letra). */
    private static void tres(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE leido(grupo TEXT NOT NULL, parte TEXT NOT NULL, nombre TEXT NOT NULL, pos REAL NOT NULL, hecho INTEGER NOT NULL, paginas INTEGER NOT NULL, cuando INTEGER NOT NULL, PRIMARY KEY(grupo, parte))");
        db.execSQL("CREATE TABLE dato(clave TEXT PRIMARY KEY, valor TEXT NOT NULL)");
    }

    /** Tablas de la 0.4. */
    private static void dos(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE abandono(grupo TEXT PRIMARY KEY, cuando INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE deseo(titulo TEXT PRIMARY KEY, tipo TEXT NOT NULL, cuando INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE abierta(clave TEXT PRIMARY KEY)"); // cuadros del rewind que ya has descubierto
        // Se puede volver a descargar, por eso no entra en la copia
        db.execSQL("CREATE TABLE catalogo(grupo TEXT PRIMARY KEY, sinopsis TEXT NOT NULL DEFAULT '', generos TEXT NOT NULL DEFAULT '', anio INTEGER NOT NULL DEFAULT 0,"
                + " temporadas TEXT NOT NULL DEFAULT '', minutos INTEGER NOT NULL DEFAULT 0, recomienda TEXT NOT NULL DEFAULT '[]', mirado INTEGER NOT NULL)");
    }

    /**
     * Al cambiar las tablas: subir la versión del constructor y añadir aquí un "if (de < N)" con ALTER o CREATE.
     * Nunca borrar tablas: esto es lo que conserva el historial entre versiones de la app.
     */
    @Override public void onUpgrade(SQLiteDatabase db, int de, int a) { if (de < 2) dos(db); if (de < 3) tres(db); }

    static String permiso() { return "android.permission.READ_MEDIA_VIDEO"; }

    boolean puedeLeer() { return ctx.checkSelfPermission(permiso()) == PackageManager.PERMISSION_GRANTED; }

    static Uri uri(long archivo) { return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, archivo); }

    /** Vídeos presentes más el historial de los que ya has borrado (archivo = -1). */
    List<Ficha> todo() {
        Map<String, String> corregidos = new HashMap<String, String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT ruta, nombre FROM correccion", null);
        while (c.moveToNext()) corregidos.put(c.getString(0), c.getString(1));
        c.close();
        Map<String, String> series = datos(SERIE_YT);

        String[] carpetas = new String[3];
        for (int i = 0; i < 3; i++) carpetas[i] = Fuentes.ruta(ctx, Fuentes.VIDEO[i]);
        String hop = Fuentes.ruta(ctx, Fuentes.ENTRADA);
        List<Ficha> r = new ArrayList<Ficha>();
        Map<String, List<Ficha>> porClave = new HashMap<String, List<Ficha>>();
        if (puedeLeer()) {
            String[] cols = { MediaStore.Video.Media._ID, MediaStore.Video.Media.DATA, MediaStore.Video.Media.DURATION, MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.SIZE, MediaStore.Video.Media.WIDTH, MediaStore.Video.Media.HEIGHT };
            c = ctx.getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cols, null, null, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String ruta = c.getString(1);
                    if (ruta == null || ruta.contains("/DCIM/") && !Nombres.deYoutube(ruta) || ruta.contains("/WhatsApp") || ruta.contains("/Screen")) continue; // vídeos de la cámara y similares
                    Ficha f = leer(ruta, corregidos.get(ruta), carpetas, hop, series, c.getLong(2));
                    f.archivo = c.getLong(0);
                    f.duracion = c.getLong(2);
                    f.anadido = c.getLong(3) * 1000;
                    f.bytes = c.getLong(4);
                    f.alto = Calculo.calidad(c.getInt(5), c.getInt(6));
                    r.add(f);
                    List<Ficha> l = porClave.get(f.clave());
                    if (l == null) porClave.put(f.clave(), l = new ArrayList<Ficha>());
                    l.add(f);
                }
                c.close();
            }
        }
        c = getReadableDatabase().rawQuery("SELECT clave, tipo, titulo, temporada, capitulo, anio, duracion, posicion, acumulado, visto, ultima FROM historia ORDER BY ultima", null);
        while (c.moveToNext()) {
            List<Ficha> l = porClave.get(c.getString(0));
            String[] dos = l == null && c.getInt(3) == 1 && c.getInt(4) >= 0 ? Nombres.conTemporada(c.getString(2)) : null;
            if (dos != null) l = porClave.get("s|" + Nombres.normal(dos[0]) + "|" + dos[1] + "|" + c.getInt(4)); // guardado cuando la temporada aún se leía como parte del título
            if (l == null) {
                Ficha f = new Ficha();
                f.tipo = c.getString(1); f.titulo = c.getString(2); f.temporada = c.getInt(3); f.capitulo = c.getInt(4); f.anio = c.getInt(5); f.duracion = c.getLong(6);
                r.add(f);
                l = new ArrayList<Ficha>();
                l.add(f);
            }
            for (Ficha f : l) {
                f.posicion = c.getLong(7); f.acumulado = c.getLong(8); f.visto = c.getInt(9) == 1; f.ultima = c.getLong(10);
                if (f.duracion <= 0) f.duracion = c.getLong(6);
            }
        }
        c.close();
        return r;
    }

    /** La carpeta de cada categoría manda sobre lo que parezca el nombre. */
    private static Ficha leer(String ruta, String corregido, String[] carpetas, String hop, Map<String, String> series, long duracion) {
        boolean yt = Nombres.deYoutube(ruta);
        if (yt && (corregido == null || corregido.matches(".* S\\d{2,}E\\d{2,}"))) {
            Ficha f = corregido == null ? Nombres.capituloYoutube(ruta) : Nombres.capituloEscrito(corregido);
            String s = f == null ? null : series.get(SERIE_YT + Nombres.normal(f.titulo));
            String[] p = s == null || s.length() == 0 ? null : s.split("\\|", 3);
            if (corregido == null && (p == null || !Nombres.seguroDe(f, p[2], duracion, Long.parseLong(p[1])))) return Nombres.youtube(ruta);
            if (p != null) { f.tipo = p[0]; f.titulo = p[2]; }
            f.ruta = ruta;
            return f;
        }
        int cual = yt ? 2 : -1; // si le has puesto nombre es que es una peli
        if (!yt) for (int i = 0; i < 3; i++) if (carpetas[i] != null && ruta.startsWith(carpetas[i])) cual = i;
        if (!yt && hop != null && ruta.startsWith(hop)) { String k = Nombres.dentro(ruta.substring(hop.length())); for (int i = 0; i < 3; i++) if (Fuentes.VIDEO[i].equals(k)) cual = i; }
        Ficha f = Nombres.leer(corregido == null ? ruta : ruta.substring(0, ruta.lastIndexOf('/') + 1) + corregido + ".mkv", cual == 2);
        if (cual >= 0 && f.episodio()) f.tipo = cual == 0 ? Ficha.SERIE : Ficha.ANIME;
        f.ruta = ruta;
        return f;
    }

    /** Series de las que tienes capítulos descargados de YouTube: "ytserie|nombre" = "anime|lo que dura uno|Nombre". Con que esté aquí, los demás entran solos. */
    static final String SERIE_YT = "ytserie|";

    void serieYoutube(String titulo, String tipo, long dura) { guardarDato(SERIE_YT + Nombres.normal(titulo), tipo + "|" + dura + "|" + titulo); }

    /** Los ratos que se apuntaron con la otra categoría. */
    void otraCategoria(String titulo, String de, String a) {
        ContentValues v = new ContentValues();
        v.put("categoria", a);
        getWritableDatabase().update("actividad", v, "categoria = ? AND titulo = ?", new String[] { de, titulo });
    }

    /** Pasa lo que llevas visto de un nombre a otro, con sus ratos. */
    void pasarHistoria(Ficha a, Ficha b) {
        if (a.clave().equals(b.clave())) return;
        if (a.ultima > 0 && b.ultima == 0) { b.posicion = a.posicion; b.acumulado = a.acumulado; b.visto = a.visto; b.ultima = a.ultima; guardar(b); }
        for (Ficha f : todo()) if (f.archivo >= 0 && f.clave().equals(a.clave())) return; // hay otro archivo de lo mismo
        getWritableDatabase().delete("historia", "clave = ?", new String[] { a.clave() });
        ContentValues v = new ContentValues();
        v.put("categoria", b.tipo); v.put("titulo", b.titulo); v.put("detalle", b.episodio() ? b.etiqueta() : "");
        if (a.episodio()) getWritableDatabase().update("actividad", v, "categoria = ? AND titulo = ? AND detalle = ?", new String[] { a.tipo, a.titulo, a.etiqueta() });
        else getWritableDatabase().update("actividad", v, "categoria = ? AND titulo = ?", new String[] { a.tipo, a.titulo });
    }

    /** El vídeo vuelve a llamarse como su archivo. */
    void sinCorregir(Ficha f) { getWritableDatabase().delete("correccion", "ruta = ?", new String[] { f.ruta }); }

    void corregir(Ficha f, String nombre) {
        ContentValues v = new ContentValues();
        v.put("ruta", f.ruta);
        v.put("nombre", nombre.replace('/', '-'));
        getWritableDatabase().insertWithOnConflict("correccion", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    Ficha buscar(long archivo) {
        for (Ficha f : todo()) if (f.archivo == archivo) return f;
        return null;
    }

    void guardar(Ficha f) {
        ContentValues v = new ContentValues();
        v.put("clave", f.clave());
        v.put("tipo", f.tipo); v.put("titulo", f.titulo); v.put("temporada", f.temporada); v.put("capitulo", f.capitulo); v.put("anio", f.anio);
        v.put("duracion", f.duracion); v.put("posicion", f.posicion); v.put("acumulado", f.acumulado); v.put("visto", f.visto ? 1 : 0); v.put("ultima", f.ultima);
        getWritableDatabase().insertWithOnConflict("historia", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void actividad(String categoria, String titulo, String detalle, long inicio, long duro, String origen, String ref) {
        ContentValues v = new ContentValues();
        v.put("categoria", categoria); v.put("titulo", titulo); v.put("detalle", detalle);
        v.put("inicio", inicio); v.put("duro", duro); v.put("origen", origen); v.put("ref", ref);
        getWritableDatabase().insertWithOnConflict("actividad", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    // ---- Manga y libros

    static final class Leido { String parte, nombre; double pos; boolean hecho; int paginas; long cuando; }

    Map<String, List<Leido>> leidos() {
        Map<String, List<Leido>> r = new HashMap<String, List<Leido>>();
        Cursor c = getReadableDatabase().rawQuery("SELECT grupo, parte, nombre, pos, hecho, paginas, cuando FROM leido", null);
        while (c.moveToNext()) {
            Leido l = new Leido();
            l.parte = c.getString(1); l.nombre = c.getString(2); l.pos = c.getDouble(3); l.hecho = c.getInt(4) == 1; l.paginas = c.getInt(5); l.cuando = c.getLong(6);
            List<Leido> g = r.get(c.getString(0));
            if (g == null) r.put(c.getString(0), g = new ArrayList<Leido>());
            g.add(l);
        }
        c.close();
        return r;
    }

    void leido(String grupo, String parte, String nombre, double pos, boolean hecho, int paginas) {
        ContentValues v = new ContentValues();
        v.put("grupo", grupo); v.put("parte", parte); v.put("nombre", nombre); v.put("pos", pos); v.put("hecho", hecho ? 1 : 0); v.put("paginas", paginas); v.put("cuando", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("leido", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    String dato(String clave, String si) {
        Cursor c = getReadableDatabase().rawQuery("SELECT valor FROM dato WHERE clave=?", new String[] { clave });
        try { return c.moveToNext() ? c.getString(0) : si; } finally { c.close(); }
    }

    Map<String, String> datos(String empieza) {
        Map<String, String> r = new HashMap<String, String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT clave, valor FROM dato WHERE substr(clave, 1, " + empieza.length() + ")=?", new String[] { empieza });
        while (c.moveToNext()) r.put(c.getString(0), c.getString(1));
        c.close();
        return r;
    }

    void guardarDato(String clave, String valor) {
        ContentValues v = new ContentValues();
        v.put("clave", clave); v.put("valor", valor);
        getWritableDatabase().insertWithOnConflict("dato", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Lo que enseña el widget: solo lo que está ahora en el móvil. */
    void sincronizar(List<Lecturas.Lec> l) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("lectura", null, null);
            for (Lecturas.Lec x : l) lectura(x.k, x.titulo, x.detalle, x.hecho, x.total, x.ultima);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private void lectura(String categoria, String titulo, String detalle, int hecho, int total, long ultima) {
        ContentValues v = new ContentValues();
        v.put("categoria", categoria); v.put("titulo", titulo); v.put("detalle", detalle);
        v.put("hecho", hecho); v.put("total", total); v.put("ultima", ultima);
        getWritableDatabase().insertWithOnConflict("lectura", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    // ---- Abandonos, deseos, rewind y catálogo

    /** Quita de Hop un título: lo que llevabas visto y su aviso de abandonado. Los ratos no, que son tiempo que pasó de verdad. */
    void olvidar(String grupo) {
        for (Ficha f : todo()) if (f.grupo().equals(grupo)) {
            getWritableDatabase().delete("historia", "clave = ?", new String[] { f.clave() });
            guardarDato("sub|" + f.clave(), "");
        }
        abandonar(grupo, false);
    }

    void abandonar(String grupo, boolean si) {
        if (!si) { getWritableDatabase().delete("abandono", "grupo=?", new String[] { grupo }); return; }
        ContentValues v = new ContentValues();
        v.put("grupo", grupo); v.put("cuando", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("abandono", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    void desear(String titulo, String tipo, boolean si) {
        if (!si) { getWritableDatabase().delete("deseo", "titulo=?", new String[] { titulo }); return; }
        ContentValues v = new ContentValues();
        v.put("titulo", titulo); v.put("tipo", tipo); v.put("cuando", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("deseo", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    List<String[]> deseos() {
        List<String[]> r = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().rawQuery("SELECT titulo, tipo FROM deseo ORDER BY cuando DESC", null);
        while (c.moveToNext()) r.add(new String[] { c.getString(0), c.getString(1) });
        c.close();
        return r;
    }

    void abrir(String clave) {
        ContentValues v = new ContentValues();
        v.put("clave", clave);
        getWritableDatabase().insertWithOnConflict("abierta", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    JSONArray abiertas() {
        JSONArray r = new JSONArray();
        Cursor c = getReadableDatabase().rawQuery("SELECT clave FROM abierta", null);
        while (c.moveToNext()) r.put(c.getString(0));
        c.close();
        return r;
    }

    static final class Entrada { String sinopsis, generos, recomienda; int anio; long mirado; Obra.Info info = new Obra.Info(); }

    Map<String, Entrada> catalogo() {
        Map<String, Entrada> r = new HashMap<String, Entrada>();
        Cursor c = getReadableDatabase().rawQuery("SELECT grupo, sinopsis, generos, anio, temporadas, minutos, recomienda, mirado FROM catalogo", null);
        while (c.moveToNext()) {
            Entrada e = new Entrada();
            e.sinopsis = c.getString(1); e.generos = c.getString(2); e.anio = c.getInt(3); e.recomienda = c.getString(6); e.mirado = c.getLong(7);
            String[] t = c.getString(4).length() == 0 ? new String[0] : c.getString(4).split(",");
            e.info.temporadas = new int[t.length];
            for (int i = 0; i < t.length; i++) e.info.temporadas[i] = Integer.parseInt(t[i]);
            e.info.minutos = c.getInt(5);
            r.put(c.getString(0), e);
        }
        c.close();
        return r;
    }

    /** Cambia solo las temporadas de un título, si las nuevas separan mejor. */
    void temporadas(String grupo, String nuevas) {
        Cursor c = getReadableDatabase().rawQuery("SELECT temporadas FROM catalogo WHERE grupo=?", new String[] { grupo });
        String t = c.moveToFirst() ? c.getString(0) : null;
        c.close();
        if (t == null) return;
        ContentValues v = new ContentValues();
        String m = Catalogo.mejores(t, nuevas);
        if (!m.equals(t)) guardarDato("sigue|" + grupo, "1"); // TMDB los numera seguidos
        v.put("temporadas", m);
        getWritableDatabase().update("catalogo", v, "grupo=?", new String[] { grupo });
    }

    void catalogo(String grupo, ContentValues v) {
        v.put("grupo", grupo);
        v.put("mirado", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("catalogo", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Todo calculado: lo usan la app, el widget y la lista para el PC. */
    static final class Foto {
        List<Ficha> todas;
        List<Motor.Propuesta> propuestas;
        List<Obra> obras;
        List<Rato> ratos;
        List<Leyendo> leyendo;
        Map<String, Entrada> catalogo;
        Ritmo ritmo;
    }

    Foto foto() {
        Foto x = new Foto();
        long ahora = System.currentTimeMillis();
        x.todas = todo();
        x.propuestas = propuestas(x.todas);
        x.ratos = ratos(0, 100000);
        x.leyendo = leyendo();
        x.catalogo = catalogo();
        Map<String, Obra.Info> infos = new HashMap<String, Obra.Info>();
        Map<String, String> sigue = datos("sigue|");
        for (Map.Entry<String, Entrada> e : x.catalogo.entrySet()) e.getValue().info.sigue = "1".equals(sigue.get("sigue|" + e.getKey()));
        for (Map.Entry<String, Entrada> e : x.catalogo.entrySet()) if (e.getValue().info.temporadas.length > 0) infos.put(e.getKey(), e.getValue().info);
        Map<String, Long> ab = new HashMap<String, Long>();
        Cursor c = getReadableDatabase().rawQuery("SELECT grupo, cuando FROM abandono", null);
        while (c.moveToNext()) ab.put(c.getString(0), c.getLong(1));
        c.close();
        x.obras = Calculo.obras(x.todas, infos, ab, x.propuestas);
        x.ritmo = new Ritmo(x.ratos, ahora, java.util.TimeZone.getDefault());
        for (Obra o : x.obras) x.ritmo.aplicar(o);
        return x;
    }

    static final class Rato { long id, inicio, duro; String categoria, titulo, detalle, origen; }
    static final class Leyendo { String categoria, titulo, detalle; int hecho, total; long ultima; }

    List<Rato> ratos(long desde, int maximo) {
        List<Rato> r = new ArrayList<Rato>();
        Cursor c = getReadableDatabase().rawQuery("SELECT id, categoria, titulo, detalle, inicio, duro, origen FROM actividad WHERE inicio >= " + desde
                + " ORDER BY inicio DESC LIMIT " + maximo, null);
        while (c.moveToNext()) {
            Rato x = new Rato();
            x.id = c.getLong(0); x.categoria = c.getString(1); x.titulo = c.getString(2); x.detalle = c.getString(3);
            x.inicio = c.getLong(4); x.duro = c.getLong(5); x.origen = c.getString(6);
            r.add(x);
        }
        c.close();
        return r;
    }

    void borrarRato(long id) { getWritableDatabase().delete("actividad", "id=" + id, null); }

    /** Milisegundos por categoría desde una fecha. */
    Map<String, Long> horas(long desde) {
        Map<String, Long> r = new HashMap<String, Long>();
        Cursor c = getReadableDatabase().rawQuery("SELECT categoria, SUM(duro) FROM actividad WHERE inicio >= " + desde + " GROUP BY categoria", null);
        while (c.moveToNext()) r.put(c.getString(0), c.getLong(1));
        c.close();
        return r;
    }

    /** Tiempo total dedicado a cada título: "categoria|titulo" a milisegundos. */
    Map<String, Long> porTitulo() {
        Map<String, Long> r = new HashMap<String, Long>();
        Cursor c = getReadableDatabase().rawQuery("SELECT categoria, titulo, SUM(duro) FROM actividad GROUP BY categoria, titulo", null);
        while (c.moveToNext()) r.put(c.getString(0) + "|" + c.getString(1), c.getLong(2));
        c.close();
        return r;
    }

    List<Leyendo> leyendo() {
        List<Leyendo> r = new ArrayList<Leyendo>();
        Cursor c = getReadableDatabase().rawQuery("SELECT categoria, titulo, detalle, hecho, total, ultima FROM lectura ORDER BY ultima DESC", null);
        while (c.moveToNext()) {
            Leyendo l = new Leyendo();
            l.categoria = c.getString(0); l.titulo = c.getString(1); l.detalle = c.getString(2);
            l.hecho = c.getInt(3); l.total = c.getInt(4); l.ultima = c.getLong(5);
            r.add(l);
        }
        c.close();
        return r;
    }

    void marcar(Ficha f, boolean visto) {
        f.visto = visto;
        f.posicion = 0;
        f.acumulado = 0;
        f.ultima = System.currentTimeMillis();
        guardar(f);
    }

    /** Marca como vistos todos los capítulos de la serie anteriores a este. */
    void marcarAnteriores(Ficha hasta) {
        for (Ficha f : todo()) {
            if (!f.visto && f.grupo().equals(hasta.grupo())
                    && (f.temporada < hasta.temporada || f.temporada == hasta.temporada && f.capitulo < hasta.capitulo)) marcar(f, true);
        }
    }

    List<Motor.Propuesta> propuestas(List<Ficha> todas) {
        List<int[]> s = new ArrayList<int[]>();
        long desde = System.currentTimeMillis() - 60L * 86400000;
        Cursor c = getReadableDatabase().rawQuery("SELECT inicio, categoria FROM actividad WHERE origen='video' AND duro > 300000 AND inicio > " + desde, null);
        Calendar k = Calendar.getInstance();
        while (c.moveToNext()) {
            k.setTimeInMillis(c.getLong(0));
            s.add(new int[] { k.get(Calendar.HOUR_OF_DAY), finde(k) ? 1 : 0, Motor.indice(c.getString(1)) });
        }
        c.close();
        k.setTimeInMillis(System.currentTimeMillis());
        return Motor.proponer(todas, System.currentTimeMillis(), Motor.rutina(s, k.get(Calendar.HOUR_OF_DAY), finde(k)));
    }

    private static boolean finde(Calendar k) {
        int d = k.get(Calendar.DAY_OF_WEEK);
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY;
    }

    private static final String[] TABLAS = { "historia", "correccion", "actividad", "lectura", "abandono", "deseo", "abierta", "leido", "dato" };

    String exportar() throws JSONException {
        JSONObject j = new JSONObject();
        j.put("app", "hop");
        j.put("formato", 1);
        for (String t : TABLAS) {
            JSONArray filas = new JSONArray();
            Cursor c = getReadableDatabase().rawQuery("SELECT * FROM " + t, null);
            while (c.moveToNext()) {
                JSONObject f = new JSONObject();
                for (int i = 0; i < c.getColumnCount(); i++) {
                    if (c.isNull(i)) continue;
                    if (c.getType(i) == Cursor.FIELD_TYPE_INTEGER) f.put(c.getColumnName(i), c.getLong(i));
                    else f.put(c.getColumnName(i), c.getString(i));
                }
                filas.put(f);
            }
            c.close();
            j.put(t, filas);
        }
        return j.toString(1);
    }

    /** Sustituye todo por la copia. Si el archivo está mal, no toca nada. */
    void importar(String texto) throws JSONException {
        JSONObject j = new JSONObject(texto);
        if (!"hop".equals(j.optString("app")) || j.optInt("formato") != 1) throw new JSONException("no es una copia de esta app");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (String t : TABLAS) {
                db.delete(t, null, null);
                Cursor c = db.rawQuery("SELECT * FROM " + t + " LIMIT 0", null);
                String[] cols = c.getColumnNames();
                c.close();
                JSONArray filas = j.optJSONArray(t); // las copias de versiones anteriores no traen todas
                if (filas == null) continue;
                for (int i = 0; i < filas.length(); i++) {
                    JSONObject f = filas.getJSONObject(i);
                    ContentValues v = new ContentValues();
                    for (String col : cols) if (f.has(col)) v.put(col, f.getString(col));
                    db.insertOrThrow(t, null, v);
                }
            }
            db.setTransactionSuccessful();
        } catch (android.database.SQLException e) {
            throw new JSONException("copia dañada: " + e.getMessage());
        } finally {
            db.endTransaction();
        }
    }
}
