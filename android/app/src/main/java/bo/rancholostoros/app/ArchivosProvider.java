package bo.rancholostoros.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.net.URLConnection;

/** Entrega a WhatsApp, Drive, etc. los archivos que la app quiere compartir (solo lectura). */
public class ArchivosProvider extends ContentProvider {
    static final String AUTORIDAD = "bo.rancholostoros.app.archivos";

    @Override
    public boolean onCreate() { return true; }

    static File carpeta(Context c) { return new File(c.getCacheDir(), "compartir"); }

    private File archivo(Uri u) throws FileNotFoundException {
        String n = u.getLastPathSegment();
        Context c = getContext();
        if (c == null || n == null || n.contains("/") || n.contains("..")) throw new FileNotFoundException("no");
        File f = new File(carpeta(c), n);
        if (!f.exists()) throw new FileNotFoundException(n);
        return f;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri u, String modo) throws FileNotFoundException {
        return ParcelFileDescriptor.open(archivo(u), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri u) {
        String n = u.getLastPathSegment();
        String t = n == null ? null : URLConnection.guessContentTypeFromName(n);
        if (t == null && n != null && n.toLowerCase().endsWith(".xlsx")) t = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (t == null && n != null && n.toLowerCase().endsWith(".pdf")) t = "application/pdf";
        return t == null ? "application/octet-stream" : t;
    }

    @Override
    public Cursor query(Uri u, String[] proyeccion, String sel, String[] args, String orden) {
        File f;
        try { f = archivo(u); } catch (FileNotFoundException e) { return null; }
        String[] cols = proyeccion != null ? proyeccion : new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
        MatrixCursor c = new MatrixCursor(cols);
        Object[] fila = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) fila[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) fila[i] = f.length();
        }
        c.addRow(fila);
        return c;
    }

    @Override
    public Uri insert(Uri u, ContentValues v) { return null; }

    @Override
    public int delete(Uri u, String s, String[] a) { return 0; }

    @Override
    public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
