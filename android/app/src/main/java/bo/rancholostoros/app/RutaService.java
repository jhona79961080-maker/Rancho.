package bo.rancholostoros.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.Context;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Servicio con aviso fijo ("En ruta") que lee el GPS y manda la ubicación al servidor
 * más o menos cada 45 segundos, aunque el conductor use otras apps o apague la pantalla.
 */
public class RutaService extends Service implements LocationListener {
    static final String CANAL = "ruta";
    static final int AVISO = 71;
    static final String TERMINAR = "bo.rancholostoros.app.TERMINAR";
    private static final String GPS = LocationManager.GPS_PROVIDER;
    private static final String RED = LocationManager.NETWORK_PROVIDER;

    static volatile RutaService activa;

    private Handler h;
    private HandlerThread hilo;
    private Handler red;
    private LocationManager lm;
    private Location ultima;
    private Location enviada;
    private long tEnvio;
    private boolean enviando;
    private boolean gpsPedido;
    private boolean vivo;

    private final Runnable latido = new Runnable() {
        @Override public void run() {
            revisar();
            h.postDelayed(this, 30000);
        }
    };

    static void iniciar(Context c) {
        Intent i = new Intent(c, RutaService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void parar(Context c) {
        Estado.activo(c, false);
        c.stopService(new Intent(c, RutaService.class));
    }

    static void cambioProxima() {
        final RutaService s = activa;
        if (s == null) return;
        s.h.post(new Runnable() {
            @Override public void run() { if (s.vivo) s.enviar(); }
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        h = new Handler(Looper.getMainLooper());
        hilo = new HandlerThread("envio");
        hilo.start();
        red = new Handler(hilo.getLooper());
        crearCanal();
        vivo = true;
        activa = this;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && TERMINAR.equals(intent.getAction())) {
            terminarDesdeAviso();
            return START_NOT_STICKY;
        }
        if (intent == null && !Estado.activo(this)) {   // el sistema la reinició, pero ya no hay ruta
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            Notification n = aviso("Buscando tu ubicación…");
            if (Build.VERSION.SDK_INT >= 29) startForeground(AVISO, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(AVISO, n);
        } catch (Exception e) {
            Estado.error(this, "El celular no dejó compartir la ubicación. Abre la app y toca «Empezar ruta» otra vez.");
            stopSelf();
            return START_NOT_STICKY;
        }
        Estado.activo(this, true);
        pedirGps();
        h.removeCallbacks(latido);
        h.postDelayed(latido, 30000);
        if (ultima != null) enviar();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        vivo = false;
        quitarGps();
        h.removeCallbacksAndMessages(null);
        hilo.quitSafely();
        if (activa == this) activa = null;
        super.onDestroy();
    }

    // ---------- GPS ----------

    private void pedirGps() {
        if (gpsPedido) return;
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return;
        try {
            List<String> hay = lm.getAllProviders();
            if (hay.contains(GPS)) lm.requestLocationUpdates(GPS, 10000L, 15f, this, Looper.getMainLooper());
            if (hay.contains(RED)) lm.requestLocationUpdates(RED, 20000L, 30f, this, Looper.getMainLooper());
            gpsPedido = true;
            Location a = hay.contains(GPS) ? lm.getLastKnownLocation(GPS) : null;
            Location b = hay.contains(RED) ? lm.getLastKnownLocation(RED) : null;
            Location m = mejor(a, b);
            if (m != null && System.currentTimeMillis() - m.getTime() < 120000) onLocationChanged(m);
            revisarProveedores();
        } catch (SecurityException e) {
            Estado.error(this, "Falta el permiso de ubicación. Actívalo en Ajustes > Apps > Los Toros > Permisos.");
            actualizarAviso("Falta el permiso de ubicación");
        }
    }

    private void quitarGps() {
        if (lm != null && gpsPedido) {
            try { lm.removeUpdates(this); } catch (Exception e) { /* nada */ }
        }
        gpsPedido = false;
    }

    private static Location mejor(Location a, Location b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.getTime() >= b.getTime() ? a : b;
    }

    private void revisarProveedores() {
        if (lm == null) return;
        boolean prendido = false;
        try { prendido = lm.isProviderEnabled(GPS) || lm.isProviderEnabled(RED); } catch (Exception e) { prendido = true; }
        if (!prendido) {
            Estado.error(this, "La ubicación del celular está apagada. Préndela para que la tienda vea tu avance.");
            actualizarAviso("Prende la ubicación del celular");
        } else if (Estado.error(this).contains("ubicación del celular")) {
            Estado.error(this, "");
        }
    }

    @Override
    public void onLocationChanged(Location l) {
        if (l == null || !vivo) return;
        // Si ya hay un punto bueno del GPS, no lo cambia por uno peor de la red de celular.
        if (ultima != null && RED.equals(l.getProvider()) && GPS.equals(ultima.getProvider())
                && l.getTime() - ultima.getTime() < 60000 && l.getAccuracy() > ultima.getAccuracy()) return;
        ultima = l;
        Estado.pos(this, l);
        if (Estado.error(this).contains("ubicación del celular")) Estado.error(this, "");
        revisar();
    }

    @Override public void onStatusChanged(String proveedor, int estado, Bundle extras) { }
    @Override public void onProviderEnabled(String proveedor) { revisarProveedores(); }
    @Override public void onProviderDisabled(String proveedor) { revisarProveedores(); }

    // ---------- Envío ----------

    private void revisar() {
        if (ultima == null) return;
        long ahora = SystemClock.elapsedRealtime();
        float d = enviada == null ? Float.MAX_VALUE : enviada.distanceTo(ultima);
        if (tEnvio == 0 || ahora - tEnvio > 45000 || (d > 150 && ahora - tEnvio > 15000)) enviar();
    }

    void enviar() {
        if (enviando || ultima == null || !vivo) return;
        final String api = Estado.api(this);
        if (api.length() == 0) return;
        enviando = true;
        tEnvio = SystemClock.elapsedRealtime();
        enviada = ultima;
        final String cuerpo = cuerpo("pos", ultima, true);
        red.post(new Runnable() {
            @Override public void run() {
                final String r = Envio.post(api, cuerpo);
                h.post(new Runnable() {
                    @Override public void run() {
                        enviando = false;
                        if (vivo) respuesta(r);
                    }
                });
            }
        });
    }

    private String cuerpo(String accion, Location l, boolean conProxima) {
        try {
            JSONArray a = new JSONArray();
            a.put(Estado.token(this));
            a.put(accion);
            if (l != null) {
                JSONObject p = new JSONObject();
                p.put("lat", l.getLatitude());
                p.put("lng", l.getLongitude());
                p.put("acc", (double) l.getAccuracy());
                a.put(p);
            } else {
                a.put(JSONObject.NULL);
            }
            Object prox = JSONObject.NULL;
            if (conProxima) {
                String s = Estado.proxima(this);
                if (s != null && s.startsWith("{")) prox = new JSONObject(s);
            }
            a.put(prox);
            JSONObject extra = new JSONObject();
            extra.put("app", 1);
            a.put(extra);
            JSONObject o = new JSONObject();
            o.put("fn", "rutaConductor");
            o.put("args", a);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    private void respuesta(String r) {
        if (r == null) {
            Estado.error(this, "Sin señal: tu ubicación se manda cuando vuelva el internet.");
            actualizarAviso("Sin señal · se manda cuando vuelva el internet");
            tEnvio -= 25000;   // vuelve a intentar antes
            return;
        }
        try {
            JSONObject o = new JSONObject(r);
            if (o.optBoolean("ok")) {
                JSONObject res = o.optJSONObject("r");
                if (res != null && res.has("activo") && !res.optBoolean("activo")) {   // la ruta ya se terminó en otro lado
                    cerrar();
                    return;
                }
                Estado.enviado(this, System.currentTimeMillis());
                actualizarAviso("La tienda ve dónde estás · " + hora());
            } else {
                String e = o.optString("e", "");
                if (e.contains("SESION_EXPIRADA")) {
                    Estado.error(this, "Tu sesión terminó: abre la app y vuelve a entrar.");
                    cerrar();
                    return;
                }
                Estado.error(this, e.replaceFirst("^Exception:\\s*", ""));
            }
        } catch (Exception x) {
            Estado.error(this, "El servidor no respondió bien. Se vuelve a intentar.");
        }
    }

    private void cerrar() {
        Estado.terminada(this);
        quitarGps();
        stopForeground(Service.STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    /** Botón "Terminar ruta" del aviso. */
    private void terminarDesdeAviso() {
        final String api = Estado.api(this);
        final String cuerpo = cuerpo("terminar", ultima, false);
        Estado.terminada(this);
        quitarGps();
        h.removeCallbacks(latido);
        if (api.length() == 0) { stopForeground(Service.STOP_FOREGROUND_REMOVE); stopSelf(); return; }
        actualizarAviso("Terminando la ruta…");
        red.post(new Runnable() {
            @Override public void run() {
                Envio.post(api, cuerpo);
                h.post(new Runnable() {
                    @Override public void run() {
                        stopForeground(Service.STOP_FOREGROUND_REMOVE);
                        stopSelf();
                    }
                });
            }
        });
    }

    // ---------- Aviso fijo ----------

    private void crearCanal() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CANAL, "Ruta de entregas", NotificationManager.IMPORTANCE_LOW);
            c.setDescription("Aviso fijo mientras la tienda ve tu ubicación");
            c.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(c);
        }
    }

    private Notification aviso(String texto) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent abrir = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pa = PendingIntent.getActivity(this, 1, abrir, fl);
        PendingIntent pt = PendingIntent.getService(this, 2, new Intent(this, RutaService.class).setAction(TERMINAR), fl);
        b.setSmallIcon(R.drawable.ic_ruta)
                .setContentTitle("En ruta · Rancho Los Toros")
                .setContentText(texto)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setColor(0xFF7B1E2A)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(pa)
                .addAction(new Notification.Action.Builder(null, "Terminar ruta", pt).build());
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private void actualizarAviso(String texto) {
        if (!vivo) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(AVISO, aviso(texto));
    }

    private static String hora() {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
    }
}
