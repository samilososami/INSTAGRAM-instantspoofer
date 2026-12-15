package com.samilososami.instantspoofer.hook;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.view.Surface;

import java.nio.ByteBuffer;

/** Decodes the media file in a loop straight onto an ImageReader-style Surface. */
class FeedThread extends Thread {
    private final String path;
    private final Surface surface;
    private volatile boolean running = true;

    FeedThread(String path, Surface surface) {
        super("is-feed");
        this.path = path;
        this.surface = surface;
        setDaemon(true);
    }

    void shutdown() {
        running = false;
        interrupt();
    }

    @Override
    public void run() {
        while (running) {
            if (!playOnce()) break;
        }
    }

    private boolean playOnce() {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec dec = null;
        try {
            ex.setDataSource(path);
            int vt = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    vt = i;
                    fmt = f;
                    break;
                }
            }
            if (vt < 0 || fmt == null) return false;
            ex.selectTrack(vt);
            dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
            dec.configure(fmt, surface, null, 0);
            dec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false, outputDone = false;
            long lastPtsUs = -1, lastWallNs = 0;
            while (running && !outputDone) {
                if (!inputDone) {
                    int inIdx = dec.dequeueInputBuffer(10000);
                    if (inIdx >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(inIdx);
                        int sz = ib == null ? -1 : ex.readSampleData(ib, 0);
                        if (sz < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            dec.queueInputBuffer(inIdx, 0, sz, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int outIdx = dec.dequeueOutputBuffer(info, 10000);
                if (outIdx >= 0) {
                    if (info.presentationTimeUs > 0 && lastPtsUs >= 0) {
                        long deltaUs = info.presentationTimeUs - lastPtsUs;
                        if (deltaUs > 0 && deltaUs < 250000) {
                            long wait = lastWallNs + deltaUs * 1000L - System.nanoTime();
                            if (wait > 0) Thread.sleep(wait / 1000000L, (int) (wait % 1000000L));
                        }
                    }
                    lastPtsUs = info.presentationTimeUs;
                    lastWallNs = System.nanoTime();
                    dec.releaseOutputBuffer(outIdx, true);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                }
            }
            return running;
        } catch (Throwable t) {
            return false;
        } finally {
            try { ex.release(); } catch (Throwable ignored) {}
            try {
                if (dec != null) {
                    dec.stop();
                    dec.release();
                }
            } catch (Throwable ignored) {}
        }
    }
}
