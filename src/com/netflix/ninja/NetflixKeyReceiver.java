package com.netflix.ninja;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.util.Log;

public class NetflixKeyReceiver extends BroadcastReceiver {
    private static final String TAG = "NetflixRemap";

    private static String getForegroundPackage(Context ctx) {
        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        UsageEvents events = usm.queryEvents(now - 21600000L, now);
        if (events == null) {
            return null;
        }
        UsageEvents.Event ev = new UsageEvents.Event();
        String lastPkg = null;
        while (events.hasNextEvent() && events.getNextEvent(ev)) {
            if (ev.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                String pkg = ev.getPackageName();
                if (pkg != null && !"com.netflix.ninja".equals(pkg)) {
                    lastPkg = pkg;
                }
            }
        }
        return lastPkg;
    }

    private static void launchPackage(Context ctx, String pkg) {
        if (pkg == null || pkg.trim().isEmpty() || "none".equalsIgnoreCase(pkg.trim())) {
            return;
        }
        PackageManager pm = ctx.getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (launch == null) {
            launch = pm.getLaunchIntentForPackage(pkg);
        }
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(launch);
            Log.i(TAG, "Launched target: " + pkg);
        } else {
            Log.w(TAG, "No launch intent for target: " + pkg);
        }
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            String action = intent != null ? intent.getAction() : null;
            if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
                String bootApp = Prefs.getBootApp(ctx);
                if (bootApp != null) {
                    bootApp = bootApp.trim();
                    if (!bootApp.isEmpty() && !"none".equalsIgnoreCase(bootApp)) {
                        Log.i(TAG, "BOOT_COMPLETED launching: " + bootApp);
                        launchPackage(ctx, bootApp);
                    }
                }
                return;
            }

            Log.i(TAG, "NETFLIX_KEY received");
            String target = Prefs.getButtonTarget(ctx);
            if (target == null) {
                Log.i(TAG, "Netflix button disabled (target=none)");
                return;
            }
            target = target.trim();
            if (target.isEmpty() || "none".equalsIgnoreCase(target)) {
                Log.i(TAG, "Netflix button disabled (target=none)");
                return;
            }

            if ("mute".equalsIgnoreCase(target)) {
                AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
                    Log.i(TAG, "Toggled mute, isStreamMute=" + am.isStreamMute(AudioManager.STREAM_MUSIC));
                }
                return;
            }

            if (target.startsWith("toggle:")) {
                String pair = target.substring(7);
                int comma = pair.indexOf(',');
                if (comma > 0) {
                    String appA = pair.substring(0, comma).trim();
                    String appB = pair.substring(comma + 1).trim();
                    String fg = getForegroundPackage(ctx);
                    Log.i(TAG, "Toggle fg=" + fg);
                    if (appA.equals(fg) && !appB.isEmpty() && !"none".equalsIgnoreCase(appB)) {
                        launchPackage(ctx, appB);
                    } else if (!appA.isEmpty() && !"none".equalsIgnoreCase(appA)) {
                        launchPackage(ctx, appA);
                    }
                    return;
                }
            }

            launchPackage(ctx, target);
        } catch (Throwable t) {
            Log.e(TAG, "Error handling intent", t);
        }
    }
}
