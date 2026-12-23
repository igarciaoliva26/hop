package es.ivan.hop;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Peticiones a internet. El mensaje del error es el código de respuesta cuando lo hay. */
final class Red {
    private Red() { }

    static String pedir(String url, String cuerpo, String... cabeceras) throws IOException { return new String(leer(url, cuerpo, cabeceras), "UTF-8"); }

    static byte[] leer(String url, String cuerpo, String... cabeceras) throws IOException {
        HttpURLConnection h = abrir(url, cuerpo, cabeceras);
        try {
            InputStream i = h.getInputStream();
            try { return Zip.todo(i); } finally { i.close(); }
        } finally { h.disconnect(); }
    }

    static HttpURLConnection abrir(String url, String cuerpo, String... cabeceras) throws IOException {
        if (!url.startsWith("https://")) throw new IOException("dirección no segura");
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(15000);
        h.setRequestProperty("Accept", cuerpo == null ? "*/*" : "application/json");
        for (int i = 0; i + 1 < cabeceras.length; i += 2) h.setRequestProperty(cabeceras[i], cabeceras[i + 1]);
        if (cuerpo != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            h.getOutputStream().write(cuerpo.getBytes("UTF-8"));
        }
        int c = h.getResponseCode();
        if (c != 200) { h.disconnect(); throw new IOException(String.valueOf(c)); }
        return h;
    }
}
