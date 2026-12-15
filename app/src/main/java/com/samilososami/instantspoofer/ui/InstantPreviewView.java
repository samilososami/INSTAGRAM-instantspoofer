package com.samilososami.instantspoofer.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import com.samilososami.instantspoofer.util.Transform;

/** Rounded 1:1 square preview with thirds grid, corner marks and pinch/pan gestures. */
public class InstantPreviewView extends View {

    public interface Listener {
        void onTap();
        void onTransformChanged();
    }

    private Bitmap bitmap;
    private float iw = 1f, ih = 1f;
    private final Transform transform = new Transform();
    private Listener listener;

    /** Superellipse exponent measured from Instagram Instants' viewfinder (n = 3.4). */
    private static final float SQUIRCLE_N = 3.4f;
    private static final int[] RING_COLORS = { 0xFFFFD600, 0xFFFF7A00, 0xFFFF0069, 0xFFD300C5, 0xFF7638FA };

    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final RectF dst = new RectF();
    private Path outerPath;
    private Path innerPath;
    private final Rect srcInt = new Rect();
    private final float[] rect = new float[4];
    private final float density;
    private float ringWidth;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    public InstantPreviewView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        ringWidth = 5f * density;
        bgPaint.setColor(0xFF0E0E10);

        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                if (bitmap == null || getWidth() == 0) return false;
                float ns = Transform.clampScale(transform.scale * d.getScaleFactor());
                if (ns == transform.scale) return true;
                float fx = d.getFocusX() / getWidth();
                float fy = d.getFocusY() / getHeight();
                float ratio = ns / transform.scale;
                transform.ox = (fx - 0.5f) - ratio * (fx - 0.5f - transform.ox);
                transform.oy = (fy - 0.5f) - ratio * (fy - 0.5f - transform.oy);
                transform.scale = ns;
                transform.clampFor(iw, ih);
                invalidate();
                return true;
            }
        });
        scaleDetector.setQuickScaleEnabled(false);

        gestureDetector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
                if (bitmap == null || getWidth() == 0) return false;
                if (e2.getPointerCount() > 1 || scaleDetector.isInProgress()) return false;
                transform.ox += -distanceX / getWidth();
                transform.oy += -distanceY / getHeight();
                transform.clampFor(iw, ih);
                invalidate();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (listener != null) listener.onTap();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (bitmap != null) {
                    transform.reset();
                    invalidate();
                    if (listener != null) listener.onTransformChanged();
                }
                return true;
            }
        });
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setRingWidth(float px) {
        if (px >= 0) {
            ringWidth = px;
            outerPath = null;
            innerPath = null;
            invalidate();
        }
    }

    private void ensurePaths() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (outerPath == null) {
            float r = Math.min(ringWidth, Math.min(w, h) / 4f);
            outerPath = squirclePath(0f, 0f, w, h, SQUIRCLE_N);
            innerPath = squirclePath(r, r, w - r, h - r, SQUIRCLE_N);
            ringPaint.setShader(new LinearGradient(0f, 0f, w, h, RING_COLORS, null, Shader.TileMode.CLAMP));
            dst.set(r, r, w - r, h - r);
        }
    }

    private static Path squirclePath(float l, float t, float r, float b, float n) {
        float cx = (l + r) / 2f, cy = (t + b) / 2f;
        float a = (r - l) / 2f, h = (b - t) / 2f;
        Path p = new Path();
        int steps = 720;
        float exp = 2f / n;
        for (int i = 0; i <= steps; i++) {
            double ang = 2.0 * Math.PI * i / steps;
            double c = Math.cos(ang), s = Math.sin(ang);
            float x = cx + a * (float) (Math.signum(c) * Math.pow(Math.abs(c), exp));
            float y = cy + h * (float) (Math.signum(s) * Math.pow(Math.abs(s), exp));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        outerPath = null;
        innerPath = null;
    }

    public void setMedia(Bitmap b, Transform t) {
        bitmap = b;
        if (b != null) {
            iw = b.getWidth();
            ih = b.getHeight();
        }
        if (t != null) {
            transform.scale = Transform.clampScale(t.scale);
            transform.ox = t.ox;
            transform.oy = t.oy;
        } else {
            transform.reset();
        }
        transform.clampFor(iw, ih);
        invalidate();
    }

    public void clear() {
        bitmap = null;
        transform.reset();
        invalidate();
    }

    public boolean hasMedia() {
        return bitmap != null;
    }

    public Transform getTransform() {
        return new Transform(transform.scale, transform.ox, transform.oy);
    }

    public void applyTransform(Transform t) {
        if (t == null) return;
        transform.scale = Transform.clampScale(t.scale);
        transform.ox = t.ox;
        transform.oy = t.oy;
        transform.clampFor(iw, ih);
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            if (listener != null && bitmap != null) listener.onTransformChanged();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        ensurePaths();
        // gradient ring clipped to the squircle silhouette
        canvas.save();
        canvas.clipPath(outerPath);
        canvas.drawRect(0, 0, w, h, ringPaint);
        canvas.restore();
        // media clipped to the inner squircle
        canvas.save();
        canvas.clipPath(innerPath);
        canvas.drawRect(0, 0, w, h, bgPaint);
        if (bitmap != null && !bitmap.isRecycled()) {
            transform.srcRect(iw, ih, rect);
            srcInt.set(
                    Math.max(0, Math.round(rect[0])),
                    Math.max(0, Math.round(rect[1])),
                    Math.min(bitmap.getWidth(), Math.round(rect[2])),
                    Math.min(bitmap.getHeight(), Math.round(rect[3])));
            if (srcInt.width() > 0 && srcInt.height() > 0) {
                canvas.drawBitmap(bitmap, srcInt, dst, bmpPaint);
            }
        }
        canvas.restore();
    }
}
