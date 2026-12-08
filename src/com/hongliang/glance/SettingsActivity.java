package com.hongliang.glance;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.SystemClock;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class SettingsActivity extends Activity {
    private TextView status, city, diagnostics;
    private Button calendar, background;
    private CancellationSignal locationRequest;
    private long lastLocationAttempt;

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView line(LinearLayout root, String label, int size, int top) {
        TextView t = new TextView(this); t.setText(label); t.setTextSize(size);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top); root.addView(t, lp);
        return t;
    }
    private Button button(LinearLayout root, String text, Runnable run) {
        Button b = new Button(this); b.setText(text); root.addView(b); b.setOnClickListener(v -> run.run()); return b;
    }
    private android.widget.SeekBar styleSlider(LinearLayout root, String label, int max, int initial) {
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(max);
        bar.setProgress(initial);
        bar.setContentDescription(label);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        return bar;
    }
    private void bindStyleSlider(android.widget.SeekBar bar, Runnable preview, Runnable save) {
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;
            @Override public void onStartTrackingTouch(android.widget.SeekBar slider) { dragging = true; }
            @Override public void onProgressChanged(android.widget.SeekBar slider, int val, boolean fromUser) {
                preview.run();
                if (fromUser && !dragging) save.run();
            }
            @Override public void onStopTrackingTouch(android.widget.SeekBar slider) {
                dragging = false;
                save.run();
            }
        });
    }
    private void addStyleSettings(LinearLayout root) {
        android.content.SharedPreferences prefs = Weather.prefs(this);
        TextView hint = line(root, "拖动滑块实时预览。空间不足时自动缩小，保持单行。", 13, 16);
        hint.setTextColor(0xff555b63);
        View preview = getLayoutInflater().inflate(R.layout.glance, root, false);
        LinearLayout.LayoutParams frame = new LinearLayout.LayoutParams(-1, dp(58));
        frame.topMargin = dp(8);
        root.addView(preview, frame);
        android.graphics.drawable.GradientDrawable wallpaper = new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            new int[]{0xffdbe7ed, 0xfffff7e7, 0xffcbdde1});
        wallpaper.setCornerRadius(dp(10));
        preview.setBackground(wallpaper);
        preview.setClipToOutline(true);
        TextView previewTitle = preview.findViewById(R.id.title);
        preview.findViewById(R.id.weather_group).setVisibility(View.VISIBLE);
        TextView temp = preview.findViewById(R.id.subtitle);
        temp.setText("23°C");
        android.widget.ImageView previewIcon = preview.findViewById(R.id.weather_icon);
        String previewCondition = prefs.getString("weatherCondition", "");
        int previewIconRes = GlanceWidget.weatherIcon(previewCondition.isEmpty() ? "多云" : previewCondition);
        int[] renderedShadow = {-1};
        temp.setVisibility(View.VISIBLE);
        android.widget.Switch language = new android.widget.Switch(this);
        language.setText("桌面控件使用英文");
        language.setChecked(prefs.getBoolean(Display.ENGLISH_KEY, false));
        root.addView(language, new LinearLayout.LayoutParams(-1, -2));

        TextView sizeLabel = line(root, "", 16, 8);
        android.widget.SeekBar sizeSlider = styleSlider(root, "字号", Display.MAX_SIZE - Display.MIN_SIZE,
            Display.clampSize(prefs.getInt(Display.SIZE_KEY, Display.TEXT_SIZE)) - Display.MIN_SIZE);
        TextView weightLabel = line(root, "", 16, 6);
        android.widget.SeekBar weightSlider = styleSlider(root, "字重",
            (Display.MAX_WEIGHT - Display.MIN_WEIGHT) / Display.WEIGHT_STEP,
            (Display.clampWeight(prefs.getInt(Display.WEIGHT_KEY, Display.DEFAULT_WEIGHT))
                - Display.MIN_WEIGHT) / Display.WEIGHT_STEP);
        TextView shadowLabel = line(root, "", 16, 6);
        android.widget.SeekBar shadowSlider = styleSlider(root, "阴影强度", TextShadow.MAX_STEP,
            TextShadow.clamp(prefs.getInt(TextShadow.KEY, TextShadow.DEFAULT_STEP)));

        java.util.function.IntSupplier pickedSize = () -> Display.MIN_SIZE + sizeSlider.getProgress();
        java.util.function.IntSupplier pickedWeight = () -> Display.MIN_WEIGHT + weightSlider.getProgress() * Display.WEIGHT_STEP;
        Runnable refreshPreview = () -> {
            int preferred = pickedSize.getAsInt();
            int weight = pickedWeight.getAsInt();
            int shadow = shadowSlider.getProgress();
            sizeLabel.setText("字号：" + preferred + " sp");
            weightLabel.setText("字重：" + weight + (weight == 400 ? "（常规）" : (weight == 700 ? "（粗体）" : "")));
            shadowLabel.setText("阴影强度：" + TextShadow.percent(shadow) + "%");
            String date = Display.date(System.currentTimeMillis(), java.time.ZoneId.systemDefault(), language.isChecked());
            previewTitle.setText(date);
            android.graphics.Typeface typeface = GlanceWidget.widgetTypeface(weight);
            previewTitle.setTypeface(typeface);
            temp.setTypeface(typeface);
            float widthDp = preview.getWidth() / getResources().getDisplayMetrics().density;
            float size = GlanceWidget.dateSize(this, date, temp.getText().toString(), widthDp, preferred, weight);
            previewTitle.setTextSize(size);
            temp.setTextSize(size);
            int color = TextShadow.color(shadow);
            previewTitle.setShadowLayer(2f, 0f, 1f, color);
            temp.setShadowLayer(2f, 0f, 1f, color);
            if (renderedShadow[0] != shadow) {
                previewIcon.setImageBitmap(WeatherIconShadow.render(this, previewIconRes, shadow));
                renderedShadow[0] = shadow;
            }
        };
        Runnable updateWidget = () -> GlanceWidget.IO.execute(() -> GlanceWidget.render(getApplicationContext()));
        preview.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) refreshPreview.run();
        });
        refreshPreview.run();
        language.setOnCheckedChangeListener((v, checked) -> {
            prefs.edit().putBoolean(Display.ENGLISH_KEY, checked).apply();
            refreshPreview.run();
            updateWidget.run();
        });
        bindStyleSlider(sizeSlider, refreshPreview, () -> {
            prefs.edit().putInt(Display.SIZE_KEY, pickedSize.getAsInt()).apply();
            updateWidget.run();
        });
        bindStyleSlider(weightSlider, refreshPreview, () -> {
            prefs.edit().putInt(Display.WEIGHT_KEY, pickedWeight.getAsInt()).apply();
            updateWidget.run();
        });
        bindStyleSlider(shadowSlider, refreshPreview, () -> {
            prefs.edit().putInt(TextShadow.KEY, shadowSlider.getProgress()).apply();
            updateWidget.run();
        });
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Weather.migrate(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(24), dp(22), dp(24)); scroll.addView(root);
        setContentView(scroll);
        // Respect status/navigation bar insets on Android 15's edge-to-edge layout.
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()); return insets;
        });
        line(root, "桌面一览", 30, 0);
        line(root, "平时显示日期和天气。临近开始或正在进行的日程会优先显示。", 16, 9);
        button(root, "添加到桌面", this::pin);
        addStyleSettings(root);
        addCalendarSettings(root);
        city = line(root, "", 16, 16);
        button(root, "用当前位置更新天气", this::requestDeviceLocation);
        background = button(root, "", this::toggleBackground);
        line(root, "打开后，在系统定位权限里选「始终允许」。每次后台刷新时才定位一次。", 13, 4);
        EditText input = new EditText(this);
        input.setSingleLine(true); input.setHint("输入城市或区，例如上海、浦东新区");
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH); root.addView(input);
        button(root, "手动选择地区", () -> search(input.getText().toString().trim()));
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            search(input.getText().toString().trim()); return true;
        });
        button(root, "刷新天气", this::refreshWeather);
        status = line(root, "", 14, 10);
        diagnostics = line(root, "", 13, 12);
        line(root, "天气来自 UApiPro。中国大陆自动定位：北京、天津、上海、重庆到区县，其他地方到市级。定位在手机上完成，只发区划代码查天气。白天 07:00–23:00 约每 90 分钟，夜里约每 2 小时。日程只在手机上读取。", 13, 20);
        TextView credits = line(root, "", 12, 12);
        credits.setText(android.text.Html.fromHtml("上海区界：geoBoundaries，© <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap contributors</a>，<a href=\"https://opendatacommons.org/licenses/odbl/1-0/\">ODbL 1.0</a>。", android.text.Html.FROM_HTML_MODE_LEGACY));
        credits.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        labels();
    }
    @Override protected void onResume() {
        super.onResume();
        labels();
        WeatherJob.ensure(getApplicationContext(), false);
        if (locationRequest == null && Weather.prefs(this).getBoolean("followLocation", false)
                && hasLocationPermission() && (lastLocationAttempt == 0
                || SystemClock.elapsedRealtime() - lastLocationAttempt >= 10 * WeatherTiming.MINUTE))
            locate(false);
    }
    @Override protected void onStop() {
        stopLocation();
        super.onStop();
    }
    private boolean hasLocationPermission() { return DevicePosition.foregroundAllowed(this); }

    private void requestDeviceLocation() {
        if (hasLocationPermission()) locate(true);
        else requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 102);
    }

    private void toggleBackground() {
        android.content.SharedPreferences p = Weather.prefs(this);
        if (p.getBoolean("followInBackground", false) && DevicePosition.backgroundAllowed(this)) {
            p.edit().putBoolean("followInBackground", false).apply();
            WeatherJob.changed(getApplicationContext()); labels();
            return;
        }
        if (!hasLocationPermission()) {
            status.setText("先点「用当前位置更新天气」，允许这次定位。");
            return;
        }
        p.edit().putBoolean("followInBackground", true).putBoolean("followLocation", true).apply();
        if (DevicePosition.backgroundAllowed(this)) {
            WeatherJob.changed(getApplicationContext()); locate(true); labels();
        } else {
            status.setText("打开「权限 → 位置信息」，选择「始终允许」。");
            android.content.Intent settings = new android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", getPackageName(), null));
            startActivity(settings);
        }
    }
    private void stopLocation() {
        if (locationRequest != null) { locationRequest.cancel(); locationRequest = null; }
    }
    private void locate(boolean forced) {
        if (!hasLocationPermission()) return;
        stopLocation();
        CancellationSignal signal = new CancellationSignal();
        locationRequest = signal;
        lastLocationAttempt = SystemClock.elapsedRealtime();
        if (forced) status.setText("正在识别所在市或区县…");
        GlanceWidget.IO.execute(() -> {
            String[] found = null;
            try { found = DevicePosition.region(getApplicationContext(), false, signal); }
            catch (Exception ignored) {}
            final String[] district = found;
            runOnUiThread(() -> {
                if (locationRequest != signal || signal.isCanceled() || isFinishing() || isDestroyed()) return;
                locationRequest = null;
                android.content.SharedPreferences p = Weather.prefs(this);
                if (forced) p.edit().putBoolean("followLocation", true).apply();
                if (district == null) {
                    if (forced) status.setText("暂时没识别到所在市或区县。请确认手机定位已开启，或手动选地区。");
                    WeatherJob.ensure(getApplicationContext(), false);
                    return;
                }
                boolean changed = Weather.select(this, "a:" + district[0], district[1], true);
                p.edit().putLong("lastDistrictFix", System.currentTimeMillis()).remove("positionIssue").apply();
                labels();
                if (forced || changed) refreshWeather();
            });
        });
    }
    private static String timestamp(long millis) {
        if (millis <= 0) return "暂无";
        return java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm", java.util.Locale.CHINA));
    }
    private void labels() {
        android.content.SharedPreferences p = Weather.prefs(this);
        city.setText("天气地区：" + p.getString("city", "未设置"));
        calendar.setText(GlanceWidget.calendarAllowed(this) ? "关闭日程显示" : "开启日程显示");
        boolean follow = p.getBoolean("followInBackground", false);
        background.setText(follow && DevicePosition.backgroundAllowed(this) ? "关闭后台自动切换地区"
            : follow ? "完成后台定位授权" : "开启后台自动切换地区");
        String issue = p.getString("weatherIssue", ""), position = p.getString("positionIssue", "");
        String report = p.getString("reportTime", "");
        diagnostics.setText("上次查天气：" + timestamp(p.getLong("weatherAt", 0))
            + (report.isEmpty() ? "" : "\n天气数据时间：" + report)
            + "\n上次后台定位尝试：" + timestamp(p.getLong("lastBackgroundPosition", 0))
            + "\n上次成功识别地区：" + timestamp(p.getLong("lastDistrictFix", 0))
            + (issue.isEmpty() ? "" : "\n" + issue)
            + (follow && !position.isEmpty() ? "\n" + position : ""));
    }
    private void pin() {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        if (!m.isRequestPinAppWidgetSupported()
                || !m.requestPinAppWidget(new ComponentName(this, GlanceWidget.class), null, null)) {
            status.setText("请长按桌面空白处，在小组件列表里找到「桌面一览」。");
        }
    }
    private void search(String q) {
        if (q.length() < 2 || q.length() > 50) { status.setText("请输入城市或区的完整名称。"); return; }
        stopLocation();
        boolean shanghai = "上海".equals(q) || "上海市".equals(q) || "Shanghai".equalsIgnoreCase(q);
        Weather.select(this, shanghai ? "a:310000" : "c:" + q, q, false);
        labels(); refreshWeather();
    }
    private void refreshWeather() {
        if (Weather.prefs(this).getString("place", "").isEmpty()) {
            status.setText("先用手机定位，或手动选一个天气地区。"); return;
        }
        status.setText("正在更新天气…");
        GlanceWidget.IO.execute(() -> {
            android.content.Context app = getApplicationContext();
            android.content.SharedPreferences p = Weather.prefs(app);
            String msg;
            try {
                boolean updated = Weather.refresh(app, true);
                msg = updated ? "天气已更新。" : "刚查过天气，稍等一会儿再刷新。";
                GlanceWidget.render(app);
            } catch (Exception e) { msg = e.getMessage(); }
            if (msg != null && !msg.startsWith("刚查过")) {
                p.edit().putLong("lastCycle", System.currentTimeMillis()).apply();
                WeatherJob.changed(app);
            } else WeatherJob.ensure(app, false);
            String result = msg;
            runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) { labels(); status.setText(result); } });
        });
    }
    private void addCalendarSettings(LinearLayout root) {
        android.content.SharedPreferences prefs = Weather.prefs(this);
        line(root, "桌面日程", 18, 20);
        calendar = button(root, "", this::toggleCalendar);
        int initial = Display.clampEventLead(prefs.getInt(Display.EVENT_LEAD_KEY, Display.DEFAULT_EVENT_LEAD));
        TextView leadLabel = line(root, "", 15, 8);
        android.widget.SeekBar lead = styleSlider(root, "日程提前显示", Display.MAX_EVENT_LEAD, initial);
        line(root, "0 分钟表示从开始时显示。日程显示开启后生效。", 13, 2);
        Runnable showValue = () -> {
            String label = "日程提前显示：" + lead.getProgress() + " 分钟";
            leadLabel.setText(label);
            lead.setContentDescription(label);
        };
        showValue.run();
        bindStyleSlider(lead, showValue, () -> {
            int minutes = lead.getProgress();
            if (minutes == prefs.getInt(Display.EVENT_LEAD_KEY, Display.DEFAULT_EVENT_LEAD)) return;
            prefs.edit().putInt(Display.EVENT_LEAD_KEY, minutes).apply();
            GlanceWidget.IO.execute(() -> GlanceWidget.render(getApplicationContext()));
        });
        TextView keepLabel = line(root, "", 15, 8);
        int keepInitial = Display.clampEventKeep(prefs.getInt(Display.EVENT_KEEP_KEY, Display.KEEP_UNTIL_END));
        android.widget.SeekBar keep = styleSlider(root, "会议开始后保留", Display.KEEP_UNTIL_END, keepInitial);
        line(root, "0 分钟：开始时切回天气。滑到最右：显示到会议结束。", 13, 2);
        Runnable showKeepValue = () -> {
            int minutes = keep.getProgress();
            String label = "会议开始后保留：" + (minutes == Display.KEEP_UNTIL_END ? "直到结束" : minutes + " 分钟");
            keepLabel.setText(label);
            keep.setContentDescription(label);
        };
        showKeepValue.run();
        bindStyleSlider(keep, showKeepValue, () -> {
            int minutes = keep.getProgress();
            if (minutes == prefs.getInt(Display.EVENT_KEEP_KEY, Display.KEEP_UNTIL_END)) return;
            prefs.edit().putInt(Display.EVENT_KEEP_KEY, minutes).apply();
            GlanceWidget.IO.execute(() -> GlanceWidget.render(getApplicationContext()));
        });
    }

    private void toggleCalendar() {
        if (GlanceWidget.calendarAllowed(this)) { setCalendar(false); return; }
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            setCalendar(true);
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, 101);
        }
    }
    private void setCalendar(boolean on) {
        Weather.prefs(this).edit().putBoolean("showCalendar", on).apply();
        labels(); GlanceWidget.IO.submit(() -> GlanceWidget.render(getApplicationContext()));
        status.setText(on ? "已开启桌面日程显示。" : "已关闭日程显示。");
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == 102) {
            if (hasLocationPermission()) locate(true);
            else status.setText("没有定位权限，仍可以手动选择城市。");
            return;
        }
        if (requestCode == 101 && grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) setCalendar(true);
        else if (requestCode == 101) status.setText("日程显示需要日历权限。你也可以只用日期和天气。");
    }
}
