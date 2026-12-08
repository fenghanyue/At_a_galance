package com.hongliang.glance;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

public final class WeatherJob extends JobService {
    private static final int ID = 104;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private CancellationSignal inProgress;

    static synchronized void ensure(Context c, boolean recalculate) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (jobs == null) return;
        if (GlanceWidget.ids(c).length == 0) { jobs.cancel(ID); return; }
        Weather.migrate(c);
        long delay = Weather.nextDelay(c, System.currentTimeMillis());
        if (delay < 0) { jobs.cancel(ID); return; }
        if (!recalculate && jobs.getPendingJob(ID) != null) return;
        jobs.schedule(new JobInfo.Builder(ID, new ComponentName(c, WeatherJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(delay)
            .setPersisted(true).setBackoffCriteria(30 * WeatherTiming.MINUTE, JobInfo.BACKOFF_POLICY_LINEAR)
            .build());
    }

    static void changed(Context c) { ensure(c, true); }
    static void cancel(Context c) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (jobs != null) jobs.cancel(ID);
    }
    @Override public boolean onStartJob(JobParameters params) {
        CancellationSignal signal = new CancellationSignal();
        inProgress = signal;
        GlanceWidget.IO.execute(() -> {
            try {
                if (signal.isCanceled() || GlanceWidget.ids(this).length == 0) return;
                SharedPreferences p = Weather.prefs(this);
                p.edit().putLong("lastCycle", System.currentTimeMillis()).apply();
                if (p.getBoolean("followLocation", false) && p.getBoolean("followInBackground", false) && DevicePosition.backgroundAllowed(this)) {
                    p.edit().putLong("lastBackgroundPosition", System.currentTimeMillis()).apply();
                    String[] district = DevicePosition.region(this, true, signal);
                    if (signal.isCanceled()) return;
                    if (p.getBoolean("followLocation", false) && p.getBoolean("followInBackground", false)
                            && DevicePosition.backgroundAllowed(this)) {
                        if (district != null) {
                            Weather.select(this, "a:" + district[0], district[1], true);
                            p.edit().putLong("lastDistrictFix", System.currentTimeMillis()).remove("positionIssue").apply();
                        } else {
                            p.edit().putString("positionIssue", "这轮没识别到所在市或区县，沿用上次地点。").apply();
                        }
                    }
                }
                if (!signal.isCanceled()) Weather.refresh(this, false);
            } catch (Exception ignored) {
            } finally {
                if (!signal.isCanceled()) {
                    try { GlanceWidget.render(this); } catch (RuntimeException ignored) {}
                    MAIN.post(() -> {
                        if (inProgress != signal || signal.isCanceled()) return;
                        inProgress = null;
                        jobFinished(params, false);
                        WeatherJob.ensure(this, true);
                    });
                }
            }
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        if (inProgress != null) { inProgress.cancel(); inProgress = null; }
        return GlanceWidget.ids(this).length > 0;
    }
}
