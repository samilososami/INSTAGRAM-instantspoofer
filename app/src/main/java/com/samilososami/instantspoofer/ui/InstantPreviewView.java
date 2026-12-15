package com.samilososami.instantspoofer.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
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

    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rf = new RectF();
    private final Rect srcInt = new Rect();
    private final float[] rect = new float[4];
    private final float density;
    private float radius;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    public InstantPreviewView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        radius = 32f * density;
        gridPaint.setColor(0x33FFFFFF);
        gridPaint.setStrokeWidth(Math.max(1f, 1f * density));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, 1f * density));
        borderPaint.setColor(0x1FFFFFFF);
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

    public void setCornerRadius(float px) {
        if (px > 0) {
            radius = px;
            invalidate();
        }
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
        clipPath.reset();
        rf.set(0, 0, w, h);
        clipPath.addRoundRect(rf, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawRect(0, 0, w, h, bgPaint);

        if (bitmap != null && !bitmap.isRecycled()) {
            transform.srcRect(iw, ih, rect);
            srcInt.set(
                    Math.max(0, Math.round(rect[0])),
                    Math.max(0, Math.round(rect[1])),
                    Math.min(bitmap.getWidth(), Math.round(rect[2])),
                    Math.min(bitmap.getHeight(), Math.round(rect[3])));
            if (srcInt.width() > 0 && srcInt.height() > 0) {
                canvas.drawBitmap(bitmap, srcInt, rf, bmpPaint);
            }
        }

        // thirds grid
        float x1 = w / 3f, x2 = 2 * w / 3f;
        float y1 = h / 3f, y2 = 2 * h / 3f;
        canvas.drawLine(x1, 0, x1, h, gridPaint);
        canvas.drawLine(x2, 0, x2, h, gridPaint);
        canvas.drawLine(0, y1, w, y1, gridPaint);
        canvas.drawLine(0, y2, w, y2, gridPaint);

        canvas.restore();
        canvas.drawRoundRect(rf, radius, radius, borderPaint);
    }
}
