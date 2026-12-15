package com.samilososami.instantspoofer.util;

import android.content.Context;
import android.content.pm.PackageManager;

/** Environment / dependency checks shown in the onboarding flow. */
public final class Deps {
    public static final String VECTOR_MANAGER = "org.matrix.vector.manager";
    public static final String VECTOR_CLI = "/data/adb/modules/zygisk_vector/cli";
    public static final String SELF = "com.samilososami.instantspoofer";
    public static final String INSTAGRAM = "com.instagram.android";

    private Deps() {}

    public static boolean isPackageInstalled(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static boolean hasVector(Context c) {
        if (isPackageInstalled(c, VECTOR_MANAGER)) return true;
        return Root.exists("/data/adb/modules/zygisk_vector");
    }

    public static boolean hasZygisk() {
        String[] candidates = {
                "/data/adb/modules/zygisksu",
                "/data/adb/modules/zygisk_next",
                "/data/adb/modules/rezygisk",
                "/data/adb/modules/neozygisk",
                "/data/adb/modules/zygisk-assistant"
        };
        for (String p : candidates) {
            if (Root.exists(p)) return true;
        }
        Root.Result r = Root.run("ls -d /data/adb/modules/*zygisk* 2>/dev/null");
        return r.out.contains("zygisk");
    }

    public static boolean moduleEnabledInVector() {
        Root.Result r = Root.run("sh " + VECTOR_CLI + " modules ls 2>/dev/null");
        for (String line : r.out.split("\n")) {
            if (line.contains(SELF) && line.contains("enabled")) return true;
        }
        return false;
    }

    public static String enableModuleInVector() {
        Root.Result r = Root.run("sh " + VECTOR_CLI + " modules enable " + SELF + " 2>&1");
        return r.out;
    }

    public static boolean instagramInstalled(Context c) {
        return isPackageInstalled(c, INSTAGRAM);
    }

    public static String labelOf(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }
}
