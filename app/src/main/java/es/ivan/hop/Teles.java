package es.ivan.hop;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Busca en el wifi teles que acepten vídeo, de dos maneras a la vez: con el buscador de Android y llamando a cada dirección. Solo mientras tienes la lista abierta. Se usa desde el hilo principal. */
final class Teles {
    interface Avisa { void hay(); }

    /** Por dirección, que es lo que tienen en común las dos maneras. */
    final Map<String, Tele.Destino> hay = new LinkedHashMap<String, Tele.Destino>();
    boolean buscando;
    /** Qué se ha encontrado, para cuando no sale ninguna. */
    String cuenta = "";
    private final NsdManager nsd;
    private final ConnectivityManager redes;
    private final Avisa avisa;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ArrayDeque<NsdServiceInfo> cola = new ArrayDeque<NsdServiceInfo>();
    private int turno;
    private boolean mirando;
    private NsdManager.DiscoveryListener oye;
    private Buscador buscador;

    Teles(Context c, Avisa a) { nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE); redes = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE); avisa = a; }

    void buscar() {
        parar();
        hay.clear(); cuenta = ""; mirando = false;
        final int t = ++turno;
        oye = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String x, int e) { }
            @Override public void onStopDiscoveryFailed(String x, int e) { }
            @Override public void onDiscoveryStarted(String x) { }
            @Override public void onDiscoveryStopped(String x) { }
            @Override public void onServiceFound(final NsdServiceInfo s) { h.post(new Runnable() { @Override public void run() { if (t != turno) return; cola.add(s); mirar(); } }); }
            @Override public void onServiceLost(NsdServiceInfo s) { }
        };
        try { nsd.discoverServices("_googlecast._tcp", NsdManager.PROTOCOL_DNS_SD, oye); } catch (RuntimeException e) { oye = null; }
        llamar(t);
    }

    void parar() {
        turno++; buscando = false; cola.clear();
        if (buscador != null) { buscador.parado = true; buscador = null; }
        if (oye != null) try { nsd.stopServiceDiscovery(oye); } catch (RuntimeException e) { /* no había empezado */ }
        oye = null;
    }

    private void llamar(final int t) {
        Network red = null; InetAddress yo = null; int prefijo = 24;
        for (Network n : redes.getAllNetworks()) {
            NetworkCapabilities c = redes.getNetworkCapabilities(n);
            LinkProperties p = redes.getLinkProperties(n);
            if (c == null || p == null || c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) || !c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue;
            for (LinkAddress a : p.getLinkAddresses()) if (a.getAddress() instanceof Inet4Address) { red = n; yo = a.getAddress(); prefijo = a.getPrefixLength(); }
        }
        if (yo == null) { cuenta = "El móvil no está conectado a ningún wifi."; avisa.hay(); return; }
        final Network r = red;
        final List<String> l = Buscador.vecinas(yo.getAddress(), prefijo);
        final Buscador b = buscador = new Buscador(new Buscador.Ata() {
            @Override public void ata(Socket s) throws IOException { r.bindSocket(s); }
            @Override public void ata(DatagramSocket s) throws IOException { r.bindSocket(s); }
        }, new Buscador.Halla() { @Override public void tele(final InetAddress ip, final String nombre) { h.post(new Runnable() { @Override public void run() { if (t == turno) poner(ip, nombre, Buscador.PUERTO, r); } }); } });
        buscando = true;
        new Thread("teles") { @Override public void run() {
            b.mirar(l);
            h.post(new Runnable() { @Override public void run() { if (t != turno) return; buscando = false; cuenta = b.cuenta(); avisa.hay(); } });
        } }.start();
    }

    /** De una en una: Android no deja preguntar por dos a la vez. Si una no contesta, se pasa a la siguiente. */
    private void mirar() {
        if (mirando || cola.isEmpty()) return;
        mirando = true;
        final int t = turno;
        final boolean[] ya = { false };
        final Runnable sigue = new Runnable() { @Override public void run() { if (ya[0] || t != turno) return; ya[0] = true; mirando = false; mirar(); } };
        h.postDelayed(sigue, 4000);
        try {
            nsd.resolveService(cola.poll(), new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo s, int e) { h.post(sigue); }
                @Override public void onServiceResolved(final NsdServiceInfo s) { h.post(new Runnable() { @Override public void run() { if (t == turno) apuntar(s); sigue.run(); } }); }
            });
        } catch (RuntimeException e) { h.post(sigue); }
    }

    private void apuntar(NsdServiceInfo s) {
        Map<String, byte[]> a = s.getAttributes();
        String nombre = dato(a, "fn"), puede = dato(a, "ca");
        // El primer bit dice si tiene pantalla: así no salen los altavoces
        try { if (puede.length() > 0 && (Long.parseLong(puede) & 1) == 0) return; } catch (NumberFormatException e) { /* no lo dice */ }
        InetAddress ip = s.getHost();
        try { // desde Android 14 da todas; la de siempre es la que mejor va
            for (Object x : (List<?>) NsdServiceInfo.class.getMethod("getHostAddresses").invoke(s)) if (x instanceof Inet4Address) ip = (InetAddress) x;
        } catch (ReflectiveOperationException e) { /* vale la primera */ }
        if (ip != null) poner(ip, nombre.length() > 0 ? nombre : s.getServiceName(), s.getPort(), null);
    }

    private void poner(InetAddress ip, String nombre, int puerto, Network red) {
        String id = ip.getHostAddress();
        Tele.Destino d = hay.get(id);
        if (d != null && (nombre.startsWith("Tele ") || d.red != null)) return;
        hay.put(id, new Tele.Destino(id, nombre, ip, puerto, red != null ? red : d == null ? null : d.red));
        avisa.hay();
    }

    private static String dato(Map<String, byte[]> a, String k) { byte[] b = a == null ? null : a.get(k); return b == null ? "" : new String(b, java.nio.charset.Charset.forName("UTF-8")); }
}
