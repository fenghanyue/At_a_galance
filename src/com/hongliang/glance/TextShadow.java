package com.hongliang.glance;

final class TextShadow {
    static final String KEY = "widgetTextShadowStep";
    static final int MAX_STEP = 20, DEFAULT_STEP = 12;
    private TextShadow() {}
    static int clamp(int step) { return Math.min(MAX_STEP, Math.max(0, step)); }
    static int percent(int step) { return clamp(step) * 5; }
    static int color(int step) { return ((clamp(step) * 255 + MAX_STEP / 2) / MAX_STEP) << 24; }
}
