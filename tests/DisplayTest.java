package com.hongliang.glance;

import java.time.Instant;
import java.time.ZoneId;

public class DisplayTest {
    static void eq(Object a, Object b) {
        if (!a.equals(b)) throw new AssertionError(a + " != " + b);
    }
    public static void main(String[] args) {
        long now = Instant.parse("2026-12-02T00:00:00Z").toEpochMilli();
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        eq(Display.date(now, zone), "12月2日，周三");
        eq(Display.date(now, ZoneId.of("America/Los_Angeles")), "12月1日，周二");
        eq(Display.eventTime(now, now + 30 * 60000L, zone), "08:30 开始");
        eq(Display.eventTime(now, now - 1, zone), "进行中");
        long minute = 60_000L;
        eq(Display.DEFAULT_EVENT_LEAD, 60);
        eq(Display.clampEventLead(-5), 0);
        eq(Display.clampEventLead(300), 240);
        for (int lead : new int[] {0, 15, 60, 120, 240}) {
            long begin = now + lead * minute;
            long end = begin + 45 * minute;
            eq(Display.showEvent(now - 1, begin, end, lead, Display.KEEP_UNTIL_END), false);
            eq(Display.showEvent(now, begin, end, lead, Display.KEEP_UNTIL_END), true);
            eq(Display.nextEventEdge(now - 1, begin, end, lead, Display.KEEP_UNTIL_END), now);
            eq(Display.nextEventEdge(now, begin, end, lead, Display.KEEP_UNTIL_END), lead == 0 ? end : begin);
            eq(Display.nextEventEdge(begin, begin, end, lead, Display.KEEP_UNTIL_END), end);
            eq(Display.showEvent(end - 1, begin, end, lead, Display.KEEP_UNTIL_END), true);
            eq(Display.showEvent(end, begin, end, lead, Display.KEEP_UNTIL_END), false);
        }
        long begin = now + 10 * minute, end = begin + 60 * minute;
        eq(Display.showEvent(begin - 1, begin, end, 10, 0), true);
        eq(Display.showEvent(begin, begin, end, 10, 0), false);
        eq(Display.nextEventEdge(begin - 1, begin, end, 10, 0), begin);
        eq(Display.nextEventEdge(begin - 1, begin, end, 0, 0), Long.MAX_VALUE);
        eq(Display.nextEventEdge(begin, begin, end, 10, 0), Long.MAX_VALUE);
        eq(Display.nextEventEdge(begin, begin, end, 10, 10), begin + 10 * minute);
        eq(Display.showEvent(begin + 10 * minute - 1, begin, end, 10, 10), true);
        eq(Display.showEvent(begin + 10 * minute, begin, end, 10, 10), false);
        eq(Display.nextEventEdge(begin + 10 * minute, begin, end, 10, 10), Long.MAX_VALUE);
        eq(Display.nextEventEdge(begin, begin, end, 10, 240), end);
        eq(Display.clampEventKeep(-1), 0);
        eq(Display.clampEventKeep(300), Display.KEEP_UNTIL_END);
        // A meeting starting after midnight can enter a long display window today.
        long midnight = now + 16 * 60 * minute;
        eq(Display.eventQueryEnd(midnight, 240), midnight + 240 * minute + 1);
        eq(Display.eventQueryEnd(midnight, 0), midnight + 1);
        // Moving the setting before the event can hide or reveal it immediately.
        eq(Display.showEvent(now, now + 30 * minute, now + 90 * minute, 15, Display.KEEP_UNTIL_END), false);
        eq(Display.showEvent(now, now + 30 * minute, now + 90 * minute, 60, Display.KEEP_UNTIL_END), true);
        eq(Display.nextEventEdge(now, now + 30 * minute, now + 90 * minute, 15, Display.KEEP_UNTIL_END), now + 15 * minute);
        eq(Display.date(now, zone, true), "Wednesday, 2 Dec");
        eq(Display.date(now, ZoneId.of("America/Los_Angeles"), true), "Tuesday, 1 Dec");
        eq(Display.date(now, zone, false), "12月2日，周三");
        eq(Display.eventTime(now, now + 30 * 60000L, zone, true), "Starts 08:30");
        eq(Display.eventTime(now, now - 1, zone, true), "In progress");
        eq(Display.fitSize(22, 300, sp -> sp * 12), 22f);
        eq(Display.fitSize(22, 190, sp -> sp * 12), 15.75f);
        eq(Display.fitSize(22, 0, sp -> 0), 22f);
        eq(Display.fitSize(30, 206, sp -> sp * sp * .5), 20.25f);
        eq(Display.fitSize(12, 0, sp -> sp * 9), 1f);
        eq(Display.clampSize(5), 12);
        eq(Display.clampSize(38), 30);
        eq(Display.clampWeight(700), 700);
        eq(Display.clampWeight(650), 700);
        eq(Display.clampWeight(75), 300);
        eq(Display.clampWeight(999), 900);
        eq(Display.layoutName(12, 700), "glance");
        eq(Display.layoutName(0, 700), "glance_style_0_700");
        eq(Display.layoutName(12, 500), "glance_style_12_500");
        eq(Display.layoutName(20, 900), "glance_style_20_900");
        System.out.println("79 display assertions passed");
    }
}
