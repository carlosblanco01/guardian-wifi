package com.consultorioti.guardianwifi;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

/** Guarda en el celular la lista de dispositivos conocidos y bloqueados. */
public class Almacen {

    private final SharedPreferences sp;

    public Almacen(Context ctx) {
        sp = ctx.getSharedPreferences("guardian", Context.MODE_PRIVATE);
    }

    public synchronized JSONObject cargar() {
        try {
            return new JSONObject(sp.getString("db", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    public synchronized void guardarDb(JSONObject db) {
        sp.edit().putString("db", db.toString()).apply();
    }

    public synchronized void guardar(JSONObject d) throws JSONException {
        JSONObject db = cargar();
        String mac = d.optString("mac", "").toLowerCase();
        if (!db.has(mac)) return;
        JSONObject x = db.getJSONObject(mac);
        copiar(d, x, "nombre", 40);
        copiar(d, x, "dueno", 30);
        copiar(d, x, "icono", 16);
        String estado = d.optString("estado", "");
        if (estado.equals("nuevo") || estado.equals("conocido") || estado.equals("bloqueado")) {
            x.put("estado", estado);
        }
        guardarDb(db);
    }

    public synchronized void olvidar(String mac) {
        JSONObject db = cargar();
        db.remove(mac == null ? "" : mac.toLowerCase());
        guardarDb(db);
    }

    private static void copiar(JSONObject de, JSONObject a, String campo, int max) throws JSONException {
        if (!de.has(campo)) return;
        String v = de.optString(campo, "");
        a.put(campo, v.length() > max ? v.substring(0, max) : v);
    }
}
