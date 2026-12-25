package app.rafiq.ramadan;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.IOException;

public class MainActivity extends Activity {
    private static final String HOST = "app.local";
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private String pendingTab;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(0xFF14143A);
        getWindow().setNavigationBarColor(0xFF14143A);
        pendingTab = getIntent().getStringExtra("tab");
        web = new WebView(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF14143A);
        root.addView(web);
        // keep content clear of the status and navigation bars
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });
        setContentView(root);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!HOST.equals(r.getUrl().getHost())) return null;
                String path = r.getUrl().getPath().substring(1);
                if (path.isEmpty()) path = "index.html";
                String type = path.endsWith(".html") ? "text/html" : path.endsWith(".json") ? "application/json"
                        : path.endsWith(".woff2") ? "font/woff2" : path.endsWith(".wav") ? "audio/wav" : "image/png";
                try { return new WebResourceResponse(type, "utf-8", getAssets().open(path)); }
                catch (IOException e) { return null; }
            }
            @Override public void onPageFinished(WebView v, String url) { openPending(); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (HOST.equals(r.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                try { startActivityForResult(p.createIntent(), 1); }
                catch (Exception e) { picker = null; return false; }
                return true;
            }
        });
        web.loadUrl("https://" + HOST + "/index.html");
    }

    private void openPending() {
        if (pendingTab != null && pendingTab.matches("[a-z0-9:]+")) {
            web.evaluateJavascript("window.openTab&&openTab('" + pendingTab + "')", null);
        }
        pendingTab = null;
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        pendingTab = intent.getStringExtra("tab");
        openPending();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && picker != null) {
            picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            picker = null;
        }
    }

    @Override protected void onResume() { super.onResume(); Adhan.scheduleNext(this); }

    /** The phone's back button goes back inside the app first. */
    @Override public void onBackPressed() {
        web.evaluateJavascript("(function(){var b=document.getElementById('back');if(b&&!b.hidden){b.click();return true}return false})()",
                r -> { if (!"true".equals(r)) finish(); });
    }

    class Bridge {
        @JavascriptInterface public void schedule(String json) { Adhan.save(MainActivity.this, json); }
        @JavascriptInterface public void cancel() { Adhan.cancel(MainActivity.this); }
        @JavascriptInterface public String dlList(String folder) { return Audio.list(MainActivity.this, folder); }
        @JavascriptInterface public String audioB64(String folder, int s, int a) { return Audio.b64(MainActivity.this, folder, s, a); }
        @JavascriptInterface public void dlDelete(String folder, int s) { Audio.delete(MainActivity.this, folder, s); }
        @JavascriptInterface public void dlStop() { Audio.stop = true; }
        @JavascriptInterface public void dlStart(String folder, int sura, int count) {
            Audio.download(MainActivity.this, folder, sura, count, (done, total, st) -> runOnUiThread(() ->
                web.evaluateJavascript("window.onDl&&onDl('" + folder + "'," + sura + "," + done + "," + total + ",'" + st + "')", null)));
        }
        @JavascriptInterface public void test(String sound) { Adhan.test(MainActivity.this, "هذا تنبيه تجريبي من رفيق رمضان", sound); }
        @JavascriptInterface public void test2(String sound, String text) { Adhan.test(MainActivity.this, text, sound); }
        @JavascriptInterface public void speak(String text) { Speaker.say(MainActivity.this, text); }
        @JavascriptInterface public void preview(String sound) {
            int raw = Adhan.rawId(MainActivity.this, sound);
            if (raw == 0) return;
            android.media.MediaPlayer mp = android.media.MediaPlayer.create(MainActivity.this, raw);
            if (mp == null) return;
            mp.setOnCompletionListener(android.media.MediaPlayer::release);
            mp.start();
        }
        @JavascriptInterface public void permissions() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
                else askExact();
            });
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { askExact(); }

    private void askExact() {
        if (Build.VERSION.SDK_INT >= 31 && !((AlarmManager) getSystemService(ALARM_SERVICE)).canScheduleExactAlarms())
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
    }
}
