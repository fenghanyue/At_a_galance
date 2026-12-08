package com.hongliang.glance;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.SystemClock;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

final class DevicePosition {
    private static final String[] PROVIDERS = {"fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER};
    static boolean foregroundAllowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    static boolean backgroundAllowed(Context c) {
        return foregroundAllowed(c) && (Build.VERSION.SDK_INT < 29
            || c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED);
    }
    static String[] region(Context c, boolean background, CancellationSignal cancellation) throws InterruptedException {
        if (!foregroundAllowed(c) || (background && !backgroundAllowed(c)) || cancellation.isCanceled()) return null;
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null || !(Build.VERSION.SDK_INT >= 28 ? lm.isLocationEnabled() : true)) return null;
        Location best = null;
        for (String provider : PROVIDERS) {
            try {
                if (!lm.isProviderEnabled(provider)) continue;
                Location loc = lm.getLastKnownLocation(provider);
                if (fresh(loc, background ? 5 : 2) && (best == null || loc.getElapsedRealtimeNanos() > best.getElapsedRealtimeNanos())) best = loc;
            } catch (IllegalArgumentException | SecurityException ignored) {}
        }
        if (best == null && Build.VERSION.SDK_INT >= 30) {
            CountDownLatch done = new CountDownLatch(1);
            java.util.concurrent.atomic.AtomicReference<Location> fix = new java.util.concurrent.atomic.AtomicReference<>();
            java.util.List<CancellationSignal> signals = new java.util.ArrayList<>();
            Executor direct = Runnable::run;
            for (String provider : PROVIDERS) {
                try {
                    if (!lm.isProviderEnabled(provider)) continue;
                    CancellationSignal signal = new CancellationSignal();
                    lm.getCurrentLocation(provider, signal, direct, loc -> {
                        if (fresh(loc, 5) && fix.compareAndSet(null, loc)) done.countDown();
                    });
                    signals.add(signal);
                } catch (IllegalArgumentException | SecurityException ignored) {}
            }
            cancellation.setOnCancelListener(done::countDown);
            try {
                if (!signals.isEmpty()) done.await(9, TimeUnit.SECONDS);
                best = fix.get();
            } finally {
                cancellation.setOnCancelListener(null);
                for (CancellationSignal signal : signals) signal.cancel();
            }
        }
        return best == null || cancellation.isCanceled() ? null : ChinaRegions.find(c, best.getLatitude(), best.getLongitude());
    }
    private static boolean fresh(Location loc, long minutes) {
        if (loc == null) return false;
        long age = SystemClock.elapsedRealtimeNanos() - loc.getElapsedRealtimeNanos();
        return age >= 0 && age <= TimeUnit.MINUTES.toNanos(minutes);
    }
}
