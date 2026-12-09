package bo.rancholostoros.app;

import android.webkit.JavascriptInterface;

/** Lo que la app web puede pedirle al celular (window.RanchoNativo). */
public class Puente {
    private final MainActivity act;

    Puente(MainActivity a) { act = a; }

    @JavascriptInterface
    public String version() { return "1"; }

    /** Empieza a mandar la ubicación, también con la app en segundo plano. */
    @JavascriptInterface
    public void empezarRuta(final String api, final String token, final String proxima) {
        if (api == null || !api.startsWith("https://script.google.com/")) {
            Estado.error(act, "Falta la dirección del servidor. Cierra y abre la app.");
            return;
        }
        Estado.preparar(act, api, token, proxima);
        act.runOnUiThread(new Runnable() {
            @Override public void run() { act.arrancarRuta(); }
        });
    }

    @JavascriptInterface
    public void terminarRuta() {
        act.runOnUiThread(new Runnable() {
            @Override public void run() { RutaService.parar(act); }
        });
    }

    /** La próxima parada cambió: se manda enseguida. */
    @JavascriptInterface
    public void proxima(String json) {
        Estado.proxima(act, json);
        RutaService.cambioProxima();
    }

    @JavascriptInterface
    public String estado() { return Estado.json(act); }

    /** Compartir o guardar un archivo (comprobante, informe). */
    @JavascriptInterface
    public void compartir(final String nombre, final String mime, final String b64) {
        act.runOnUiThread(new Runnable() {
            @Override public void run() { act.compartir(nombre, mime, b64); }
        });
    }
}
