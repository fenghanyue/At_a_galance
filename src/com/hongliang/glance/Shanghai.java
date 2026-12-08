package com.hongliang.glance;

import android.content.Context;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;

final class Shanghai {
    private static JSONArray districts;
    static synchronized String[] find(Context c, double lat, double lon) {
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || lat < 30.6 || lat > 32.0
                || lon < 120.7 || lon > 122.5) return null;
        try {
            if (districts == null) {
                try (java.io.InputStream in = c.getAssets().open("shanghai-districts.json");
                        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    districts = new JSONArray(new String(out.toByteArray(), StandardCharsets.UTF_8));
                }
            }
            return find(districts, lat, lon);
        } catch (Exception ignored) { return null; }
    }
    static String[] find(JSONArray rows, double lat, double lon) throws Exception {
        for (int r = 0; r < rows.length(); r++) {
            org.json.JSONObject row = rows.getJSONObject(r);
            JSONArray polygons = row.getJSONArray("polygons");
            for (int p = 0; p < polygons.length(); p++) {
                JSONArray rings = polygons.getJSONArray(p);
                if (!contains(rings.getJSONArray(0), lat, lon)) continue;
                boolean hole = false;
                for (int h = 1; h < rings.length(); h++) {
                    if (contains(rings.getJSONArray(h), lat, lon)) { hole = true; break; }
                }
                if (!hole) return new String[]{row.getString("code"), row.getString("name")};
            }
        }
        return null;
    }
    private static boolean contains(JSONArray ring, double y, double x) throws Exception {
        boolean inside = false;
        for (int i = 0, j = ring.length() - 1; i < ring.length(); j = i++) {
            JSONArray a = ring.getJSONArray(i), b = ring.getJSONArray(j);
            double ay = a.getDouble(1), by = b.getDouble(1), ax = a.getDouble(0), bx = b.getDouble(0);
            if ((ay > y) != (by > y) && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside = !inside;
        }
        return inside;
    }
}
