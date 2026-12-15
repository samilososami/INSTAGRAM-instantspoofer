package com.samilososami.instantspoofer.util;

import android.content.Context;
import android.util.Log;

import java.io.File;

/**
 * Writes/removes the tiny config.json + media.mp4 that the hooked target app reads,
 * and registers the module in Vector (LSPosed) for that package.
 */
public final class SpooferConfig {
    public static final String TAG = "InstantSpoofer";
    public static final String DIR_NAME = "instantspoofer";
    public static final String MEDIA_FILE = "media.mp4";
    public static final String CONFIG_FILE = "config.json";

    private SpooferConfig() {}

    private static String shellHeader(String targetPkg) {
        return "T=" + Root.shQuote(targetPkg) + "\n"
                + "DIR=/data/data/$T/files/" + DIR_NAME + "\n"
                + "REF=/data/data/$T/files\n"
                + "[ -d \"$REF\" ] || { echo NO_FILES_DIR; exit 11; }\n"
                + "UG=$(ls -lnd \"$REF\" | awk '{print $3\":\"$4}')\n"
                + "CTX=$(ls -Zd \"$REF\" | awk '{print $1}')\n";
    }

    public static Root.Result activate(Context c, String targetPkg, File normalizedMp4) {
        String src = Root.shQuote(normalizedMp4.getAbsolutePath());
        String script = shellHeader(targetPkg)
                + "mkdir -p \"$DIR\" || { echo NO_MKDIR; exit 12; }\n"
                + "chown \"$UG\" \"$DIR\" 2>/dev/null; chmod 700 \"$DIR\"; chcon \"$CTX\" \"$DIR\" 2>/dev/null\n"
                + "rm -f \"$DIR/" + MEDIA_FILE + "\"\n"
                + "cat " + src + " > \"$DIR/" + MEDIA_FILE + "\" || { echo NO_MEDIA; exit 13; }\n"
                + "chown \"$UG\" \"$DIR/" + MEDIA_FILE + "\" 2>/dev/null; chmod 600 \"$DIR/" + MEDIA_FILE + "\"; chcon \"$CTX\" \"$DIR/" + MEDIA_FILE + "\" 2>/dev/null\n"
                + "rm -f \"$DIR/" + CONFIG_FILE + "\"\n"
                + "printf '{\"active\":true,\"media\":\"%s\"}\\n' \"$DIR/" + MEDIA_FILE + "\" > \"$DIR/" + CONFIG_FILE + "\" || { echo NO_CONFIG; exit 14; }\n"
                + "chown \"$UG\" \"$DIR/" + CONFIG_FILE + "\" 2>/dev/null; chmod 600 \"$DIR/" + CONFIG_FILE + "\"; chcon \"$CTX\" \"$DIR/" + CONFIG_FILE + "\" 2>/dev/null\n"
                + "CLI=" + Deps.VECTOR_CLI + "\n"
                + "if [ -f \"$CLI\" ]; then sh \"$CLI\" modules enable " + Deps.SELF + " >/dev/null 2>&1; sh \"$CLI\" scope set " + Deps.SELF + " \"$T/0\" >/dev/null 2>&1; fi\n"
                + "am force-stop \"$T\" >/dev/null 2>&1\n"
                + "echo OK\n";
        Root.Result r = Root.run(script, 30);
        Log.i(TAG, "activate(" + targetPkg + ") -> " + r.code + " " + r.out);
        return r;
    }

    public static Root.Result deactivate(Context c, String targetPkg) {
        String script = "T=" + Root.shQuote(targetPkg) + "\n"
                + "DIR=/data/data/$T/files/" + DIR_NAME + "\n"
                + "REF=/data/data/$T/files\n"
                + "[ -d \"$DIR\" ] || { echo OK; exit 0; }\n"
                + "[ -d \"$REF\" ] || { echo OK; exit 0; }\n"
                + "UG=$(ls -lnd \"$REF\" | awk '{print $3\":\"$4}')\n"
                + "CTX=$(ls -Zd \"$REF\" | awk '{print $1}')\n"
                + "rm -f \"$DIR/" + CONFIG_FILE + "\"\n"
                + "printf '{\"active\":false}\\n' > \"$DIR/" + CONFIG_FILE + "\" || { echo NO_CONFIG; exit 14; }\n"
                + "chown \"$UG\" \"$DIR/" + CONFIG_FILE + "\" 2>/dev/null; chmod 600 \"$DIR/" + CONFIG_FILE + "\"; chcon \"$CTX\" \"$DIR/" + CONFIG_FILE + "\" 2>/dev/null\n"
                + "am force-stop \"$T\" >/dev/null 2>&1\n"
                + "echo OK\n";
        Root.Result r = Root.run(script, 20);
        Log.i(TAG, "deactivate(" + targetPkg + ") -> " + r.code + " " + r.out);
        return r;
    }

    public static Root.Result deactivate(Context c) {
        return deactivate(c, Prefs.targetPackage(c));
    }
}
