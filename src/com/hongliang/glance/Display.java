package com.hongliang.glance;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class Display {
    static final String EVENT_LEAD_KEY = "eventLeadMinutes";
    static final int DEFAULT_EVENT_LEAD = 60;
    static final int MAX_EVENT_LEAD = 240;
    static final String EVENT_KEEP_KEY = "eventKeepMinutes";
    static final int MAX_EVENT_KEEP = 240;
    static final int KEEP_UNTIL_END = MAX_EVENT_KEEP + 1;

    static int clampEventKeep(int minutes) { return Math.max(0, Math.min(minutes, KEEP_UNTIL_END)); }
    static long eventDisplayEnd(long begin, long end, int keep) {
        int minutes = clampEventKeep(keep);
        return minutes == KEEP_UNTIL_END ? end : Math.min(end, begin + minutes * 60_000L);
    }

    static int clampEventLead(int minutes) { return Math.max(0, Math.min(minutes, MAX_EVENT_LEAD)); }
    static long eventLeadMillis(int minutes) { return clampEventLead(minutes) * 60_000L; }
    static long eventQueryEnd(long midnight, int minutes) { return midnight + eventLeadMillis(minutes) + 1; }
    static final String ENGLISH_KEY = "widgetTextEnglish";
    static final int TEXT_SIZE = 22;
    static final int MIN_SIZE = 12, MAX_SIZE = 30;
    static final int MIN_WEIGHT = 300, MAX_WEIGHT = 900, WEIGHT_STEP = 100, DEFAULT_WEIGHT = 700;
    static final String SIZE_KEY = "widgetTextSizeSp", WEIGHT_KEY = "widgetTextWeight";

    static int clampSize(int s) { return Math.max(MIN_SIZE, Math.min(s, MAX_SIZE)); }
    static int clampWeight(int w) {
        int n = Math.max(MIN_WEIGHT, Math.min(w, MAX_WEIGHT));
        return ((n + WEIGHT_STEP / 2) / WEIGHT_STEP) * WEIGHT_STEP;
    }
    static String legacyFontFamily(int w) {
        if (w == 300) return "sans-serif-light";
        if (w == 500) return "sans-serif-medium";
        if (w >= 800) return "sans-serif-black";
        return "sans-serif";
    }
    static boolean legacyBold(int w) { return w == 600 || w == 700; }
    static String layoutName(int shadowStep, int weight) {
        return shadowStep == 12 && weight == DEFAULT_WEIGHT ? "glance"
            : "glance_style_" + shadowStep + "_" + weight;
    }
    static final int HORIZONTAL_PADDING = 28;
    static final int WEATHER_SPACE = 35; // 23dp icon + 8dp and 4dp margins.
    private static final DateTimeFormatter CHINESE = DateTimeFormatter.ofPattern("M月d日，EEE", Locale.SIMPLIFIED_CHINESE);
    private static final DateTimeFormatter ENGLISH = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.UK);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    static boolean showEvent(long now, long begin, long end, int lead, int keep) {
        return begin <= now + eventLeadMillis(lead) && eventDisplayEnd(begin, end, keep) > now;
    }
    static long nextEventEdge(long now, long begin, long end, int lead, int keep) {
        long stop = eventDisplayEnd(begin, end, keep);
        long start = begin - eventLeadMillis(lead);
        if (stop <= now || stop <= start) return Long.MAX_VALUE;
        if (now < start) return start;
        return now < begin ? begin : stop;
    }
    static String date(long t, ZoneId zone) { return date(t, zone, false); }
    static String date(long t, ZoneId zone, boolean english) {
        String formatted = (english ? ENGLISH : CHINESE).format(Instant.ofEpochMilli(t).atZone(zone));
        return english ? formatted : formatted.replace("星期", "周");
    }
    static String eventTime(long now, long begins, ZoneId zone) { return eventTime(now, begins, zone, false); }
    static String eventTime(long now, long begins, ZoneId zone, boolean english) {
        if (begins <= now) return english ? "In progress" : "进行中";
        String time = TIME.format(Instant.ofEpochMilli(begins).atZone(zone));
        return english ? "Starts " + time : time + " 开始";
    }
    static float fitSize(int preferred, float availableForText, java.util.function.DoubleUnaryOperator measure) {
        if (measure.applyAsDouble(preferred) <= availableForText) return preferred;
        int low = 4, high = preferred * 4 - 1; // Search in quarter-sp steps, never exceed the preference.
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (measure.applyAsDouble(middle / 4d) <= availableForText) low = middle;
            else high = middle - 1;
        }
        return low / 4f;
    }
}
