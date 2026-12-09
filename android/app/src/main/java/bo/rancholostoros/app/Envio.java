package bo.rancholostoros.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Manda la ubicación al servidor (Apps Script). Se usa desde un hilo aparte, nunca desde la pantalla. */
final class Envio {
    private Envio() {}

    /** Devuelve el texto de la respuesta, o null si no hubo conexión. */
    static String post(String direccion, String cuerpo) {
        HttpURLConnection c = null;
        try {
            URL url = new URL(direccion);
            c = (HttpURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/plain;charset=utf-8");
            byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(b.length);
            OutputStream os = c.getOutputStream();
            os.write(b);
            os.close();
            int codigo = c.getResponseCode();
            int saltos = 0;
            // Apps Script contesta con una redirección: la respuesta se lee con GET en la otra dirección.
            while ((codigo == 301 || codigo == 302 || codigo == 303 || codigo == 307 || codigo == 308) && saltos < 4) {
                String destino = c.getHeaderField("Location");
                c.disconnect();
                if (destino == null) return null;
                url = new URL(url, destino);
                c = (HttpURLConnection) url.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000);
                c.setReadTimeout(25000);
                codigo = c.getResponseCode();
                saltos++;
            }
            InputStream is = codigo >= 400 ? c.getErrorStream() : c.getInputStream();
            if (is == null) return "";
            return leer(is);
        } catch (IOException e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String leer(InputStream is) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) o.write(buf, 0, n);
        is.close();
        return new String(o.toByteArray(), StandardCharsets.UTF_8);
    }
}
