package com.samilososami.instantspoofer.util;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.BitmapShader;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.ExifInterface;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import android.util.Log;

/** Copies, probes and normalises the chosen media into a 1080x1440 H.264 mp4 for Instagram's camera surface. */
public final class MediaProcessor {

    public static final long STORY_MAX_US = 60_000_000L;
    public static final int OUT_SIZE = 720;
    // Instagram's Instants preview surface is 1080x1440 (3:4) and its rounded viewport is the central
    // 990x866.  Export at that 3:4 size so MediaPlayer doesn't stretch the video (a 9:16 frame got
    // squashed vertically), with the 1:1 crop at SQUARE_SIZE x SQUARE_SIZE centred in the viewport.
    public static final int FRAME_W = 1080;
    public static final int FRAME_H = 1440;
    public static final int SQUARE_SIZE = 866;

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

    /** Representative video frame (already upright on modern Android). */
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

    /** Decodes a scaled-down, upright bitmap (EXIF orientation applied). */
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
            return applyExif(path, b);
        } catch (Throwable e) {
            return null;
        }
    }

    private static Bitmap applyExif(String path, Bitmap b) {
        if (b == null) return null;
        try {
            ExifInterface ex = new ExifInterface(path);
            int ori = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            Matrix m = new Matrix();
            switch (ori) {
                case ExifInterface.ORIENTATION_ROTATE_90: m.postRotate(90); break;
                case ExifInterface.ORIENTATION_ROTATE_180: m.postRotate(180); break;
                case ExifInterface.ORIENTATION_ROTATE_270: m.postRotate(270); break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.postScale(-1f, 1f); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: m.postScale(1f, -1f); break;
                case ExifInterface.ORIENTATION_TRANSPOSE: m.postRotate(90); m.postScale(-1f, 1f); break;
                case ExifInterface.ORIENTATION_TRANSVERSE: m.postRotate(270); m.postScale(-1f, 1f); break;
                default: return b;
            }
            Bitmap out = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (out != b) b.recycle();
            return out;
        } catch (Throwable t) {
            return b;
        }
    }

    public static String formatDuration(long ms) {
        long s = Math.round(ms / 1000.0);
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }

    /** Renders the 3:4 frame (1080x1440) whose centred 866px square matches the transform. */
    public static Bitmap renderFrameImage(File src, Transform tr) {
        Bitmap raw = null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(src.getAbsolutePath(), o);
            int sample = 1;
            int big = Math.max(o.outWidth, o.outHeight);
            while (big / sample > 4096) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            raw = applyExif(src.getAbsolutePath(), BitmapFactory.decodeFile(src.getAbsolutePath(), o2));
            if (raw == null) return null;
            float iw = raw.getWidth(), ih = raw.getHeight();
            float[] r = new float[4];
            new Transform(tr.scale, tr.ox, tr.oy).srcRect(iw, ih, r);
            float vis = Math.max(1f, r[2] - r[0]);
            float cx = (r[0] + r[2]) / 2f;
            float cy = (r[1] + r[3]) / 2f;
            Bitmap out = Bitmap.createBitmap(FRAME_W, FRAME_H, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(out);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            BitmapShader sh = new BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float scale = SQUARE_SIZE / vis;
            m.setScale(scale, scale);
            m.postTranslate(FRAME_W / 2f - cx * scale, FRAME_H / 2f - cy * scale);
            sh.setLocalMatrix(m);
            p.setShader(sh);
            cv.drawRect(0, 0, FRAME_W, FRAME_H, p);
            return out;
        } catch (Throwable e) {
            return null;
        } finally {
            if (raw != null) try { raw.recycle(); } catch (Throwable ignored) {}
        }
    }

    /** Normalises the source media into a square mp4 ready for the virtual camera. */
    public static boolean normalize(Context ctx, File src, String kind, File out, Transform tr, StringBuilder err) {
        try { if (out.exists()) out.delete(); } catch (Throwable ignored) {}
        if ("image".equals(kind)) {
            Bitmap frame = renderFrameImage(src, tr);
            if (frame == null) {
                if (err != null) err.append("decode image failed");
                return false;
            }
            boolean ok = imageToMp4(frame, out);
            if (!ok && err != null) err.append("encode image failed");
            return ok;
        }
        long durMs = videoDurationMs(src.getPath());
        boolean trim = durMs > 60_500;
        long maxUs = trim ? STORY_MAX_US : 0L;
        Transform t = new Transform(tr.scale, tr.ox, tr.oy);
        boolean identity = t.isIdentity();
        try {
            long t0 = System.currentTimeMillis();
            boolean tok = VideoTranscoder.transcode(src, out, maxUs, t, err);
            Log.i("InstantSpoofer", "normalize: transcode ok=" + tok + " size=" + out.length() + " ms=" + (System.currentTimeMillis() - t0) + " err=" + err);
            if (tok && out.length() > 0) return true;
        } catch (Throwable e) {
            if (err != null) err.append("transcode err ").append(e).append("; ");
        }
        if (identity && !trim) {
            try (InputStream in = new FileInputStream(src); FileOutputStream fo = new FileOutputStream(out)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                return out.length() > 0;
            } catch (Throwable ignored) {}
        }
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
            for (int i = 0; i < n; i++) {
                if (map[i] >= 0) ex.selectTrack(i);
            }
            mux.start();
            ByteBuffer buf = ByteBuffer.allocate(16 * 1024 * 1024);
            long lastPts = -1;
            int videoSamples = 0;
            int videoTrack = -1;
            for (int i = 0; i < n; i++) {
                String mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) { videoTrack = i; break; }
            }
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
                bi.presentationTimeUs = Math.max(t, lastPts);
                bi.flags = (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                        ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                lastPts = bi.presentationTimeUs;
                mux.writeSampleData(m, buf, bi);
                if (tr == videoTrack) videoSamples++;
                ex.advance();
            }
            if (videoSamples == 0) return false;
            mux.stop();
            return out.length() > 0;
        } catch (Throwable e) {
            Log.w("InstantSpoofer", "remux failed: " + Log.getStackTraceString(e));
            return false;
        } finally {
            try { ex.release(); } catch (Throwable ignored) {}
            try { if (mux != null) mux.release(); } catch (Throwable ignored) {}
        }
    }

    private static boolean imageToMp4(Bitmap bmp, File out) {
        MediaCodec enc = null;
        MediaMuxer mux = null;
        try {
            int W = FRAME_W, H = FRAME_H;
            enc = MediaCodec.createEncoderByType("video/avc");
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", W, H);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 3_000_000);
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
            int[] argb = new int[W * H];
            bmp.getPixels(argb, 0, W, 0, 0, W, H);
            while (!done) {
                if (!eosQueued) {
                    int inIdx = enc.dequeueInputBuffer(timeoutUs);
                    if (inIdx >= 0) {
                        if (submitted < frames) {
                            Image img = enc.getInputImage(inIdx);
                            if (img == null) return false;
                            fillYuv(img, argb);
                            enc.queueInputBuffer(inIdx, 0, W * H * 3 / 2, submitted * 33333L, 0);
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

    /** Fallback square thumbnail when a video frame cannot be decoded. */
    public static Bitmap placeholderBitmap() {
        int S = OUT_SIZE;
        Bitmap b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(0xFF151517);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(14f);
        android.graphics.Path tri = new android.graphics.Path();
        tri.moveTo(S * 0.41f, S * 0.33f);
        tri.lineTo(S * 0.41f, S * 0.67f);
        tri.lineTo(S * 0.69f, S * 0.50f);
        tri.close();
        cv.drawPath(tri, p);
        return b;
    }
}
