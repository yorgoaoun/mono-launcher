package com.mono.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Weather for a city you type (no phone location), from the free Open-Meteo service. */
class Weather {
    interface Done { void run(boolean ok); }

    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean busy;

    Weather(SharedPreferences p) { prefs = p; }

    String city() { return prefs.getString("city", ""); }
    int code() { return prefs.getInt("code", -1); }
    boolean day() { return prefs.getBoolean("day", true); }
    String temperature() { return prefs.getString("temp", "–"); }

    String condition() {
        int c = code();
        if (c < 0) return "";
        if (c == 0) return "Clear";
        if (c <= 2) return "Partly cloudy";
        if (c == 3) return "Cloudy";
        if (c <= 48) return "Fog";
        if (c <= 67 || (c >= 80 && c <= 82)) return "Rain";
        if (c <= 86) return "Snow";
        return "Storm";
    }

    void setCity(String name, Done done) {
        new Thread(() -> {
            try {
                JSONObject place = get("https://geocoding-api.open-meteo.com/v1/search?count=1&name="
                        + URLEncoder.encode(name, "UTF-8")).getJSONArray("results").getJSONObject(0);
                prefs.edit().putString("city", place.getString("name"))
                        .putString("lat", String.valueOf(place.getDouble("latitude")))
                        .putString("lon", String.valueOf(place.getDouble("longitude")))
                        .putInt("code", -1).putString("temp", "–").putLong("at", 0).apply();
                fetch();
                main.post(() -> done.run(true));
            } catch (Exception e) {
                main.post(() -> done.run(false));
            }
        }).start();
    }

    void refresh(Done done) {
        if (city().isEmpty() || busy) return;
        if (System.currentTimeMillis() - prefs.getLong("at", 0) < 30 * 60 * 1000) return;
        busy = true;
        new Thread(() -> {
            boolean ok = true;
            try {
                fetch();
            } catch (Exception e) {
                ok = false; // offline: the last reading stays
            }
            final boolean result = ok;
            main.post(() -> {
                busy = false;
                done.run(result);
            });
        }).start();
    }

    private void fetch() throws Exception {
        JSONObject now = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code,is_day"
                + "&latitude=" + prefs.getString("lat", "") + "&longitude=" + prefs.getString("lon", ""))
                .getJSONObject("current");
        prefs.edit().putString("temp", Math.round(now.getDouble("temperature_2m")) + "°")
                .putInt("code", now.getInt("weather_code"))
                .putBoolean("day", now.getInt("is_day") == 1)
                .putLong("at", System.currentTimeMillis()).apply();
    }

    private static JSONObject get(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return new JSONObject(out.toString("UTF-8"));
        } finally {
            c.disconnect();
        }
    }

    /** Thin white sun, moon, cloud or rain drawing. */
    static class Icon extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int code = -1;
        private boolean day = true;

        Icon(Context c) {
            super(c);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xFFFFFFFF);
        }

        void set(int weatherCode, boolean isDay) {
            code = weatherCode;
            day = isDay;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float s = Math.min(getWidth(), getHeight()) / 24f;
            canvas.scale(s, s);
            paint.setStrokeWidth(1.4f);
            if (code < 0 || code <= 1) {
                if (day) {
                    canvas.drawCircle(12, 12, 4.5f, paint);
                    for (int i = 0; i < 8; i++) {
                        canvas.drawLine(12, 2.5f, 12, 4.5f, paint);
                        canvas.rotate(45, 12, 12);
                    }
                } else {
                    canvas.drawArc(4, 4, 20, 20, 40, 260, false, paint);
                    canvas.drawArc(10, 2, 24, 16, 80, 120, false, paint);
                }
                return;
            }
            canvas.drawArc(3, 9, 11, 17, 90, 180, false, paint);
            canvas.drawArc(6, 4, 17, 15, 180, 165, false, paint);
            canvas.drawArc(13, 8, 22, 17, 270, 180, false, paint);
            canvas.drawLine(7, 17, 17.5f, 17, paint);
            if (code >= 51) {
                for (int x = 8; x <= 16; x += 4) canvas.drawLine(x, 19.5f, x - 1, 22, paint);
            }
        }
    }
}
