package es.ivan.hop;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;

/** Copia de la base de datos antes de cada actualización. Sin nada de Android, para probarla en el PC. */
final class Guarda {
    private Guarda() { }

    /** Copia el archivo y los que SQLite deja a su lado con cambios pendientes; luego borra las copias más viejas. */
    static void copiar(File db, File dir, String nombre, int cuantas) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no se puede crear " + dir);
        for (String s : new String[] { "-wal", "-journal", "" }) { // el principal, el último: si está, la copia está completa
            File de = new File(db.getPath() + s), a = new File(dir, nombre + s);
            if (!de.exists()) { a.delete(); continue; }
            File t = new File(a.getPath() + ".tmp");
            FileInputStream e = new FileInputStream(de);
            try {
                FileOutputStream o = new FileOutputStream(t);
                try { byte[] b = new byte[65536]; for (int n; (n = e.read(b)) > 0; ) o.write(b, 0, n); o.getFD().sync(); } finally { o.close(); }
            } finally { e.close(); }
            if (t.length() != de.length() || !t.renameTo(a)) throw new IOException("copia incompleta de " + de.getName());
        }
        File[] l = dir.listFiles();
        if (l == null) return;
        Arrays.sort(l, new Comparator<File>() { @Override public int compare(File x, File y) { return Integer.compare(numero(y), numero(x)); } });
        int van = 0, ultimo = -1;
        for (File f : l) { int n = numero(f); if (n != ultimo) { van++; ultimo = n; } if (van > cuantas) f.delete(); }
    }

    private static int numero(File f) { String s = f.getName().replaceAll("\\..*", "").replaceAll("\\D", ""); return s.length() == 0 ? 0 : Integer.parseInt(s); }
}
