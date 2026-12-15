package com.samilososami.instantspoofer.hook;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.Surface;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XposedBridge;

/**
 * Per-process state of the virtual camera inside the target app:
 * config polling, the dummy camera Surface, and the real app surfaces we feed with media.
 */
public final class HookState {
    public static final String TAG = "InstantSpoofer";
    private static final String DIR_NAME = "instantspoofer";
    private static final String CONFIG_FILE = "config.json";

    private static volatile Context appContext;
    private static volatile File configDir;
    private static volatile boolean started = false;

    private static volatile Surface virtualSurface;
    private static volatile SurfaceTexture virtualSurfaceTexture;

    static final List<Surface> previewSurfaces = new ArrayList<>();
    static final List<Surface> readerSurfaces = new ArrayList<>();
    static volatile int imageReaderFormat = ImageFormat.PRIVATE;

    private static final List<MediaPlayer> players = new ArrayList<>();
    private static final List<FeedThread> feeders = new ArrayList<>();
    static volatile boolean playing = false;
    static volatile boolean active = false;
    static volatile String mediaPath = null;
    static volatile String playingMedia = null;
    static final Object lock = new Object();

    private HookState() {}

    public static void log(String msg) {
        try {
            XposedBridge.log("[InstantSpoofer] " + msg);
        } catch (Throwable ignored) {}
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {}
    }

    public static void init(Context ctx) {
        if (started) return;
        synchronized (lock) {
            if (started) return;
            started = true;
        }
        Context app = ctx.getApplicationContext();
        appContext = app != null ? app : ctx;
        try {
            configDir = new File(appContext.getFilesDir(), DIR_NAME);
        } catch (Throwable t) {
            configDir = null;
        }
        log("init in " + appContext.getPackageName() + " configDir=" + configDir);
        Thread t = new Thread(HookState::pollLoop, "is-spoofer-poll");
        t.setDaemon(true);
        t.start();
    }

    public static boolean isActive() {
        return active;
    }

    public static Surface virtualSurface() {
        synchronized (lock) {
            if (virtualSurface == null) {
                try {
                    virtualSurfaceTexture = new SurfaceTexture(15);
                    virtualSurfaceTexture.setDefaultBufferSize(1280, 720);
                    virtualSurface = new Surface(virtualSurfaceTexture);
                    log("virtual surface created");
                } catch (Throwable t) {
                    log("virtualSurface err " + Log.getStackTraceString(t));
                }
            }
            return virtualSurface;
        }
    }

    public static void recordSurface(Surface s) {
        if (!active || s == null || s == virtualSurface) return;
        boolean changed = false;
        boolean reader;
        try {
            reader = s.toString().contains("Surface(name=null)");
        } catch (Throwable t) {
            reader = false;
        }
        synchronized (lock) {
            if (reader) {
                if (!readerSurfaces.contains(s)) {
                    if (readerSurfaces.size() >= 2) readerSurfaces.remove(0);
                    readerSurfaces.add(s);
                    changed = true;
                }
            } else {
                if (previewSurfaces.isEmpty() || previewSurfaces.get(0) != s) {
                    previewSurfaces.clear();
                    previewSurfaces.add(s);
                    changed = true;
                }
            }
        }
        if (changed) {
            log("recorded " + (reader ? "reader" : "preview") + " surface");
            if (active) restartPlayback();
        }
    }

    public static void removeSurface(Surface s) {
        if (s == null || s == virtualSurface) return;
        synchronized (lock) {
            previewSurfaces.remove(s);
            readerSurfaces.remove(s);
        }
    }

    public static void ensurePlayback() {
        synchronized (lock) {
            if (!active || mediaPath == null) return;
            if (playing && mediaPath.equals(playingMedia)) return;
            stopPlaybackLocked();
            startPlaybackLocked();
        }
    }

    public static void restartPlayback() {
        synchronized (lock) {
            stopPlaybackLocked();
            if (active) startPlaybackLocked();
        }
    }

    private static void startPlaybackLocked() {
        final String path = mediaPath;
        if (path == null || path.isEmpty()) return;
        List<Surface> pv = new ArrayList<>(previewSurfaces);
        List<Surface> rd = new ArrayList<>(readerSurfaces);
        if (pv.isEmpty() && rd.isEmpty()) return;
        int count = 0;
        for (Surface s : pv) {
            try {
                MediaPlayer mp = new MediaPlayer();
                mp.setDataSource(path);
                mp.setSurface(s);
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                mp.setOnPreparedListener(MediaPlayer::start);
                mp.setOnErrorListener((m, what, extra) -> {
                    log("MediaPlayer error " + what + "/" + extra);
                    try { m.release(); } catch (Throwable ignored) {}
                    return true;
                });
                mp.prepareAsync();
                players.add(mp);
                count++;
            } catch (Throwable t) {
                log("MediaPlayer setup err " + t);
            }
        }
        for (Surface s : rd) {
            try {
                FeedThread ft = new FeedThread(path, s);
                ft.start();
                feeders.add(ft);
                count++;
            } catch (Throwable t) {
                log("FeedThread err " + t);
            }
        }
        if (count > 0) {
            playing = true;
            playingMedia = path;
        }
        log("playback start: preview=" + pv.size() + " readers=" + rd.size() + " count=" + count);
    }

    private static void stopPlaybackLocked() {
        for (MediaPlayer mp : players) {
            try { mp.stop(); } catch (Throwable ignored) {}
            try { mp.release(); } catch (Throwable ignored) {}
        }
        players.clear();
        for (FeedThread ft : feeders) {
            try { ft.shutdown(); } catch (Throwable ignored) {}
        }
        feeders.clear();
        playing = false;
        playingMedia = null;
    }

    private static void pollLoop() {
        while (true) {
            try {
                reloadConfig();
                Thread.sleep(600);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                log("poll err " + t);
            }
        }
    }

    private static String readAll(File f) throws Exception {
        byte[] buf = new byte[4096];
        int n;
        try (FileInputStream in = new FileInputStream(f)) {
            n = in.read(buf);
        }
        return n <= 0 ? "" : new String(buf, 0, n, "UTF-8");
    }

    private static void reloadConfig() {
        if (configDir == null) return;
        boolean nowActive = false;
        String nowMedia = null;
        try {
            File f = new File(configDir, CONFIG_FILE);
            if (f.exists()) {
                JSONObject o = new JSONObject(readAll(f));
                nowActive = o.optBoolean("active", false);
                String m = o.optString("media", "");
                if (!m.isEmpty()) nowMedia = m;
            }
        } catch (Throwable t) {
            nowActive = false;
        }
        synchronized (lock) {
            boolean changed = (nowActive != active) || (nowMedia != null && !nowMedia.equals(mediaPath));
            active = nowActive;
            if (nowMedia != null) mediaPath = nowMedia;
            if (!active) {
                if (playing) {
                    log("config inactive -> stop");
                    stopPlaybackLocked();
                }
            } else if (changed) {
                log("config active media=" + mediaPath);
                stopPlaybackLocked();
                startPlaybackLocked();
            } else if (!playing) {
                startPlaybackLocked();
            }
        }
    }
}
