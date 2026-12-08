package com.hongliang.glance;

import android.content.Context;
import android.content.SharedPreferences;
import java.net.URL;
import java.net.URLEncoder;
import java.net.HttpURLConnection;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import java.util.Locale;

final class Weather {
    static final long MAX_AGE = 8 * 60 * WeatherTiming.MINUTE;
    private static final long MANUAL_DEBOUNCE = 2 * WeatherTiming.MINUTE;
    private static final long RETRY_DELAY = 30 * WeatherTiming.MINUTE;
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("glance", Context.MODE_PRIVATE); }

    static synchronized void migrate(Context c) {
        SharedPreferences p = prefs(c);
        String legacy = p.getString("location", "");
        if (legacy.isEmpty()) return;
        if (!p.contains("place")) {
            String city = p.getString("city", "");
            if (p.getBoolean("followLocation", false)) {
                try {
                    String[] parts = legacy.split(",");
                    String[] district = ChinaRegions.find(c, Double.parseDouble(parts[0]), Double.parseDouble(parts[1]));
                    if (district != null) select(c, "a:" + district[0], district[1], true);
                } catch (RuntimeException ignored) {}
            } else if (!city.isEmpty() && !"当前位置".equals(city)) {
                select(c, "c:" + city, city, false);
            }
        }
        p.edit().remove("location").remove("weatherCode").apply();
    }

    static synchronized boolean select(Context c, String place, String name, boolean follow) {
        SharedPreferences p = prefs(c);
        boolean changed = !place.equals(p.getString("place", ""));
        SharedPreferences.Editor e = p.edit().putString("place", place).putString("city", name).putBoolean("followLocation", follow);
        if (!follow) e.putBoolean("followInBackground", false);
        if (changed) e.remove("weather").remove("weatherAt").remove("weatherCondition")
            .remove("reportTime").remove("lastAttempt").remove("weatherIssue");
        e.apply();
        return changed;
    }

    static long nextDelay(Context c, long now) {
        SharedPreferences p = prefs(c);
        if (p.getString("place", "").isEmpty()) {
            return p.getBoolean("followLocation", false) && p.getBoolean("followInBackground", false)
                && DevicePosition.backgroundAllowed(c) ? WeatherTiming.delay(now, p.getLong("lastCycle", 0), java.time.ZoneId.systemDefault()) : -1;
        }
        long wait = WeatherTiming.delay(now, p.getLong("lastCycle", 0), java.time.ZoneId.systemDefault());
        return Math.max(wait, backoffDelay(p, now));
    }

    private static long backoffDelay(SharedPreferences p, long now) {
        long until = p.getLong("backoffUntil", 0);
        return until > now && until - now <= 24 * 60 * WeatherTiming.MINUTE ? until - now : 0;
    }

    static boolean refresh(Context c, boolean force) throws Exception {
        SharedPreferences p = prefs(c);
        String place = p.getString("place", "");
        if (place.length() < 3) return false;
        long now = System.currentTimeMillis();
        if (backoffDelay(p, now) > 0) throw new IOException("天气服务已限流，稍后会自动再试。");
        long attemptAge = WeatherTiming.lastAge(now, p.getLong("lastAttempt", 0));
        boolean retry = p.getLong("weatherAt", 0) < p.getLong("lastAttempt", 0);
        if (attemptAge < (force ? MANUAL_DEBOUNCE : retry ? RETRY_DELAY : MANUAL_DEBOUNCE)) return false;
        boolean byCode = place.startsWith("a:");
        String value = place.substring(2);
        String query = byCode ? "adcode=" : "city=";
        p.edit().putLong("lastAttempt", now).apply();
        try {
            JSONObject current = get("https://uapis.cn/api/v1/misc/weather?" + query + URLEncoder.encode(value, "UTF-8"), p);
            if (byCode && !value.equals(current.optString("adcode"))) throw new IOException("天气接口返回的地区与所选地区不一致。");
            double temp = current.getDouble("temperature");
            String condition = current.optString("weather", "").trim();
            if (!Double.isFinite(temp) || temp < -100 || temp > 80 || condition.isEmpty())
                throw new IOException("天气数据不完整，稍后会自动再试。");
            String resolvedName = byCode ? "" : current.optString("district", "").trim();
            if (resolvedName.isEmpty() && !byCode) resolvedName = current.optString("city", "").trim();
            synchronized (Weather.class) {
                if (!place.equals(p.getString("place", ""))) return false;
                SharedPreferences.Editor e = p.edit()
                    .putString("weather", String.format(Locale.ROOT, "%d°C", Math.round(temp)))
                    .putString("weatherCondition", condition).putLong("weatherAt", System.currentTimeMillis())
                    .putString("reportTime", current.optString("report_time", "")).remove("weatherIssue");
                if (!resolvedName.isEmpty()) e.putString("city", resolvedName);
                e.apply();
            }
            return true;
        } catch (Exception ex) {
            String message = ex instanceof IOException && ex.getMessage() != null && ex.getMessage().endsWith("。")
                ? ex.getMessage() : "天气服务暂时连不上，稍后会自动再试。";
            if (place.equals(p.getString("place", ""))) p.edit().putString("weatherIssue", message).apply();
            throw new IOException(message, ex);
        }
    }

    private static JSONObject get(String url, SharedPreferences p) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(4000); conn.setReadTimeout(4000);
        conn.setInstanceFollowRedirects(false);
        try {
            int status = conn.getResponseCode();
            if (status == 429) {
                p.edit().putLong("backoffUntil", System.currentTimeMillis() + 6 * 60 * WeatherTiming.MINUTE).apply();
                throw new IOException("天气服务已限流，稍后会自动再试。");
            }
            if (status == 400 || status == 404) throw new IOException("没找到这个城市或区，可以试试完整名称。");
            if (status != 200) throw new IOException("天气服务暂时连不上，稍后会自动再试。");
            try (InputStream in = conn.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[2048]; int n;
                while ((n = in.read(buf)) != -1) {
                    if (out.size() + n > 64 * 1024) throw new IOException("天气数据不完整，稍后会自动再试。");
                    out.write(buf, 0, n);
                }
                return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally { conn.disconnect(); }
    }
}
