package com.samilososami.instantspoofer.util;

import android.content.Context;
import android.content.SharedPreferences;

/** Small wrapper around the app preferences. */
public final class Prefs {
    public static final String DEFAULT_TARGET = "com.instagram.android";
    private static final String NAME = "spoofer";

    private Prefs() {}

    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static String targetPackage(Context c) {
        return sp(c).getString("target_package", DEFAULT_TARGET);
    }

    public static void setTargetPackage(Context c, String pkg) {
        sp(c).edit().putString("target_package", pkg).apply();
    }

    public static boolean onboarded(Context c) {
        return sp(c).getBoolean("onboarded", false);
    }

    public static void setOnboarded(Context c, boolean v) {
        sp(c).edit().putBoolean("onboarded", v).apply();
    }

    public static boolean active(Context c) {
        return sp(c).getBoolean("active", false);
    }

    public static void setActive(Context c, boolean v) {
        sp(c).edit().putBoolean("active", v).apply();
    }

    public static String mediaKind(Context c) {
        return sp(c).getString("media_kind", "");
    }

    public static void setMediaKind(Context c, String v) {
        sp(c).edit().putString("media_kind", v).apply();
    }

    public static String mediaName(Context c) {
        return sp(c).getString("media_name", "");
    }

    public static void setMediaName(Context c, String v) {
        sp(c).edit().putString("media_name", v).apply();
    }

    public static String mediaInfo(Context c) {
        return sp(c).getString("media_info", "");
    }

    public static void setMediaInfo(Context c, String v) {
        sp(c).edit().putString("media_info", v).apply();
    }

    public static boolean mediaReady(Context c) {
        return sp(c).getBoolean("media_ready", false);
    }

    public static void setMediaReady(Context c, boolean v) {
        sp(c).edit().putBoolean("media_ready", v).apply();
    }

    public static void clearMedia(Context c) {
        sp(c).edit().remove("media_kind").remove("media_name").remove("media_info")
                .remove("media_ready").apply();
    }

    public static boolean autoOpen(Context c) {
        return sp(c).getBoolean("auto_open", true);
    }

    public static void setAutoOpen(Context c, boolean v) {
        sp(c).edit().putBoolean("auto_open", v).apply();
    }
}
