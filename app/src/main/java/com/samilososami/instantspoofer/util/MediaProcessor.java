package com.samilososami.instantspoofer.util;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Copies, probes and normalises the chosen media (60 s story trim + image -> mp4). */
public final class MediaProcessor {

    public static final long STORY_MAX_US = 60_000_000L;
    public static final int ENC_W = 720;
    public static final int ENC_H = 1280;

    private MediaProcessor() {}

    public static boolean copyUri(Context c, Uri uri, File dst) {
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(dst)) {
            if (in == null) return false;
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String kindOf(Context c, Uri uri, String fileName) {
        String mime = null;
        try {
            ContentResolver cr = c.getContentResolver();
            mime = cr.getType(uri);
        } catch (Throwable ignored) {}
        if (mime == null && fileName != null) {
            String l = fileName.toLowerCase();
            if (l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png")
                    || l.endsWith(".webp") || l.endsWith(".gif") || l.endsWith(".heic"))
                return "image";
            if (l.endsWith(".mp4") || l.endsWith(".mov") || l.endsWith(".mkv")
                    || l.endsWith(".webm") || l.endsWith(".3gp") || l.endsWith(".m4v"))
                return "video";
        }
        if (mime != null) {
            if (mime.startsWith("image/")) return "image";
            if (mime.startsWith("video/")) return "video";
        }
        return "image";
    }

    public static long videoDurationMs(String path) {
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(path);
            String v = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            r.release();
            return v == null ? 0 : Long.parseLong(v);
        } catch (Throwable e) {
            return 0;
        }
    }

    public static Bitmap frameAt(String path, long timeUs) {
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(path);
            Bitmap b = r.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            r.release();
            return b;
        } catch (Throwable e) {
            return null;
        }
    }

    public static Bitmap decodeScaled(String path, int maxDim) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int sample = 1;
            int big = Math.max(o.outWidth, o.outHeight);
            while (big / sample > maxDim * 2) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(path, o2);
            return b;
        } catch (Throwable e) {
            return null;
        }
    }

    public static Bitmap centerCrop(Bitmap src, int W, int H) {
        if (src == null) return null;
        float scale = Math.max((float) W / src.getWidth(), (float) H / src.getHeight());
        Matrix m = new Matrix();
        m.postScale(scale, scale);
        m.postTranslate((W - src.getWidth() * scale) / 2f, (H - src.getHeight() * scale) / 2f);
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(out);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        android.graphics.RectF dst = new android.graphics.RectF(0, 0, W, H);
        android.graphics.Rect srcR = new android.graphics.Rect(0, 0, src.getWidth(), src.getHeight());
        // manual centre-crop
        float srcAspect = (float) src.getWidth() / src.getHeight();
        float dstAspect = (float) W / H;
        int cw, ch;
        if (srcAspect > dstAspect) { ch = src.getHeight(); cw = (int) (ch * dstAspect); }
        else { cw = src.getWidth(); ch = (int) (cw / dstAspect); }
        int cx = (src.getWidth() - cw) / 2, cy = (src.getHeight() - ch) / 2;
        cv.drawBitmap(src, new android.graphics.Rect(cx, cy, cx + cw, cy + ch), dst, p);
        return out;
    }

    public static String formatDuration(long ms) {
        long s = Math.round(ms / 1000.0);
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }

    /** Normalises the source media into a playable mp4 ready for the virtual camera. */
    public static boolean normalize(File src, String kind, File out, StringBuilder info) {
        if ("image".equals(kind)) {
            boolean ok = imageToMp4(src, out);
            if (ok) info.append("Imagen · bucle continuo");
            return ok;
        }
        long durMs = videoDurationMs(src.getPath());
        boolean trim = durMs > 60_500;
        try {
            if (remuxToMp4(src, out, trim ? STORY_MAX_US : 0)) {
                if (trim) info.append("Recortado automáticamente a 1:00");
                else info.append("Vídeo · ").append(formatDuration(durMs));
                return true;
            }
        } catch (Throwable ignored) {}
        try {
            if (!trim) {
                try (InputStream in = new java.io.FileInputStream(src);
                     FileOutputStream fo = new FileOutputStream(out)) {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                }
                info.append("Vídeo · ").append(formatDuration(durMs));
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean remuxToMp4(File src, File out, long maxUs) {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer mux = null;
        MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
        try {
            ex.setDataSource(src.getPath());
            int n = ex.getTrackCount();
            int[] map = new int[n];
            Arrays.fill(map, -1);
            mux = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            boolean video = false, audio = false;
            for (int i = 0; i < n; i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/") && !video) {
                    map[i] = mux.addTrack(f);
                    video = true;
                } else if (mime.startsWith("audio/") && !audio) {
                    map[i] = mux.addTrack(f);
                    audio = true;
                }
            }
            if (!video) return false;
            mux.start();
            ByteBuffer buf = ByteBuffer.allocate(4 * 1024 * 1024);
            while (true) {
                int tr = ex.getSampleTrackIndex();
                if (tr < 0) break;
                long t = ex.getSampleTime();
                if (t < 0) break;
                if (maxUs > 0 && t > maxUs) break;
                int m = map[tr];
                if (m < 0) { ex.advance(); continue; }
                int size = ex.readSampleData(buf, 0);
                if (size < 0) break;
                bi.offset = 0;
                bi.size = size;
                bi.presentationTimeUs = t;
                bi.flags = ex.getSampleFlags();
                mux.writeSampleData(m, buf, bi);
                ex.advance();
            }
            mux.stop();
            return out.length() > 0;
        } catch (Throwable e) {
            return false;
        } finally {
            try { ex.release(); } catch (Throwable ignored) {}
            try { if (mux != null) mux.release(); } catch (Throwable ignored) {}
        }
    }

    private static boolean imageToMp4(File src, File out) {
        Bitmap raw = decodeScaled(src.getPath(), 2048);
        if (raw == null) return false;
        Bitmap bmp = centerCrop(raw, ENC_W, ENC_H);
        if (bmp == null) return false;
        MediaCodec enc = null;
        MediaMuxer mux = null;
        try {
            enc = MediaCodec.createEncoderByType("video/avc");
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", ENC_W, ENC_H);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            enc.start();
            mux = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int track = -1;
            boolean started = false, eosQueued = false, done = false;
            int frames = 30, submitted = 0;
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            long timeoutUs = 10000;
            int[] argb = new int[ENC_W * ENC_H];
            bmp.getPixels(argb, 0, ENC_W, 0, 0, ENC_W, ENC_H);
            while (!done) {
                if (!eosQueued) {
                    int inIdx = enc.dequeueInputBuffer(timeoutUs);
                    if (inIdx >= 0) {
                        if (submitted < frames) {
                            Image img = enc.getInputImage(inIdx);
                            if (img == null) return false;
                            fillYuv(img, argb);
                            enc.queueInputBuffer(inIdx, 0, ENC_W * ENC_H * 3 / 2, submitted * 33333L, 0);
                            submitted++;
                        } else {
                            enc.queueInputBuffer(inIdx, 0, 0, frames * 33333L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            eosQueued = true;
                        }
                    }
                }
                int outIdx = enc.dequeueOutputBuffer(bi, timeoutUs);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = mux.addTrack(enc.getOutputFormat());
                    mux.start();
                    started = true;
                } else if (outIdx >= 0) {
                    if (started && (bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bi.size > 0) {
                        ByteBuffer ob = enc.getOutputBuffer(outIdx);
                        if (ob != null) {
                            ob.position(bi.offset);
                            ob.limit(bi.offset + bi.size);
                            mux.writeSampleData(track, ob, bi);
                        }
                    }
                    enc.releaseOutputBuffer(outIdx, false);
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) done = true;
                }
            }
            mux.stop();
            return out.length() > 0;
        } catch (Throwable e) {
            return false;
        } finally {
            try { if (enc != null) { enc.stop(); enc.release(); } } catch (Throwable ignored) {}
            try { if (mux != null) mux.release(); } catch (Throwable ignored) {}
        }
    }

    private static void fillYuv(Image img, int[] argb) {
        int w = img.getWidth(), h = img.getHeight();
        Image.Plane[] planes = img.getPlanes();
        ByteBuffer yb = planes[0].getBuffer();
        int yStride = planes[0].getRowStride(), yPix = planes[0].getPixelStride();
        ByteBuffer ub = planes[1].getBuffer();
        int uStride = planes[1].getRowStride(), uPix = planes[1].getPixelStride();
        ByteBuffer vb = planes[2].getBuffer();
        int vStride = planes[2].getRowStride(), vPix = planes[2].getPixelStride();
        int cw = w / 2, ch = h / 2;
        for (int row = 0; row < h; row++) {
            int base = row * w;
            for (int col = 0; col < w; col++) {
                int p = argb[base + col];
                int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
                int y = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                yb.put(row * yStride + col * yPix, (byte) Math.max(16, Math.min(235, y)));
            }
        }
        for (int row = 0; row < ch; row++) {
            for (int col = 0; col < cw; col++) {
                int p00 = argb[(row * 2) * w + col * 2];
                int p10 = argb[(row * 2) * w + Math.min(w - 1, col * 2 + 1)];
                int p01 = argb[Math.min(h - 1, row * 2 + 1) * w + col * 2];
                int p11 = argb[Math.min(h - 1, row * 2 + 1) * w + Math.min(w - 1, col * 2 + 1)];
                int r = (((p00 >> 16) & 0xff) + ((p10 >> 16) & 0xff) + ((p01 >> 16) & 0xff) + ((p11 >> 16) & 0xff)) / 4;
                int g = (((p00 >> 8) & 0xff) + ((p10 >> 8) & 0xff) + ((p01 >> 8) & 0xff) + ((p11 >> 8) & 0xff)) / 4;
                int b = ((p00 & 0xff) + (p10 & 0xff) + (p01 & 0xff) + (p11 & 0xff)) / 4;
                int u = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
                int v = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
                ub.put(row * uStride + col * uPix, (byte) Math.max(16, Math.min(240, u)));
                vb.put(row * vStride + col * vPix, (byte) Math.max(16, Math.min(240, v)));
            }
        }
    }
}
