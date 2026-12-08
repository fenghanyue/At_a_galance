package com.hongliang.glance;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ContentUris;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.widget.RemoteViews;
import android.text.TextPaint;
import android.text.TextUtils;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GlanceWidget extends AppWidgetProvider {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static final String REFRESH = "com.hongliang.glance.REFRESH";
    static int[] ids(Context c) { return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, GlanceWidget.class)); }
    static void render(Context c) { render(c, ids(c)); }
    static boolean calendarAllowed(Context c) {
        return Weather.prefs(c).getBoolean("showCalendar", false) &&
            c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    private static final class Event {
        String title;
        long begin, end;
    }
    private static Event event(Context c, long now, long horizon, int lead, int keep) {
        if (!calendarAllowed(c)) return null;
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, now);
        ContentUris.appendId(b, horizon);
        String[] cols = {"title", "begin", "end"};
        String sel = "allDay=0 AND visible=1 AND (eventStatus IS NULL OR eventStatus!=2) AND (selfAttendeeStatus IS NULL OR selfAttendeeStatus!=2)";
        try (Cursor cur = c.getContentResolver().query(b.build(), cols, sel, null, "begin ASC")) {
            while (cur != null && cur.moveToNext()) {
                long begin = cur.getLong(1), end = cur.getLong(2);
                if (Display.nextEventEdge(now, begin, end, lead, keep) == Long.MAX_VALUE) continue;
                Event e = new Event(); e.title = cur.getString(0); e.begin = begin; e.end = end;
                return e;
            }
        } catch (RuntimeException ignored) {}
        return null;
    }
    private static PendingIntent timer(Context c) {
        return PendingIntent.getBroadcast(c, 1, new Intent(c, GlanceWidget.class).setAction(REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static PendingIntent appShortcut(Context c, int requestCode, String packageName) {
        Intent target = c.getPackageManager().getLaunchIntentForPackage(packageName);
        if (target == null) target = new Intent(c, SettingsActivity.class);
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, requestCode, target,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static synchronized void render(Context c, int[] widgets) {
        if (widgets.length == 0) return;
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        SharedPreferences p = Weather.prefs(c);
        int lead = p.getInt(Display.EVENT_LEAD_KEY, Display.DEFAULT_EVENT_LEAD);
        int keep = p.getInt(Display.EVENT_KEEP_KEY, Display.KEEP_UNTIL_END);
        long midnight = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
            .atStartOfDay(zone).toInstant().toEpochMilli();
        // Include meetings just after midnight whose display window starts today.
        Event e = event(c, now, Display.eventQueryEnd(midnight, lead), lead, keep);
        boolean showEvent = e != null && Display.showEvent(now, e.begin, e.end, lead, keep);
        boolean english = p.getBoolean(Display.ENGLISH_KEY, false);
        String title = Display.date(now, zone, english);
        long age = now - p.getLong("weatherAt", 0);
        String weather = age >= 0 && age <= Weather.MAX_AGE ? p.getString("weather", "") : "";
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        PendingIntent openCalendar = appShortcut(c, 10, "com.coloros.calendar");
        PendingIntent openWeather = appShortcut(c, 11, "com.coloros.weather2");
        // Layout variants preserve the native TextView shadow in the launcher's process.
        int shadow = TextShadow.clamp(p.getInt(TextShadow.KEY, TextShadow.DEFAULT_STEP));
        int preferred = Display.clampSize(p.getInt(Display.SIZE_KEY, Display.TEXT_SIZE));
        int weight = Display.clampWeight(p.getInt(Display.WEIGHT_KEY, Display.DEFAULT_WEIGHT));
        int layout = c.getResources().getIdentifier(Display.layoutName(shadow, weight), "layout", c.getPackageName());
        if (layout == 0) layout = R.layout.glance;
        android.graphics.Bitmap icon = null;
        for (int id : widgets) {
            RemoteViews views = new RemoteViews(c.getPackageName(), layout);
            views.setOnClickPendingIntent(R.id.title, openCalendar);
            views.setOnClickPendingIntent(R.id.weather_group, openWeather);
            int width = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            if (showEvent) {
                String fallback = english ? "Calendar event" : "日历日程";
                String time = Display.eventTime(now, e.begin, zone, english);
                float size = dateSize(c, time, "", width, preferred, weight);
                views.setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_SP, size);
                views.setTextViewText(R.id.title, eventLine(c, e.title, fallback, time, width, size, weight));
                views.setViewVisibility(R.id.weather_group, View.GONE);
            } else {
                float size = dateSize(c, title, weather, width, preferred, weight);
                views.setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_SP, size);
                views.setTextViewTextSize(R.id.subtitle, TypedValue.COMPLEX_UNIT_SP, size);
                views.setTextViewText(R.id.title, title);
                views.setViewVisibility(R.id.weather_group, weather.isEmpty() ? View.GONE : View.VISIBLE);
                if (!weather.isEmpty()) {
                    String condition = p.getString("weatherCondition", "");
                    if (icon == null) icon = WeatherIconShadow.render(c, weatherIcon(condition), shadow);
                    views.setImageViewBitmap(R.id.weather_icon, icon);
                    views.setContentDescription(R.id.weather_group, english ? "Weather, " + weather
                        : (condition.isEmpty() ? "天气" : condition) + "，" + weather);
                    views.setTextViewText(R.id.subtitle, weather);
                }
            }
            manager.updateAppWidget(id, views);
        }
        long due = midnight;
        if (e != null) {
            long edge = Display.nextEventEdge(now, e.begin, e.end, lead, keep);
            if (edge > now) due = Math.min(due, edge);
        }
        AlarmManager alarm = c.getSystemService(AlarmManager.class);
        if (alarm != null) alarm.set(AlarmManager.RTC, due, timer(c));
    }
    static Typeface widgetTypeface(int weight) {
        Typeface base = Typeface.create(Display.legacyFontFamily(weight), Typeface.NORMAL);
        if (android.os.Build.VERSION.SDK_INT >= 28) return Typeface.create(base, weight, false);
        return Display.legacyBold(weight) ? Typeface.create(base, Typeface.BOLD) : base;
    }

    private static float pixels(Context c, float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, c.getResources().getDisplayMetrics());
    }

    static float dateSize(Context c, String title, String weather, float widthDp, int preferred, int weight) {
        TextPaint paint = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(widgetTypeface(weight));
        float width = widthDp > 0 ? widthDp : 220;
        int reservedDp = Display.HORIZONTAL_PADDING + (weather.isEmpty() ? 0 : Display.WEATHER_SPACE);
        float available = (width - reservedDp - 4) * c.getResources().getDisplayMetrics().density;
        return Display.fitSize(preferred, available, sp -> {
            paint.setTextSize(pixels(c, (float) sp));
            return paint.measureText(title) + paint.measureText(weather);
        });
    }

    private static String eventLine(Context c, String title, String fallback, String time, int widthDp, float size, int weight) {
        title = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (title.isEmpty()) title = fallback;
        TextPaint paint = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(widgetTypeface(weight));
        paint.setTextSize(pixels(c, size));
        String tail = "  ·  " + time;
        int layoutWidth = widthDp > 0 ? widthDp : 220;
        float available = Math.max(0, (layoutWidth - Display.HORIZONTAL_PADDING - 4)
            * c.getResources().getDisplayMetrics().density - paint.measureText(tail));
        String prefix = TextUtils.ellipsize(title, paint, available, TextUtils.TruncateAt.END).toString();
        return prefix.isEmpty() ? time : prefix + tail;
    }

    static int weatherIcon(String condition) {
        if ("晴".equals(condition)) return R.drawable.weather_sun;
        if ("多云".equals(condition)) return R.drawable.weather_partly;
        if (condition.contains("雷")) return R.drawable.weather_storm;
        if (condition.contains("雪")) return R.drawable.weather_snow;
        if (condition.contains("雨")) return R.drawable.weather_rain;
        return R.drawable.weather_cloud;
    }

    @Override public void onReceive(Context c, Intent i) {
        String action = i.getAction();
        if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(action) || REFRESH.equals(action)
                || AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            final PendingResult pending = goAsync();
            final Context app = c.getApplicationContext();
            new Thread(() -> {
                try {
                    render(app);
                    WeatherJob.ensure(app, Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action));
                } catch (Exception ignored) {
                } finally { pending.finish(); }
            }, "glance-refresh").start();
        } else super.onReceive(c, i);
    }
    @Override public void onDisabled(Context c) {
        WeatherJob.cancel(c);
        AlarmManager alarm = c.getSystemService(AlarmManager.class);
        if (alarm != null) alarm.cancel(timer(c));
    }
}
