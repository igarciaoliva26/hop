package es.ivan.hop;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Busca en el wifi teles que acepten vídeo. Solo mientras tienes la lista abierta. Se usa desde el hilo principal. */
final class Teles {
    interface Avisa { void hay(); }

    final Map<String, Tele.Destino> hay = new LinkedHashMap<String, Tele.Destino>();
    private final NsdManager nsd;
    private final Avisa avisa;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ArrayDeque<NsdServiceInfo> cola = new ArrayDeque<NsdServiceInfo>();
    private boolean mirando;
    private NsdManager.DiscoveryListener oye;

    Teles(Context c, Avisa a) { nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE); avisa = a; }

    void buscar() {
        if (oye != null) return;
        oye = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int e) { h.post(new Runnable() { @Override public void run() { oye = null; } }); }
            @Override public void onStopDiscoveryFailed(String t, int e) { }
            @Override public void onDiscoveryStarted(String t) { }
            @Override public void onDiscoveryStopped(String t) { }
            @Override public void onServiceFound(final NsdServiceInfo s) { h.post(new Runnable() { @Override public void run() { cola.add(s); mirar(); } }); }
            @Override public void onServiceLost(NsdServiceInfo s) { }
        };
        try { nsd.discoverServices("_googlecast._tcp", NsdManager.PROTOCOL_DNS_SD, oye); } catch (RuntimeException e) { oye = null; }
    }

    void parar() { if (oye == null) return; try { nsd.stopServiceDiscovery(oye); } catch (RuntimeException e) { /* no había empezado */ } oye = null; cola.clear(); }

    /** De una en una: Android no deja preguntar por dos a la vez. */
    private void mirar() {
        if (mirando || cola.isEmpty()) return;
        mirando = true;
        try {
            nsd.resolveService(cola.poll(), new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo s, int e) { h.post(new Runnable() { @Override public void run() { mirando = false; mirar(); } }); }
                @Override public void onServiceResolved(final NsdServiceInfo s) { h.post(new Runnable() { @Override public void run() { mirando = false; apuntar(s); mirar(); } }); }
            });
        } catch (RuntimeException e) { mirando = false; }
    }

    private void apuntar(NsdServiceInfo s) {
        Map<String, byte[]> a = s.getAttributes();
        String id = dato(a, "id"), nombre = dato(a, "fn"), puede = dato(a, "ca");
        // El primer bit dice si tiene pantalla: así no salen los altavoces
        try { if (puede.length() > 0 && (Integer.parseInt(puede) & 1) == 0) return; } catch (NumberFormatException e) { /* no lo dice */ }
        InetAddress ip = s.getHost();
        try { // desde Android 14 da todas; la de siempre es la que mejor va
            for (Object x : (List<?>) NsdServiceInfo.class.getMethod("getHostAddresses").invoke(s)) if (x instanceof Inet4Address) ip = (InetAddress) x;
        } catch (ReflectiveOperationException e) { /* vale la primera */ }
        if (ip == null) return;
        if (id.length() == 0) id = s.getServiceName();
        if (nombre.length() == 0) nombre = s.getServiceName();
        hay.put(id, new Tele.Destino(id, nombre, ip, s.getPort()));
        avisa.hay();
    }

    private static String dato(Map<String, byte[]> a, String k) { byte[] b = a == null ? null : a.get(k); return b == null ? "" : new String(b, java.nio.charset.Charset.forName("UTF-8")); }
}
