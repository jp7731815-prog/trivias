package mx.misapps;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/** Muestra la pantalla (index.html) guardada en el celular y busca si hay una más nueva. */
public class MainActivity extends Activity {
    // Dirección fija y local: de ella dependen los datos guardados, no la cambies.
    private static final String CASA = "https://appassets.androidplatform.net/";
    private static final int GUARDAR = 1, ABRIR = 2;
    /** Si la app está en pantalla no hace falta avisar. */
    static volatile boolean enPantalla;
    private WebView web;
    private TextToSpeech voz;
    private boolean vozLista;
    private String respaldo, pendiente;
    private ValueCallback<Uri[]> archivo;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        FrameLayout marco = new FrameLayout(this);
        marco.setBackgroundColor(getColor(R.color.barra));
        marco.addView(web);
        marco.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
            return i.consumeSystemWindowInsets();
        });
        setContentView(marco);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setTextZoom(100);
        web.addJavascriptInterface(new Puente(), "Telefono");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!r.getUrl().toString().startsWith(CASA)) return null;
                if (!"/".equals(r.getUrl().getPath())) return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                return new WebResourceResponse("text/html", "utf-8", new ByteArrayInputStream(pantalla()));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (r.getUrl().toString().startsWith(CASA)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception e) { /* sin navegador */ }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> c, FileChooserParams p) {
                if (archivo != null) archivo.onReceiveValue(null);
                archivo = c;
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(p.getAcceptTypes().length > 0 && p.getAcceptTypes()[0].startsWith("image") ? "image/*" : "*/*"), ABRIR); }
                catch (Exception e) { archivo = null; return false; }
                return true;
            }
        });
        web.loadUrl(CASA);
        new Thread(this::actualizar).start();
    }

    private File nueva() { return new File(getFilesDir(), "pantalla.html"); }
    private SharedPreferences notas() { return getSharedPreferences("app", MODE_PRIVATE); }

    private byte[] pantalla() {
        try {
            // Si instalaron un APK más nuevo, gana la pantalla que trae adentro.
            if (nueva().exists() && notas().getInt("version", 0) == BuildConfig.VERSION_CODE) return leer(new FileInputStream(nueva()));
        } catch (Exception e) { /* usa la del APK */ }
        try { return leer(getAssets().open("index.html")); }
        catch (Exception e) { return "No se pudo abrir la app.".getBytes(StandardCharsets.UTF_8); }
    }

    static byte[] leer(InputStream in) throws Exception {
        try (InputStream i = in; ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 8000000) throw new Exception("muy grande"); }
            return o.toByteArray();
        }
    }

    private void actualizar() {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(BuildConfig.ACTUAL).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            if (c.getResponseCode() != 200) return;
            byte[] n = leer(c.getInputStream());
            String t = new String(n, StandardCharsets.UTF_8);
            if (!t.contains("dataset.listo") || !t.trim().endsWith("</html>") || Arrays.equals(n, pantalla())) return;
            File x = new File(getFilesDir(), "pantalla.tmp");
            try (FileOutputStream o = new FileOutputStream(x)) { o.write(n); }
            if (!x.renameTo(nueva())) return;
            notas().edit().putInt("version", BuildConfig.VERSION_CODE).commit();
            runOnUiThread(() -> { if (!isDestroyed()) Toast.makeText(this, "Hay una versión nueva. Cierra la app y ábrela otra vez.", Toast.LENGTH_LONG).show(); });
        } catch (Exception e) { /* sin internet: sigue con la que tiene */ }
    }

    private class Puente {
        @JavascriptInterface public void compartir(String t) {
            runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null)));
        }
        /** Solo en Mi Familia: arranca o detiene el servicio que recibe mensajes. */
        @JavascriptInterface public void chat(String json) {
            runOnUiThread(() -> {
                if (!BuildConfig.CHAT) return;
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3);
                startForegroundService(new Intent().setClassName(MainActivity.this, "mx.misapps.Chat").putExtra("conf", json));
            });
        }
        @JavascriptInterface public boolean chatListo() { return getSharedPreferences("chat", MODE_PRIVATE).getBoolean("listo", false); }
        @JavascriptInterface public void bateria() {
            runOnUiThread(() -> {
                try { startActivity(new Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", Uri.parse("package:" + getPackageName()))); }
                catch (Exception e) { aviso("Búscalo en Ajustes, Batería, Mi Familia: sin restricciones."); }
            });
        }
        @JavascriptInterface public void nube(String json) { runOnUiThread(() -> Nube.poner(MainActivity.this, json)); }
        @JavascriptInterface public void hablar(String t) { runOnUiThread(() -> decir(t)); }
        @JavascriptInterface public void recordatorios(String json) {
            runOnUiThread(() -> {
                Avisos.programar(MainActivity.this, json);
                if (Build.VERSION.SDK_INT >= 33 && json.length() > 2 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3);
            });
        }
        @JavascriptInterface public void guardar(String nombre, String datos) {
            runOnUiThread(() -> {
                respaldo = datos;
                try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(nombre.endsWith(".csv") ? "text/csv" : "application/json").putExtra(Intent.EXTRA_TITLE, nombre), GUARDAR); }
                catch (Exception e) { aviso("Este celular no deja guardar archivos."); }
            });
        }
    }

    /** Lee en voz alta. La primera vez prepara la voz y guarda lo último que se pidió. */
    private void decir(String t) {
        if (voz == null) {
            pendiente = t;
            voz = new TextToSpeech(this, e -> runOnUiThread(() -> {
                if (e != TextToSpeech.SUCCESS || voz == null) return;
                if (voz.setLanguage(new Locale("es", "MX")) < 0) voz.setLanguage(new Locale("es"));
                voz.setSpeechRate(0.9f);
                vozLista = true;
                if (pendiente != null) decir(pendiente);
            }));
        } else if (!vozLista) pendiente = t;
        else { pendiente = null; voz.speak(t, TextToSpeech.QUEUE_FLUSH, null, "voz"); }
    }

    private void aviso(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    @Override protected void onActivityResult(int q, int r, Intent i) {
        Uri u = r == RESULT_OK && i != null ? i.getData() : null;
        if (q == ABRIR && archivo != null) { archivo.onReceiveValue(u == null ? null : new Uri[]{u}); archivo = null; }
        if (q == GUARDAR && u != null) {
            if (respaldo == null) { aviso("No se guardó. Inténtalo otra vez."); return; }
            try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(respaldo.getBytes(StandardCharsets.UTF_8)); aviso("Archivo guardado."); }
            catch (Exception e) { aviso("No se pudo guardar el archivo."); }
        }
    }

    @Override public void onBackPressed() {
        web.evaluateJavascript("(()=>{const d=document.querySelector('dialog[open]');if(d){d.close();return true}return !!(window.atras&&window.atras())})()", v -> { if (!"true".equals(v)) finish(); });
    }

    @Override protected void onStart() { super.onStart(); enPantalla = true; }

    @Override protected void onStop() { enPantalla = false; if (voz != null) voz.stop(); super.onStop(); }

    @Override protected void onDestroy() { if (voz != null) voz.shutdown(); web.destroy(); super.onDestroy(); }
}
