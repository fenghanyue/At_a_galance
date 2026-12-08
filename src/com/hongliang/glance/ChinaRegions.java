package com.hongliang.glance;

import android.content.Context;
import java.io.IOException;
import java.io.InputStream;

final class ChinaRegions {
    private static RegionIndex index;

    static synchronized String[] find(Context context, double lat, double lon) {
        // Keep the existing Shanghai district boundaries as the first choice.
        String[] shanghai = Shanghai.find(context, lat, lon);
        if (shanghai != null) return shanghai;
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || lat < 0 || lat > 56 || lon < 70 || lon > 140)
            return null;
        try {
            if (index == null) {
                try (InputStream input = context.getAssets().open("china-weather-regions.bin")) {
                    index = RegionIndex.read(input);
                }
            }
            return index.find(lat, lon);
        } catch (IOException ignored) { return null; }
    }
}
