package com.netflix.ninja;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

final class Prefs {
    static final String PREFS_NAME = "quick_switch_prefs";
    static final String KEY_BUTTON_TARGET = "netflix_button_target";
    static final String KEY_BOOT_APP = "shield_boot_app";

    private Prefs() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    static String getButtonTarget(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        if (sp.contains(KEY_BUTTON_TARGET)) {
            return sp.getString(KEY_BUTTON_TARGET, "none");
        }
        String globalVal = Settings.Global.getString(ctx.getContentResolver(), KEY_BUTTON_TARGET);
        if (globalVal != null && !globalVal.trim().isEmpty()) {
            return globalVal.trim();
        }
        return "none";
    }

    static void setButtonTarget(Context ctx, String value) {
        prefs(ctx).edit().putString(KEY_BUTTON_TARGET, value == null ? "none" : value.trim()).apply();
    }

    static String getBootApp(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        if (sp.contains(KEY_BOOT_APP)) {
            return sp.getString(KEY_BOOT_APP, "none");
        }
        String globalVal = Settings.Global.getString(ctx.getContentResolver(), KEY_BOOT_APP);
        if (globalVal != null && !globalVal.trim().isEmpty()) {
            return globalVal.trim();
        }
        return "none";
    }

    static void setBootApp(Context ctx, String value) {
        prefs(ctx).edit().putString(KEY_BOOT_APP, value == null ? "none" : value.trim()).apply();
    }
}
