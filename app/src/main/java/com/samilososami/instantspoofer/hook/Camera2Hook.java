package com.samilososami.instantspoofer.hook;

import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Camera2 hooks: every camera session and request targets our dummy Surface instead of the real camera. */
public final class Camera2Hook {
    private static boolean installed = false;
    // CameraDevice is abstract; the runtime class is CameraDeviceImpl.
    private static final String DEVICE_IMPL = "android.hardware.camera2.impl.CameraDeviceImpl";
    private static final Executor MAIN = r -> new Handler(Looper.getMainLooper()).post(r);

    private Camera2Hook() {}

    private interface HookFactory {
        void create() throws Throwable;
    }

    private static void tryHook(String name, HookFactory f) {
        try {
            f.create();
            HookState.log("hooked " + name);
        } catch (Throwable t) {
            HookState.log("hook failed " + name + ": " + t);
        }
    }

    public static synchronized void install(final ClassLoader cl) {
        if (installed) return;
        installed = true;

        tryHook("CameraManager.openCamera(3)", () -> XposedHelpers.findAndHookMethod(
                "android.hardware.camera2.CameraManager", cl, "openCamera",
                String.class, android.hardware.camera2.CameraDevice.StateCallback.class, Handler.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (HookState.isActive()) HookState.virtualSurface();
                    }
                }));

        tryHook("CameraManager.openCamera(Executor)", () -> XposedHelpers.findAndHookMethod(
                "android.hardware.camera2.CameraManager", cl, "openCamera",
                String.class, Executor.class, android.hardware.camera2.CameraDevice.StateCallback.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (HookState.isActive()) HookState.virtualSurface();
                    }
                }));

        tryHook(DEVICE_IMPL + ".createCaptureSession(List)", () -> XposedHelpers.findAndHookMethod(
                DEVICE_IMPL, cl, "createCaptureSession",
                List.class, CameraCaptureSession.StateCallback.class, Handler.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            Surface vs = HookState.virtualSurface();
                            if (vs != null) param.args[0] = Collections.singletonList(vs);
                        } catch (Throwable t) {
                            HookState.log("ccs list err " + t);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        HookState.ensurePlayback();
                    }
                }));

        tryHook(DEVICE_IMPL + ".createCaptureSession(SessionConfiguration)", () -> XposedHelpers.findAndHookMethod(
                DEVICE_IMPL, cl, "createCaptureSession",
                SessionConfiguration.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            SessionConfiguration orig = (SessionConfiguration) param.args[0];
                            Surface vs = HookState.virtualSurface();
                            if (orig == null || vs == null) return;
                            List<OutputConfiguration> outs = new ArrayList<>();
                            outs.add(new OutputConfiguration(vs));
                            Executor ex = orig.getExecutor();
                            SessionConfiguration fake = new SessionConfiguration(
                                    orig.getSessionType(), outs, ex != null ? ex : MAIN, orig.getStateCallback());
                            param.args[0] = fake;
                        } catch (Throwable t) {
                            HookState.log("ccs sessionConfig err " + t);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        HookState.ensurePlayback();
                    }
                }));

        tryHook(DEVICE_IMPL + ".createCaptureSessionByOutputConfigurations", () -> XposedHelpers.findAndHookMethod(
                DEVICE_IMPL, cl, "createCaptureSessionByOutputConfigurations",
                List.class, CameraCaptureSession.StateCallback.class, Handler.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            Surface vs = HookState.virtualSurface();
                            if (vs == null) return;
                            List<OutputConfiguration> outs = new ArrayList<>();
                            outs.add(new OutputConfiguration(vs));
                            param.args[0] = outs;
                        } catch (Throwable t) {
                            HookState.log("ccs byConfigs err " + t);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        HookState.ensurePlayback();
                    }
                }));

        tryHook(DEVICE_IMPL + ".createConstrainedHighSpeedCaptureSession", () -> XposedHelpers.findAndHookMethod(
                DEVICE_IMPL, cl, "createConstrainedHighSpeedCaptureSession",
                List.class, CameraCaptureSession.StateCallback.class, Handler.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            Surface vs = HookState.virtualSurface();
                            if (vs == null) return;
                            List<Surface> outs = new ArrayList<>();
                            outs.add(vs);
                            param.args[0] = outs;
                        } catch (Throwable t) {
                            HookState.log("ccs highSpeed err " + t);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        HookState.ensurePlayback();
                    }
                }));

        tryHook(DEVICE_IMPL + ".createReprocessableCaptureSession", () -> XposedHelpers.findAndHookMethod(
                DEVICE_IMPL, cl, "createReprocessableCaptureSession",
                android.hardware.camera2.params.InputConfiguration.class, List.class,
                CameraCaptureSession.StateCallback.class, Handler.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            Surface vs = HookState.virtualSurface();
                            if (vs == null) return;
                            param.args[1] = Collections.singletonList(vs);
                        } catch (Throwable t) {
                            HookState.log("ccs reprocess err " + t);
                        }
                    }
                }));

        tryHook(DEVICE_IMPL + ".createReprocessableCaptureSessionByConfigurations", () -> XposedHelpers.findAndHookMethod(
                DEVICE_IMPL, cl, "createReprocessableCaptureSessionByConfigurations",
                android.hardware.camera2.params.InputConfiguration.class, List.class,
                CameraCaptureSession.StateCallback.class, Handler.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            Surface vs = HookState.virtualSurface();
                            if (vs == null) return;
                            List<OutputConfiguration> outs = new ArrayList<>();
                            outs.add(new OutputConfiguration(vs));
                            param.args[1] = outs;
                        } catch (Throwable t) {
                            HookState.log("ccs reprocessByConfigs err " + t);
                        }
                    }
                }));

        tryHook("CaptureRequest.Builder.addTarget", () -> XposedHelpers.findAndHookMethod(
                "android.hardware.camera2.CaptureRequest$Builder", cl, "addTarget", Surface.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            Surface s = (Surface) param.args[0];
                            Surface vs = HookState.virtualSurface();
                            if (s == null || vs == null || s == vs) return;
                            HookState.recordSurface(s);
                            param.args[0] = vs;
                        } catch (Throwable t) {
                            HookState.log("addTarget err " + t);
                        }
                    }
                }));

        tryHook("CaptureRequest.Builder.removeTarget", () -> XposedHelpers.findAndHookMethod(
                "android.hardware.camera2.CaptureRequest$Builder", cl, "removeTarget", Surface.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            Surface s = (Surface) param.args[0];
                            Surface vs = HookState.virtualSurface();
                            if (s == null || s == vs) return;
                            HookState.removeSurface(s);
                            param.args[0] = vs;
                        } catch (Throwable t) {
                            HookState.log("removeTarget err " + t);
                        }
                    }
                }));

        tryHook("CaptureRequest.Builder.build", () -> XposedHelpers.findAndHookMethod(
                "android.hardware.camera2.CaptureRequest$Builder", cl, "build",
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        HookState.ensurePlayback();
                    }
                }));

        tryHook("ImageReader.newInstance(4)", () -> XposedHelpers.findAndHookMethod(
                "android.media.ImageReader", cl, "newInstance",
                int.class, int.class, int.class, int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            HookState.imageReaderFormat = (Integer) param.args[2];
                        } catch (Throwable ignored) {}
                    }
                }));

        tryHook("ImageReader.newInstance(5)", () -> XposedHelpers.findAndHookMethod(
                "android.media.ImageReader", cl, "newInstance",
                int.class, int.class, int.class, int.class, long.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!HookState.isActive()) return;
                        try {
                            HookState.imageReaderFormat = (Integer) param.args[2];
                        } catch (Throwable ignored) {}
                    }
                }));
    }
}
