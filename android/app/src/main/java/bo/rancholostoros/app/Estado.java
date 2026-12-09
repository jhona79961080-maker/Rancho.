package bo.rancholostoros.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;

import org.json.JSONObject;

/** Lo que la app recuerda de la ruta (sobrevive si el celular cierra la app). */
final class Estado {
    private Estado() {}

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("ruta", Context.MODE_PRIVATE);
    }

    static void preparar(Context c, String api, String token, String proxima) {
        SharedPreferences.Editor e = p(c).edit()
                .putString("api", api)
                .putString("token", token == null ? "" : token)
                .putString("proxima", proxima == null ? "null" : proxima)
                .putBoolean("terminada", false)
                .putString("error", "");
        if (!activo(c)) e.remove("enviado").remove("lat").remove("lng").remove("acc").remove("tpos");
        e.apply();
    }

    static boolean activo(Context c) { return p(c).getBoolean("activo", false); }
    static void activo(Context c, boolean a) { p(c).edit().putBoolean("activo", a).apply(); }
    static void terminada(Context c) { p(c).edit().putBoolean("activo", false).putBoolean("terminada", true).apply(); }

    static String api(Context c) { return p(c).getString("api", ""); }
    static String token(Context c) { return p(c).getString("token", ""); }
    static String proxima(Context c) { return p(c).getString("proxima", "null"); }
    static void proxima(Context c, String j) { p(c).edit().putString("proxima", j == null ? "null" : j).apply(); }

    static String error(Context c) { return p(c).getString("error", ""); }
    static void error(Context c, String e) { p(c).edit().putString("error", e == null ? "" : e).apply(); }
    static void enviado(Context c, long t) { p(c).edit().putLong("enviado", t).putString("error", "").apply(); }

    static void pos(Context c, Location l) {
        p(c).edit()
                .putString("lat", String.valueOf(l.getLatitude()))
                .putString("lng", String.valueOf(l.getLongitude()))
                .putFloat("acc", l.getAccuracy())
                .putLong("tpos", l.getTime())
                .apply();
    }

    static boolean bateriaPedida(Context c) { return p(c).getBoolean("bateria", false); }
    static void bateriaPedida(Context c, boolean b) { p(c).edit().putBoolean("bateria", b).apply(); }

    /** Para la app web: {activo, terminada, error, enviado, lat, lng, acc, tpos}. */
    static String json(Context c) {
        SharedPreferences s = p(c);
        try {
            JSONObject o = new JSONObject();
            o.put("activo", s.getBoolean("activo", false));
            o.put("terminada", s.getBoolean("terminada", false));
            o.put("error", s.getString("error", ""));
            long env = s.getLong("enviado", 0);
            if (env > 0) o.put("enviado", env);
            String lat = s.getString("lat", null);
            if (lat != null) {
                o.put("lat", Double.parseDouble(lat));
                o.put("lng", Double.parseDouble(s.getString("lng", "0")));
                o.put("acc", (double) s.getFloat("acc", 0f));
                o.put("tpos", s.getLong("tpos", 0));
            }
            return o.toString();
        } catch (Exception x) {
            return "{}";
        }
    }
}
