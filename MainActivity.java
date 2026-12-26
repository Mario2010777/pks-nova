package pl.bus500;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String BASE = "https://pksnova.kiedyprzyjedzie.pl";
    private static final String STOP_NUMBER = "1669"; // Cieliczańska pos. 24
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::refresh;
    private TextView text;
    private String stopId;
    private boolean busy, visible;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        text = new TextView(this);
        text.setTextSize(20);
        text.setPadding(40, 60, 40, 60);
        text.setText("Pobieram…");
        text.setOnClickListener(v -> refresh());
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        setContentView(scroll);
    }

    @Override protected void onResume() { super.onResume(); visible = true; refresh(); }
    @Override protected void onPause() { super.onPause(); visible = false; handler.removeCallbacks(tick); }

    private void refresh() {
        handler.removeCallbacks(tick);
        if (busy) return;
        busy = true;
        new Thread(() -> {
            String result;
            try { result = load(); }
            catch (Exception e) { result = "Nie udało się pobrać danych:\n" + e; }
            final String out = result;
            handler.post(() -> {
                busy = false;
                text.setText(out);
                if (visible) handler.postDelayed(tick, 30000);
            });
        }).start();
    }

    private String get(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    private String load() throws Exception {
        if (stopId == null) {
            JSONArray stops = new JSONObject(get("/stops")).getJSONArray("stops");
            for (int i = 0; i < stops.length(); i++) {
                JSONArray s = stops.getJSONArray(i);
                if (STOP_NUMBER.equals(s.getString(1))) stopId = s.getString(0);
            }
            if (stopId == null) throw new Exception("nie znaleziono przystanku " + STOP_NUMBER);
        }
        StringBuilder out = new StringBuilder("Autobus 500\nCieliczańska pos. 24\nStan na "
                + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "\n\n");

        JSONObject data = new JSONObject(get("/api/departures/" + stopId));
        JSONArray rows = data.optJSONArray("rows");
        JSONObject directions = data.optJSONObject("directions");
        int found = 0;
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String line = row.optString("line_name");
            if (!line.startsWith("500")) continue;
            found++;
            String direction = directions == null ? "" : directions.optString(row.optString("direction_id"));
            out.append(line).append("  ").append(row.optString("time")).append("  ").append(direction).append('\n');
            double diff = row.optDouble("time_diff");
            String status;
            if (row.optBoolean("canceled")) status = "ODWOŁANY";
            else if (!Double.isNaN(diff) && Math.round(diff) > 0) status = "opóźnienie " + Math.round(diff) + " min";
            else if (!Double.isNaN(diff) && Math.round(diff) < 0) status = "przed czasem " + -Math.round(diff) + " min";
            else if (row.optBoolean("is_estimated")) status = "punktualnie";
            else status = "według rozkładu (brak danych na żywo)";
            out.append(status).append("\n\n");
        }
        if (found == 0) out.append("Brak najbliższych odjazdów.\n\n");

        out.append("Rozkład na dziś:\n");
        try {
            String key = Base64.encodeToString("500".getBytes("UTF-8"), Base64.NO_WRAP);
            String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            JSONArray plan = new JSONObject(get("/api/timetable/" + stopId + "/"
                    + java.net.URLEncoder.encode(key, "UTF-8") + "?date=" + date)).optJSONArray("departures");
            Calendar now = Calendar.getInstance();
            int seconds = now.get(Calendar.HOUR_OF_DAY) * 3600 + now.get(Calendar.MINUTE) * 60;
            int shown = 0;
            for (int i = 0; plan != null && i < plan.length() && shown < 8; i++) {
                int t = plan.getJSONObject(i).optInt("departure", -1);
                if (t < seconds) continue;
                out.append(String.format(Locale.US, "%02d:%02d", (t / 3600) % 24, (t / 60) % 60)).append('\n');
                shown++;
            }
            if (shown == 0) out.append("Brak dalszych kursów.\n");
        } catch (Exception e) {
            out.append("Nie udało się pobrać rozkładu.\n");
        }
        out.append("\nDotknij, aby odświeżyć.");
        return out.toString();
    }
}
