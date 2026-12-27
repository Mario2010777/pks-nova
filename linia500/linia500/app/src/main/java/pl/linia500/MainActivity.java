package pl.linia500;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.webkit.*;
import android.widget.*;

public class MainActivity extends Activity {
    private final String[] keys = {"mapa", "odjazdy"};
    private final String[] start = {"https://zbiorkom.live", "https://kiedyprzyjedzie.pl"};
    private final WebView[] web = new WebView[2];
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("linia500", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        LinearLayout bar = new LinearLayout(this);
        String[] labels = {"Mapa", "Odjazdy", "Obie", "Odśwież"};
        for (int i = 0; i < labels.length; i++) {
            final int n = i;
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setAllCaps(false);
            b.setOnClickListener(v -> {
                if (n < 3) show(n);
                else for (WebView w : web) if (w.getVisibility() == View.VISIBLE) w.reload();
            });
            bar.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(bar);

        for (int i = 0; i < 2; i++) {
            web[i] = create(keys[i]);
            root.addView(web[i], new LinearLayout.LayoutParams(-1, 0, 1));
            web[i].loadUrl(prefs.getString(keys[i], start[i]));
        }
        setContentView(root);
        show(prefs.getInt("tryb", 2));

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    private WebView create(String key) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        w.setWebViewClient(new WebViewClient() {
            // zapamiętuje ostatnią otwartą stronę, także przy zmianie widoku bez przeładowania
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                if (url.startsWith("https://")) prefs.edit().putString(key, url).apply();
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                boolean ours = origin.contains("zbiorkom.live") || origin.contains("kiedyprzyjedzie.pl");
                cb.invoke(origin, ours, false);
            }
        });
        return w;
    }

    private void show(int mode) {
        web[0].setVisibility(mode == 1 ? View.GONE : View.VISIBLE);
        web[1].setVisibility(mode == 0 ? View.GONE : View.VISIBLE);
        prefs.edit().putInt("tryb", mode).apply();
    }

    @Override public void onBackPressed() {
        for (WebView w : web)
            if (w.getVisibility() == View.VISIBLE && w.canGoBack()) { w.goBack(); return; }
        super.onBackPressed();
    }
}
