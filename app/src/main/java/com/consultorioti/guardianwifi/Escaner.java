package com.consultorioti.guardianwifi;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Busca los aparatos conectados al mismo WiFi que el celular. */
public class Escaner {

    private static final int[] PUERTOS = {80, 443, 62078, 8008, 445, 8080};
    private static final Pattern IP = Pattern.compile("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b");
    private static final Pattern MAC = Pattern.compile("\\b([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})\\b");

    private final Context ctx;
    private final Almacen almacen;

    public Escaner(Context ctx, Almacen almacen) {
        this.ctx = ctx;
        this.almacen = almacen;
    }

    // ------------------------------------------------------------------ red
    private String[] infoRed() throws Exception {
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network n = cm == null ? null : cm.getActiveNetwork();
        if (n == null) throw new Exception("No hay conexión. Conéctate a tu WiFi.");
        NetworkCapabilities caps = cm.getNetworkCapabilities(n);
        if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            throw new Exception("Estás usando datos móviles. Conéctate a tu WiFi.");
        }
        LinkProperties lp = cm.getLinkProperties(n);
        String miIp = null, router = null;
        if (lp != null) {
            for (LinkAddress la : lp.getLinkAddresses()) {
                if (la.getAddress() instanceof Inet4Address) miIp = la.getAddress().getHostAddress();
            }
            for (RouteInfo r : lp.getRoutes()) {
                if (r.isDefaultRoute() && r.getGateway() instanceof Inet4Address) {
                    router = r.getGateway().getHostAddress();
                }
            }
        }
        if (miIp == null) throw new Exception("No pude saber la dirección de tu WiFi");
        String base = miIp.substring(0, miIp.lastIndexOf('.') + 1);
        if (router == null) router = base + "1";
        return new String[]{miIp, router, base};
    }

    private static final Pattern TIEMPO = Pattern.compile("time[=<]\\s*([\\d.]+)\\s*ms");

    /** Devuelve el tiempo de respuesta en ms, o -1 si nadie respondió. */
    private double vivo(String ip) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"/system/bin/ping", "-c", "1", "-W", "1", ip});
            if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String l;
                    while ((l = br.readLine()) != null) sb.append(l).append('\n');
                }
                Matcher m = TIEMPO.matcher(sb);
                return m.find() ? Double.parseDouble(m.group(1)) : 1;
            }
        } catch (Exception ignored) {
        } finally {
            if (p != null) p.destroy();
        }
        for (int puerto : PUERTOS) {
            long t0 = System.nanoTime();
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(ip, puerto), 220);
                return (System.nanoTime() - t0) / 1e6;
            } catch (ConnectException ce) {
                String m = String.valueOf(ce.getMessage());
                if (m.contains("ECONNREFUSED") || m.contains("refused")) return (System.nanoTime() - t0) / 1e6;
            } catch (Exception ignored) {
            }
        }
        return -1;
    }

    /** Señal WiFi que recibe este celular. null si no se puede leer. */
    public JSONObject senal() {
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return null;
            WifiInfo wi = wm.getConnectionInfo();
            if (wi == null) return null;
            int rssi = wi.getRssi();
            if (rssi <= -127 || rssi >= 0) return null;
            return new JSONObject().put("rssi", rssi).put("frecuencia", wi.getFrequency());
        } catch (Exception e) {
            return null;
        }
    }

    /** Solo funciona en Android 9 o anterior; en Android 10+ el sistema lo bloquea. */
    private Map<String, String> tablaArp() {
        Map<String, String> res = new HashMap<>();
        StringBuilder texto = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/net/arp"))) {
            String l;
            while ((l = br.readLine()) != null) texto.append(l).append('\n');
        } catch (Exception ignored) {
        }
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"ip", "neigh"});
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String l;
                while ((l = br.readLine()) != null) texto.append(l).append('\n');
            }
            p.destroy();
        } catch (Exception ignored) {
        }
        for (String linea : texto.toString().split("\n")) {
            if (linea.contains("FAILED") || linea.contains("INCOMPLETE")) continue;
            Matcher mi = IP.matcher(linea), mm = MAC.matcher(linea);
            if (mi.find() && mm.find()) {
                String mac = mm.group(1).toLowerCase(Locale.ROOT);
                if (mac.equals("00:00:00:00:00:00") || mac.equals("ff:ff:ff:ff:ff:ff")) continue;
                res.put(mi.group(1), mac);
            }
        }
        return res;
    }

    private static boolean macPrivada(String mac) {
        try {
            return (Integer.parseInt(mac.substring(0, 2), 16) & 2) != 0;
        } catch (Exception e) {
            return false;
        }
    }

    // ----------------------------------------------------------- pistas
    private static final Object[][] PISTAS = {
            {new String[]{"iphone", "ipad"}, "phone", "iPhone / iPad"},
            {new String[]{"android", "galaxy", "redmi", "xiaomi", "moto", "huawei", "oppo", "pixel", "phone", "celular"}, "phone", "Celular"},
            {new String[]{"macbook", "laptop", "portatil", "notebook"}, "laptop", "Portátil"},
            {new String[]{"desktop", "pc", "imac", "windows"}, "desktop", "Computador"},
            {new String[]{"tv", "roku", "chromecast", "firetv", "bravia", "lg", "samsung"}, "tv", "Televisor"},
            {new String[]{"xbox", "playstation", "ps4", "ps5", "nintendo", "switch"}, "gamepad", "Consola"},
            {new String[]{"printer", "epson", "hp", "canon", "brother", "impresora"}, "printer", "Impresora"},
            {new String[]{"echo", "alexa", "google-home", "nest", "sonos", "homepod"}, "speaker", "Parlante inteligente"},
            {new String[]{"watch"}, "watch", "Reloj"},
            {new String[]{"cam", "dvr", "ezviz", "hikvision", "imou"}, "camera", "Cámara"},
    };

    private static String[] adivinar(String nombre, String mac, boolean esRouter, boolean esYo) {
        if (esRouter) return new String[]{"router", "Tu router (el que reparte el WiFi)"};
        if (esYo) return new String[]{"phone", "Este celular (donde corre el Guardián)"};
        String n = nombre.toLowerCase(Locale.ROOT);
        for (Object[] p : PISTAS) {
            for (String clave : (String[]) p[0]) {
                if (n.contains(clave)) return new String[]{(String) p[1], (String) p[2]};
            }
        }
        if (mac != null && macPrivada(mac)) return new String[]{"phone", "MAC privada: casi siempre es un celular o tablet"};
        return new String[]{"unknown", "Sin pistas: revisa los aparatos de tu casa"};
    }

    // ------------------------------------------------------------ escaneo
    public JSONObject escanear() throws Exception {
        String[] red = infoRed();
        final String miIp = red[0], router = red[1], base = red[2];

        final Set<String> vivos = Collections.newSetFromMap(new ConcurrentHashMap<>());
        final Map<String, Double> latencias = new ConcurrentHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(48);
        for (int i = 1; i < 255; i++) {
            final String ip = base + i;
            if (ip.equals(miIp)) continue;
            pool.submit(() -> {
                double ms = vivo(ip);
                if (ms >= 0) {
                    vivos.add(ip);
                    latencias.put(ip, ms);
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(45, TimeUnit.SECONDS);
        pool.shutdownNow();
        vivos.add(miIp);
        vivos.add(router);

        Map<String, String> arp = tablaArp();

        final Map<String, String> nombres = new ConcurrentHashMap<>();
        ExecutorService pn = Executors.newFixedThreadPool(24);
        for (final String ip : vivos) {
            pn.submit(() -> {
                try {
                    String h = InetAddress.getByName(ip).getCanonicalHostName();
                    if (h != null && !h.equals(ip)) nombres.put(ip, h.split("\\.")[0]);
                } catch (Exception ignored) {
                }
            });
        }
        pn.shutdown();
        pn.awaitTermination(6, TimeUnit.SECONDS);
        pn.shutdownNow();

        String ahora = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new java.util.Date());
        JSONArray nuevos = new JSONArray(), alarmas = new JSONArray();
        Set<String> enLinea = new HashSet<>();
        JSONObject db;
        synchronized (almacen) {
            db = almacen.cargar();
            for (String ip : vivos) {
                String mac = arp.get(ip);
                boolean sinMac = mac == null;
                String clave = sinMac ? "ip-" + ip : mac;
                boolean esRouter = ip.equals(router), esYo = ip.equals(miIp);
                if (esYo) clave = "este-celular";
                enLinea.add(clave);
                String nombreRed = nombres.containsKey(ip) ? nombres.get(ip) : "";
                String[] adiv = adivinar(nombreRed, mac, esRouter, esYo);
                JSONObject d = db.optJSONObject(clave);
                if (d == null) {
                    d = new JSONObject();
                    d.put("estado", "nuevo").put("nombre", "").put("dueno", "")
                            .put("icono", adiv[0]).put("primera_vez", ahora);
                    if (esRouter || esYo) {
                        d.put("estado", "conocido").put("nombre", esRouter ? "Mi router" : "Este celular");
                    } else {
                        nuevos.put(clave);
                    }
                    db.put(clave, d);
                } else if ("bloqueado".equals(d.optString("estado"))) {
                    alarmas.put(clave);
                }
                d.put("ip", ip).put("nombre_red", nombreRed).put("pista", adiv[1])
                        .put("ultima_vez", ahora).put("privada", mac != null && macPrivada(mac))
                        .put("es_router", esRouter).put("es_yo", esYo).put("sin_mac", sinMac || esYo);
                if (esYo) d.put("latencia_ms", 0);
                else if (latencias.containsKey(ip)) d.put("latencia_ms", latencias.get(ip));
                else d.remove("latencia_ms");
            }
            almacen.guardarDb(db);
        }

        JSONObject r = new JSONObject();
        r.put("red", new JSONObject().put("mi_ip", miIp).put("router", router)
                .put("subred", base + "0/24").put("hora", ahora));
        r.put("dispositivos", lista(db, enLinea));
        r.put("nuevos", nuevos);
        r.put("alarmas", alarmas);
        JSONObject sen = senal();
        if (sen != null) r.put("senal", sen);
        return r;
    }

    public JSONObject estado() throws JSONException {
        JSONObject red = new JSONObject();
        try {
            String[] info = infoRed();
            red.put("mi_ip", info[0]).put("router", info[1]);
        } catch (Exception e) {
            red.put("mi_ip", "").put("router", "192.168.1.1");
        }
        return new JSONObject().put("red", red).put("dispositivos", lista(almacen.cargar(), null));
    }

    private static int orden(String estado) {
        switch (estado) {
            case "bloqueado": return 0;
            case "nuevo": return 1;
            case "conocido": return 2;
            default: return 3;
        }
    }

    private static long numIp(String ip) {
        long v = 0;
        for (String p : ip.split("\\.")) {
            try { v = v * 256 + Integer.parseInt(p); } catch (Exception e) { v = v * 256; }
        }
        return v;
    }

    private static JSONArray lista(JSONObject db, Set<String> enLinea) throws JSONException {
        List<JSONObject> l = new ArrayList<>();
        Iterator<String> it = db.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject d = new JSONObject(db.getJSONObject(k).toString());
            d.put("mac", k);
            d.put("en_linea", enLinea != null && enLinea.contains(k));
            if (!d.has("sin_mac")) d.put("sin_mac", k.startsWith("ip-") || k.equals("este-celular"));
            l.add(d);
        }
        Collections.sort(l, (a, b) -> {
            boolean la = a.optBoolean("en_linea"), lb = b.optBoolean("en_linea");
            if (la != lb) return la ? -1 : 1;
            int c = Integer.compare(orden(a.optString("estado")), orden(b.optString("estado")));
            if (c != 0) return c;
            return Long.compare(numIp(a.optString("ip", "0")), numIp(b.optString("ip", "0")));
        });
        JSONArray arr = new JSONArray();
        for (JSONObject o : l) arr.put(o);
        return arr;
    }
}
