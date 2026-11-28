package com.consultorioti.guardianwifi;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private WebView web;
    private Almacen almacen;
    private Escaner escaner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.parseColor("#0A0F1C"));

        almacen = new Almacen(this);
        escaner = new Escaner(this, almacen);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0A0F1C"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);

        web.addJavascriptInterface(new Puente(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String ruta = u.getPath() == null ? "/" : u.getPath();
                try {
                    if (ruta.equals("/") || ruta.equals("/index.html")) {
                        return respuesta(200, "text/html", leerAsset("index.html"));
                    }
                    if (ruta.equals("/api/escanear")) {
                        return respuesta(200, "application/json", escaner.escanear().toString());
                    }
                    if (ruta.equals("/api/senal")) {
                        JSONObject sen = escaner.senal();
                        return respuesta(200, "application/json", new JSONObject().put("senal", sen == null ? JSONObject.NULL : sen).toString());
                    }
                    if (ruta.equals("/api/estado")) {
                        return respuesta(200, "application/json", escaner.estado().toString());
                    }
                    return respuesta(404, "application/json", "{}");
                } catch (Exception e) {
                    String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    try {
                        return respuesta(200, "application/json", new JSONObject().put("error", msg).toString());
                    } catch (Exception ignored) {
                        return respuesta(500, "application/json", "{\"error\":\"error\"}");
                    }
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                abrirExterno(u.toString());
                return true;
            }
        });
        web.loadUrl("https://" + HOST + "/");
    }

    private WebResourceResponse respuesta(int codigo, String tipo, String cuerpo) {
        Map<String, String> cab = new HashMap<>();
        cab.put("Cache-Control", "no-store");
        InputStream datos = new ByteArrayInputStream(cuerpo.getBytes(StandardCharsets.UTF_8));
        return new WebResourceResponse(tipo, "utf-8", codigo, codigo == 200 ? "OK" : "Error", cab, datos);
    }

    private String leerAsset(String nombre) throws Exception {
        try (InputStream in = getAssets().open(nombre)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void abrirExterno(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    /** Funciones que la página puede llamar con window.Android.xxx() */
    public class Puente {
        @JavascriptInterface
        public String post(String ruta, String cuerpo) {
            try {
                JSONObject d = new JSONObject(cuerpo);
                if ("/api/guardar".equals(ruta)) almacen.guardar(d);
                else if ("/api/olvidar".equals(ruta)) almacen.olvidar(d.optString("mac"));
                return "{\"ok\":true}";
            } catch (Exception e) {
                return "{\"error\":\"datos inválidos\"}";
            }
        }

        @JavascriptInterface
        public void copiar(String texto) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Guardián WiFi", texto));
        }

        @JavascriptInterface
        public void abrir(final String url) {
            if (url == null || !url.startsWith("http://") && !url.startsWith("https://")) return;
            runOnUiThread(() -> abrirExterno(url));
        }
    }
}
