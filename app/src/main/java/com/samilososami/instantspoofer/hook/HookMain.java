package com.samilososami.instantspoofer.hook;

import android.app.Application;
import android.util.Log;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Legacy Xposed entry point (works with Vector / LSPosed). */
public class HookMain implements IXposedHookLoadPackage {
    public static final String SELF = "com.samilososami.instantspoofer";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (lpparam.packageName == null || SELF.equals(lpparam.packageName)) return;
        try {
            XposedHelpers.findAndHookMethod("android.app.Instrumentation", lpparam.classLoader,
                    "callApplicationOnCreate", Application.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                if (!(param.args[0] instanceof Application)) return;
                                Application app = (Application) param.args[0];
                                HookState.init(app);
                                Camera2Hook.install(lpparam.classLoader);
                            } catch (Throwable t) {
                                HookState.log("init err " + Log.getStackTraceString(t));
                            }
                        }
                    });
            HookState.log("HookMain armed for " + lpparam.packageName);
        } catch (Throwable t) {
            HookState.log("hook entry err " + Log.getStackTraceString(t));
        }
    }
}
