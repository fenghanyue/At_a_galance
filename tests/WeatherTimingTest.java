package com.hongliang.glance;
import java.time.*;
final class WeatherTimingTest {
    static long at(int h, int m) { return LocalDateTime.of(2026,12,2,h,m).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli(); }
    static void equal(long actual,long expected) { if(actual != expected) throw new AssertionError(actual + " != " + expected); }
    public static void main(String[] args) {
        ZoneId zone=ZoneId.of("Asia/Shanghai");
        equal(WeatherTiming.interval(at(6,59),zone),120*60000L);
        equal(WeatherTiming.interval(at(7,0),zone),90*60000L);
        equal(WeatherTiming.interval(at(22,59),zone),90*60000L);
        equal(WeatherTiming.interval(at(23,0),zone),120*60000L);
        equal(WeatherTiming.delay(at(11,5),at(11,0),zone),85*60000L);
        equal(WeatherTiming.delay(at(3,15),at(3,0),zone),105*60000L);
        equal(WeatherTiming.delay(at(11,0),at(9,30),zone),0);
        equal(WeatherTiming.delay(at(11,0),0,zone),0);
        equal(WeatherTiming.delay(at(11,0),at(13,0),zone),0);
        System.out.println("9 weather cadence assertions passed");
    }
}
