package com.samilososami.instantspoofer.util;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

/** In-app language (ES default, EN optional). */
public final class Lang {
    public static final String ES = "es";
    public static final String EN = "en";
    private static final String PREFS = "spoofer";
    private static final String KEY = "lang";

    private Lang() {}

    public static String get(Context c) {
        try {
            String v = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, ES);
            return EN.equals(v) ? EN : ES;
        } catch (Throwable t) {
            return ES;
        }
    }

    public static void set(Context c, String code) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, EN.equals(code) ? EN : ES).apply();
    }

    public static Context wrap(Context base) {
        try {
            Locale loc = new Locale(get(base));
            Configuration cfg = new Configuration(base.getResources().getConfiguration());
            cfg.setLocale(loc);
            cfg.setLayoutDirection(loc);
            return base.createConfigurationContext(cfg);
        } catch (Throwable t) {
            return base;
        }
    }
}
