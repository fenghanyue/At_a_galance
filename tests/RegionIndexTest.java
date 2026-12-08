package com.hongliang.glance;

import java.io.FileInputStream;
import java.util.Objects;

public final class RegionIndexTest {
    private static int checks;
    private static void check(RegionIndex map, double lat, double lon, String code) {
        String[] r = map.find(lat, lon);
        String actual = r == null ? null : r[0];
        if (!Objects.equals(actual, code)) {
            throw new AssertionError(lat + "," + lon + ": expected " + code + ", got " + actual);
        }
        checks++;
    }
    public static void main(String[] args) throws Exception {
        try (FileInputStream in = new FileInputStream(args[0])) {
            RegionIndex map = RegionIndex.read(in);
            check(map, 39.9910, 116.3050, "110108"); // Beijing, Haidian
            check(map, 39.0290, 117.6960, "120116"); // Tianjin, Binhai
            check(map, 31.1920, 121.4360, "310104"); // Shanghai, Xuhui
            check(map, 31.2315, 121.5444, "310115"); // Shanghai, Pudong
            check(map, 29.5630, 106.5750, "500103"); // Chongqing, Yuzhong
            check(map, 31.9476, 108.6649, "500229"); // Chongqing, Chengkou county
            check(map, 31.2990, 120.5850, "320500"); // Suzhou
            check(map, 31.3864, 120.9805, "320500"); // Kunshan -> Suzhou
            check(map, 30.2740, 120.1550, "330100"); // Hangzhou
            check(map, 30.6570, 104.0660, "510100"); // Chengdu
            check(map, 22.5470, 114.0560, "440300"); // Shenzhen
            check(map, 30.3600, 113.4540, "429004"); // Xiantao, direct-administered city
            check(map, 19.5430, 110.7970, "469005"); // Wenchang, direct-administered city
            check(map, 44.3060, 86.0800, "659001"); // Shihezi
            check(map, 43.9400, 116.0870, "152500"); // Xilingol League
            check(map, 31.07, 123.1, null);
            check(map, 37.5665, 126.9780, null);
            check(map, Double.NaN, 121.4, null);
        }
        System.out.println(checks + " offline region checks passed");
    }
}
