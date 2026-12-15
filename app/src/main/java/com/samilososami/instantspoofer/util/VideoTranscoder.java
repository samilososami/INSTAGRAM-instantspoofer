package com.samilososami.instantspoofer.util;

import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.util.Log;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** Decodes the video, draws the transformed 1:1 crop through GL and re-encodes it with H.264. */
final class VideoTranscoder {
    private static final int W = MediaProcessor.FRAME_W;
    private static final int H = MediaProcessor.FRAME_H;

    private static final String VS =
            "attribute vec4 aPos;\nattribute vec2 aTex;\nvarying vec2 vTex;\n" +
            "void main(){ gl_Position = aPos; vTex = aTex; }\n";
    private static final String FS =
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float;\n" +
            "varying vec2 vTex;\nuniform samplerExternalOES sTex;\nuniform float uDim;\n" +
            "void main(){ gl_FragColor = vec4(texture2D(sTex, vTex).rgb * uDim, 1.0); }\n";

    private VideoTranscoder() {}

    static boolean transcode(File src, File out, long maxUs, Transform tr, StringBuilder err) {
        MediaExtractor vEx = null, aEx = null;
        MediaCodec dec = null, enc = null;
        MediaMuxer mux = null;
        EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        EGLContext ectx = EGL14.EGL_NO_CONTEXT;
        EGLSurface esurf = EGL14.EGL_NO_SURFACE;
        SurfaceTexture st = null;
        Surface decSurface = null;
        try {
            vEx = new MediaExtractor();
            vEx.setDataSource(src.getPath());
            int vt = -1;
            MediaFormat vf = null;
            for (int i = 0; i < vEx.getTrackCount(); i++) {
                MediaFormat f = vEx.getTrackFormat(i);
                String m = f.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("video/")) { vt = i; vf = f; break; }
            }
            if (vt < 0 || vf == null) { if (err != null) err.append("no video"); return false; }
            int rot = 0;
            try {
                if (vf.containsKey(MediaFormat.KEY_ROTATION)) rot = vf.getInteger(MediaFormat.KEY_ROTATION);
            } catch (Throwable ignored) {}
            rot = ((rot % 360) + 360) % 360;
            int cw = vf.getInteger(MediaFormat.KEY_WIDTH);
            int ch = vf.getInteger(MediaFormat.KEY_HEIGHT);
            float visW = (rot == 90 || rot == 270) ? ch : cw;
            float visH = (rot == 90 || rot == 270) ? cw : ch;

            // optional AAC audio track
            MediaFormat af = null;
            int at = -1;
            try {
                aEx = new MediaExtractor();
                aEx.setDataSource(src.getPath());
                for (int i = 0; i < aEx.getTrackCount(); i++) {
                    MediaFormat f = aEx.getTrackFormat(i);
                    String m = f.getString(MediaFormat.KEY_MIME);
                    if (m != null && m.startsWith("audio/")) { at = i; af = f; break; }
                }
                if (af != null && !"audio/mp4a-latm".equals(af.getString(MediaFormat.KEY_MIME))) { af = null; at = -1; }
            } catch (Throwable t) { af = null; at = -1; }

            dec = MediaCodec.createDecoderByType(vf.getString(MediaFormat.KEY_MIME));
            enc = MediaCodec.createEncoderByType("video/avc");
            MediaFormat ef = MediaFormat.createVideoFormat("video/avc", W, H);
            ef.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            ef.setInteger(MediaFormat.KEY_BIT_RATE, 3_000_000);
            ef.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
            ef.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            enc.configure(ef, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);

            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] ver = new int[2];
            if (!EGL14.eglInitialize(display, ver, 0, ver, 1)) { if (err != null) err.append("egl init"); return false; }
            int[] cfgAttr = {
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE };
            EGLConfig[] cfgs = new EGLConfig[1];
            int[] n = new int[1];
            if (!EGL14.eglChooseConfig(display, cfgAttr, 0, cfgs, 0, 1, n, 0) || n[0] <= 0) {
                if (err != null) err.append("egl config");
                return false;
            }
            int[] ctxAttr = { EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE };
            ectx = EGL14.eglCreateContext(display, cfgs[0], EGL14.EGL_NO_CONTEXT, ctxAttr, 0);
            int[] surfAttr = { EGL14.EGL_NONE };
            esurf = EGL14.eglCreateWindowSurface(display, cfgs[0], enc.createInputSurface(), surfAttr, 0);
            if (ectx == EGL14.EGL_NO_CONTEXT || esurf == EGL14.EGL_NO_SURFACE
                    || !EGL14.eglMakeCurrent(display, esurf, esurf, ectx)) {
                if (err != null) err.append("egl surface");
                return false;
            }

            int program = buildProgram();
            if (program == 0) { if (err != null) err.append("gl program"); return false; }
            int aPos = GLES20.glGetAttribLocation(program, "aPos");
            int aTex = GLES20.glGetAttribLocation(program, "aTex");
            int uTex = GLES20.glGetUniformLocation(program, "sTex");
            int uDim = GLES20.glGetUniformLocation(program, "uDim");
            int[] texIds = new int[1];
            GLES20.glGenTextures(1, texIds, 0);
            int texId = texIds[0];
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

            st = new SurfaceTexture(texId);
            final Object frameLock = new Object();
            final boolean[] frameAvail = { false };
            st.setOnFrameAvailableListener(s -> {
                synchronized (frameLock) {
                    frameAvail[0] = true;
                    frameLock.notifyAll();
                }
            }, new Handler(Looper.getMainLooper()));
            decSurface = new Surface(st);
            dec.configure(vf, decSurface, null, 0);
            vEx.selectTrack(vt);

            mux = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int aTrack = -1;
            if (af != null) {
                try { aTrack = mux.addTrack(af); } catch (Throwable t) { aTrack = -1; }
            }
            int[] vTrack = { -1 };
            boolean[] muxStarted = { false };

            float[] nr = new float[4];
            new Transform(tr.scale, tr.ox, tr.oy).normRect(visW, visH, nr);
            // quad corners: BL, BR, TL, TR in SurfaceTexture space (v=0 bottom)
            float[] uvST = {
                    nr[0], 1f - nr[3],  nr[2], 1f - nr[3],
                    nr[0], 1f - nr[1],  nr[2], 1f - nr[1] };
            float halfSq = (float) MediaProcessor.OUT_SIZE / H;
            FloatBuffer posBg = floatBuffer(new float[]{ -1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f });
            FloatBuffer posFg = floatBuffer(new float[]{ -1f, -halfSq, 1f, -halfSq, -1f, halfSq, 1f, halfSq });
            FloatBuffer texBuf = floatBuffer(uvST);
            float[] stm = new float[16];
            float[] finalTex = new float[8];

            dec.start();
            enc.start();
            Log.i("InstantSpoofer", "transcode: started rot=" + rot + " dims=" + cw + "x" + ch + " audio=" + (af != null) + " rect=" + java.util.Arrays.toString(nr));

            MediaCodec.BufferInfo oinfo = new MediaCodec.BufferInfo();
            MediaCodec.BufferInfo einfo = new MediaCodec.BufferInfo();
            boolean inputDone = false, decEos = false, encDone = false;
            int framesDrawn = 0;
            drainEncoder(enc, mux, einfo, vTrack, muxStarted, false);

            while (!decEos) {
                if (!inputDone) {
                    int inIdx = dec.dequeueInputBuffer(0);
                    if (inIdx >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(inIdx);
                        int sz = ib == null ? -1 : vEx.readSampleData(ib, 0);
                        long pts = vEx.getSampleTime();
                        if (sz < 0 || (maxUs > 0 && pts > maxUs)) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            dec.queueInputBuffer(inIdx, 0, sz, pts, 0);
                            vEx.advance();
                        }
                    }
                }
                int outIdx = dec.dequeueOutputBuffer(oinfo, 5000);
                if (outIdx >= 0) {
                    boolean eos = (oinfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    if (oinfo.size > 0) {
                        long ptsNs = oinfo.presentationTimeUs * 1000L;
                        if (!encDone) encDone = drainEncoder(enc, mux, einfo, vTrack, muxStarted, false);
                        synchronized (frameLock) { frameAvail[0] = false; }
                        dec.releaseOutputBuffer(outIdx, true);
                        boolean got;
                        synchronized (frameLock) {
                            long start = System.currentTimeMillis();
                            while (!frameAvail[0] && System.currentTimeMillis() - start < 400) {
                                frameLock.wait(20);
                            }
                            got = frameAvail[0];
                        }
                        if (!got && framesDrawn < 3) Log.w("InstantSpoofer", "transcode: frameAvailable timeout at frame " + framesDrawn);
                        st.updateTexImage();
                        st.getTransformMatrix(stm);
                        for (int i = 0; i < 4; i++) {
                            float u = uvST[i * 2], v = uvST[i * 2 + 1];
                            finalTex[i * 2] = stm[0] * u + stm[4] * v + stm[12];
                            finalTex[i * 2 + 1] = stm[1] * u + stm[5] * v + stm[13];
                        }
                        texBuf.position(0);
                        texBuf.put(finalTex);
                        texBuf.position(0);
                        drawFrame(program, aPos, aTex, uTex, uDim, posBg, posFg, texBuf, texId);
                        EGLExt.eglPresentationTimeANDROID(display, esurf, ptsNs);
                        EGL14.eglSwapBuffers(display, esurf);
                        framesDrawn++;
                        if (framesDrawn % 60 == 0) Log.i("InstantSpoofer", "transcode: drawn=" + framesDrawn + " decEos=" + decEos);
                    } else {
                        dec.releaseOutputBuffer(outIdx, false);
                    }
                    if (eos) decEos = true;
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // decoder format known; nothing to do
                }
                if (!encDone) {
                    encDone = drainEncoder(enc, mux, einfo, vTrack, muxStarted, false);
                }
            }
            Log.i("InstantSpoofer", "transcode: decode loop done frames=" + framesDrawn + " decEos=" + decEos);
            try { enc.signalEndOfInputStream(); } catch (Throwable ignored) {}
            int guard = 0;
            while (!encDone && guard++ < 800) {
                encDone = drainEncoder(enc, mux, einfo, vTrack, muxStarted, true);
            }
            if (!muxStarted[0] || framesDrawn == 0) {
                if (err != null) err.append("no frames encoded");
                return false;
            }
            try { enc.stop(); enc.release(); } catch (Throwable ignored) {}
            enc = null;
            // copy audio samples (AAC only) after the video track
            if (aTrack >= 0 && aEx != null && at >= 0) {
                try {
                    aEx.selectTrack(at);
                    ByteBuffer ab = ByteBuffer.allocate(1 << 16);
                    MediaCodec.BufferInfo ai = new MediaCodec.BufferInfo();
                    while (true) {
                        int sz = aEx.readSampleData(ab, 0);
                        if (sz < 0) break;
                        long pts = aEx.getSampleTime();
                        if (maxUs > 0 && pts > maxUs) break;
                        ai.offset = 0;
                        ai.size = sz;
                        ai.presentationTimeUs = pts;
                        ai.flags = (aEx.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                                ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                        mux.writeSampleData(aTrack, ab, ai);
                        aEx.advance();
                    }
                } catch (Throwable ignored) {}
            }
            mux.stop();
            return out.length() > 0;
        } catch (Throwable t) {
            Log.w("InstantSpoofer", "transcode err: " + Log.getStackTraceString(t));
            if (err != null) err.append("transcode: ").append(t);
            return false;
        } finally {
            try { if (dec != null) { dec.stop(); dec.release(); } } catch (Throwable ignored) {}
            try { if (enc != null) { enc.stop(); enc.release(); } } catch (Throwable ignored) {}
            try { if (mux != null) mux.release(); } catch (Throwable ignored) {}
            try { if (decSurface != null) decSurface.release(); } catch (Throwable ignored) {}
            try { if (st != null) st.release(); } catch (Throwable ignored) {}
            try { if (vEx != null) vEx.release(); } catch (Throwable ignored) {}
            try { if (aEx != null) aEx.release(); } catch (Throwable ignored) {}
            try {
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                    if (esurf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, esurf);
                    if (ectx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, ectx);
                    EGL14.eglTerminate(display);
                }
            } catch (Throwable ignored) {}
        }
    }

    private static void drawFrame(int program, int aPos, int aTex, int uTex, int uDim,
                                  FloatBuffer posBg, FloatBuffer posFg, FloatBuffer texBuf, int texId) {
        GLES20.glViewport(0, 0, W, H);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId);
        GLES20.glUniform1i(uTex, 0);
        texBuf.position(0);
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, texBuf);
        GLES20.glEnableVertexAttribArray(aTex);
        GLES20.glEnableVertexAttribArray(aPos);
        // dimmed stretched backdrop
        posBg.position(0);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posBg);
        GLES20.glUniform1f(uDim, 0.30f);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        // crisp 1:1 square in the centre
        posFg.position(0);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posFg);
        GLES20.glUniform1f(uDim, 1.0f);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aTex);
    }

    private static boolean drainEncoder(MediaCodec enc, MediaMuxer mux, MediaCodec.BufferInfo info,
                                        int[] vTrack, boolean[] started, boolean eos) {
        int tries = 0;
        while (true) {
            int outIdx = enc.dequeueOutputBuffer(info, eos ? 10000 : 0);
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (eos && tries++ < 200) continue;
                return false;
            }
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!started[0]) {
                    try {
                        vTrack[0] = mux.addTrack(enc.getOutputFormat());
                        mux.start();
                        started[0] = true;
                    } catch (Throwable t) {
                        return false;
                    }
                }
                continue;
            }
            if (outIdx < 0) {
                if (eos && tries++ < 200) continue;
                return false;
            }
            if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                info.size = 0;
            }
            if (info.size > 0 && started[0]) {
                try {
                    ByteBuffer ob = enc.getOutputBuffer(outIdx);
                    if (ob != null) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        mux.writeSampleData(vTrack[0], ob, info);
                    }
                } catch (Throwable ignored) {}
            }
            enc.releaseOutputBuffer(outIdx, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return true;
            if (eos) continue;
            tries = 0;
        }
    }

    private static FloatBuffer floatBuffer(float[] data) {
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder());
        FloatBuffer fb = bb.asFloatBuffer();
        fb.put(data);
        fb.position(0);
        return fb;
    }

    private static int buildProgram() {
        int vs = loadShader(GLES20.GL_VERTEX_SHADER, VS);
        int fs = loadShader(GLES20.GL_FRAGMENT_SHADER, FS);
        if (vs == 0 || fs == 0) return 0;
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs);
        GLES20.glAttachShader(p, fs);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        GLES20.glDeleteShader(vs);
        GLES20.glDeleteShader(fs);
        return ok[0] == 1 ? p : 0;
    }

    private static int loadShader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        return ok[0] == 1 ? s : 0;
    }
}
