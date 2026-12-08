package com.hongliang.glance;

final class TextShadowTest {
    static void check(boolean result) { if (!result) throw new AssertionError(); }
    public static void main(String[] args) {
        check(TextShadow.color(0) == 0 && TextShadow.color(-7) == 0);
        check(TextShadow.color(TextShadow.DEFAULT_STEP) == 0x99000000);
        check(TextShadow.percent(TextShadow.DEFAULT_STEP) == 60);
        check(TextShadow.color(20) == 0xff000000 && TextShadow.color(100) == 0xff000000);
        for (int i = 1; i <= TextShadow.MAX_STEP; i++)
            check((TextShadow.color(i) >>> 24) > (TextShadow.color(i-1) >>> 24));
        System.out.println("Native text shadow default (60%), off, and increasing strength verified");
    }
}
