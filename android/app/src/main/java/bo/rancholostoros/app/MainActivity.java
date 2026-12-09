package bo.rancholostoros.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.GeolocationPermissions;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

/** Abre la app de Rancho Los Toros (la misma de siempre) y le da acceso al GPS en segundo plano. */
public class MainActivity extends Activity {
    static final String DIRECCION = "https://jhona79961080-maker.github.io/Rancho./";
    static final String HOST = "jhona79961080-maker.github.io";
    private static final int PEDIR_GEO = 11;
    private static final int PEDIR_RUTA = 12;

    private WebView web;
    private GeolocationPermissions.Callback geoCb;
    private String geoOrigen;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(0xF4, 0xF5, 0xF3));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " RanchoApp/" + version());

        web.addJavascriptInterface(new Puente(this), "RanchoNativo");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return afuera(r.getUrl());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origen, GeolocationPermissions.Callback cb) {
                if (tieneUbicacion()) { cb.invoke(origen, true, false); return; }
                geoCb = cb;
                geoOrigen = origen;
                requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, PEDIR_GEO);
            }
        });

        if (guardado != null) web.restoreState(guardado);
        if (web.getUrl() == null) web.loadUrl(DIRECCION);
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (web != null) web.saveState(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("RanchoNativo");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** Atrás: cierra la ventanita abierta o vuelve al inicio de la app; si no, deja la app en segundo plano. */
    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("(function(){try{return window.rltAtras?!!window.rltAtras():false}catch(e){return false}})()",
                new ValueCallback<String>() {
                    @Override public void onReceiveValue(String v) {
                        if (!"true".equals(v)) moveTaskToBack(true);
                    }
                });
    }

    /** Lo que no es de la app (Google Maps, WhatsApp, llamadas, descargas) se abre en su propia app. */
    private boolean afuera(Uri u) {
        String esq = u.getScheme() == null ? "" : u.getScheme();
        if ("https".equals(esq) && HOST.equalsIgnoreCase(u.getHost())) return false;
        try {
            if ("intent".equals(esq)) {
                Intent i = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME);
                i.addCategory(Intent.CATEGORY_BROWSABLE);
                i.setComponent(null);
                i.setSelector(null);
                try {
                    startActivity(i);
                } catch (ActivityNotFoundException e) {
                    String f = i.getStringExtra("browser_fallback_url");
                    if (f != null) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(f)));
                }
            } else {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            }
        } catch (Exception e) {
            Toast.makeText(this, "No hay una app para abrir esto", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    // ---------- Permisos y ruta ----------

    boolean tieneUbicacion() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Llamado desde la app web al tocar «Empezar ruta». */
    void arrancarRuta() {
        ArrayList<String> faltan = new ArrayList<>();
        if (!tieneUbicacion()) {
            faltan.add(Manifest.permission.ACCESS_FINE_LOCATION);
            faltan.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            faltan.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!faltan.isEmpty()) {
            requestPermissions(faltan.toArray(new String[0]), PEDIR_RUTA);
            return;
        }
        RutaService.iniciar(this);
        sinAhorroDeBateria();
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permisos, int[] resultados) {
        super.onRequestPermissionsResult(pedido, permisos, resultados);
        if (pedido == PEDIR_GEO && geoCb != null) {
            geoCb.invoke(geoOrigen, tieneUbicacion(), false);
            geoCb = null;
        } else if (pedido == PEDIR_RUTA) {
            if (tieneUbicacion()) {
                RutaService.iniciar(this);
                sinAhorroDeBateria();
            } else {
                Estado.error(this, "Sin permiso de ubicación. Actívalo en Ajustes > Apps > Los Toros > Permisos > Ubicación.");
            }
        }
    }

    /** Una sola vez: pide que el ahorro de batería no cierre la app durante la ruta. */
    private void sinAhorroDeBateria() {
        if (Estado.bateriaPedida(this)) return;
        Estado.bateriaPedida(this, true);
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
            }
        } catch (Exception e) { /* algunos celulares no tienen esta pantalla */ }
    }

    // ---------- Compartir archivos ----------

    void compartir(String nombre, String mime, String b64) {
        try {
            String n = nombre == null ? "" : nombre.replaceAll("[^A-Za-z0-9._ -]", "_");
            if (n.length() == 0 || n.startsWith(".")) n = "archivo" + n;
            File dir = ArchivosProvider.carpeta(this);
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("carpeta");
            File f = new File(dir, n);
            FileOutputStream o = new FileOutputStream(f);
            o.write(Base64.decode(b64, Base64.DEFAULT));
            o.close();
            Uri u = Uri.parse("content://" + ArchivosProvider.AUTORIDAD + "/" + Uri.encode(n));
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime == null || mime.length() == 0 ? "application/octet-stream" : mime);
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.setClipData(ClipData.newRawUri(n, u));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Enviar o guardar"));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo preparar el archivo", Toast.LENGTH_SHORT).show();
        }
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1";
        }
    }
}
