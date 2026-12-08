package com.hongliang.glance;

import java.time.Instant;
import java.time.ZoneId;

final class WeatherTiming {
    static final long MINUTE = 60_000;
    static final long DAY = 90 * MINUTE, NIGHT = 120 * MINUTE;
    static long interval(long now, ZoneId zone) {
        int hour = Instant.ofEpochMilli(now).atZone(zone).getHour();
        return hour >= 7 && hour < 23 ? DAY : NIGHT;
    }
    static long lastAge(long now, long then) {
        return then > 0 && now >= then ? now - then : Long.MAX_VALUE;
    }
    static long delay(long now, long lastCycle, ZoneId zone) {
        return Math.max(0, interval(now, zone) - lastAge(now, lastCycle));
    }
}
