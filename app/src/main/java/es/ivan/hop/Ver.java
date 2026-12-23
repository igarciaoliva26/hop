package es.ivan.hop;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Abre un vídeo en el reproductor, espera el resultado, lo apunta y ofrece el siguiente. */
public final class Ver extends Activity {
    static final String VLC = "org.videolan.vlc";

    private long archivo, inicio, desde;

    static Intent abrir(Context c, long archivo) {
        return new Intent(c, Ver.class).putExtra("archivo", archivo)
                .setData(Datos.uri(archivo)) // si ese vídeo ya está abierto, Android vuelve a él en vez de abrirlo otra vez
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) { // Android cerró la app mientras veías el vídeo: solo hay que esperar el resultado
            archivo = b.getLong("archivo");
            inicio = b.getLong("inicio");
            desde = b.getLong("desde");
        } else {
            Intent i = getIntent();
            if (i.hasExtra("leer")) { leer(); finish(); }
            else reproducir(i.getLongExtra("archivo", -1));
        }
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putLong("archivo", archivo);
        b.putLong("inicio", inicio);
        b.putLong("desde", desde);
    }

    /** Mihon se abre en su historial, desde donde se sigue con un toque. */
    private void leer() {
        for (String x : new String[] { "app.mihon", "app.mihon.foss" }) {
            Intent i = getPackageManager().getLaunchIntentForPackage(x);
            if (i == null) continue;
            i.setAction("eu.kanade.tachiyomi.SHOW_RECENTLY_READ");
            startActivity(i);
            return;
        }
        Toast.makeText(this, "Falta instalar Mihon", Toast.LENGTH_LONG).show();
    }

    private void reproducir(long id) {
        archivo = id;
        Ficha f = Datos.de(this).buscar(id);
        if (f == null) { fin("Ese vídeo ya no está en el móvil"); return; }
        desde = f.visto ? 0 : Math.max(0, f.posicion - 5000); // cinco segundos antes, para situarte
        Intent i = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(Datos.uri(id), "video/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra("title", f.titulo + (f.episodio() ? " " + f.etiqueta() : ""))
                .putExtra("position", (int) desde)
                .putExtra("from_start", desde == 0)
                .setPackage(VLC);
        String sub = new Fuentes(this).subtitulo(f.ruta);
        if (sub != null) i.putExtra("subtitles_location", sub);
        inicio = System.currentTimeMillis();
        try {
            startActivityForResult(i, 1);
        } catch (ActivityNotFoundException e) {
            fin("Falta instalar VLC. Está en F-Droid");
        } catch (SecurityException e) {
            fin("VLC no puede abrir este vídeo");
        }
    }

    @Override protected void onActivityResult(int que, int resultado, Intent d) {
        super.onActivityResult(que, resultado, d);
        final Datos datos = Datos.de(this);
        final Ficha f = datos.buscar(archivo);
        long duro = Math.max(0, System.currentTimeMillis() - inicio);
        if (f == null) { finish(); return; }

        long pos = numero(d, "extra_position", -1), dur = numero(d, "extra_duration", -1);
        int cierre = Motor.cierre(resultado == RESULT_OK, pos, dur, duro, desde, f.duracion);
        if (cierre == Motor.NADA) { // no se toca lo que hubiera apuntado
            fin(duro > 60000 ? "VLC no ha dicho por dónde ibas" : resultado > RESULT_FIRST_USER ? "VLC no ha podido abrirlo" : null);
            return;
        }
        boolean terminado = cierre != Motor.MINUTO;
        if (dur > 0) f.duracion = dur;
        f.posicion = terminado ? f.duracion : pos;
        duro = Motor.dedicado(duro, desde, f.posicion);
        f.acumulado += duro;
        f.ultima = System.currentTimeMillis();
        int juicio = Motor.juzgar(f.posicion, f.duracion, f.acumulado, terminado, getSharedPreferences("ajustes", MODE_PRIVATE).getInt("umbral", 88));
        if (cierre == Motor.FINAL_RARO) juicio = Motor.DUDA;
        if (juicio == Motor.VISTO) { f.visto = true; f.posicion = 0; f.acumulado = 0; }
        datos.guardar(f);
        if (duro >= 30000) datos.actividad(f.tipo, f.titulo, f.episodio() ? f.etiqueta() : "", inicio, duro, "video", String.valueOf(inicio));
        Widget.actualizar(this);

        if (juicio == Motor.VISTO) ofrecerSiguiente(f);
        else if (juicio == Motor.DUDA) {
            preguntar(f.titulo + " " + f.etiqueta(), "Has llegado al final muy rápido. ¿Lo doy por visto?", "Sí, visto", "No", new Runnable() {
                @Override public void run() {
                    datos.marcar(f, true);
                    Widget.actualizar(Ver.this);
                    ofrecerSiguiente(f);
                }
            });
        } else finish();
    }

    private void ofrecerSiguiente(Ficha f) {
        if (!f.episodio()) { finish(); return; }
        List<Ficha> g = new ArrayList<Ficha>();
        for (Ficha x : Datos.de(this).todo()) if (x.grupo().equals(f.grupo())) g.add(x);
        final Motor.Propuesta p = Motor.siguiente(g);
        if (p == null) { fin("Visto. No tienes más capítulos descargados de " + f.titulo); return; }
        preguntar(f.titulo, (p.falta ? "Ojo, falta algún capítulo en medio. " : "") + "¿Seguir con " + p.f.etiqueta() + "?", "Seguir", "Ahora no", new Runnable() {
            @Override public void run() { reproducir(p.f.archivo); }
        });
    }

    private void preguntar(String titulo, String texto, String si, String no, final Runnable hacer) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this).setTitle(titulo).setMessage(texto)
                .setPositiveButton(si, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int q) { hacer.run(); }
                })
                .setNegativeButton(no, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int q) { finish(); }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override public void onCancel(DialogInterface x) { finish(); }
                }).show();
    }

    private static long numero(Intent d, String clave, long si) {
        Object v = d == null || d.getExtras() == null ? null : d.getExtras().get(clave);
        return v instanceof Number && ((Number) v).longValue() >= 0 ? ((Number) v).longValue() : si;
    }

    private void fin(String aviso) {
        if (aviso != null) Toast.makeText(this, aviso, Toast.LENGTH_LONG).show();
        finish();
    }
}
