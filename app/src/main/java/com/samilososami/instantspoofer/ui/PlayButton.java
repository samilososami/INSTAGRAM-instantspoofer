package com.samilososami.instantspoofer.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Circular gradient play / stop button. */
public class PlayButton extends View {
    private static final int[] PLAY_COLORS = { 0xFFFFB000, 0xFFFF0069, 0xFFD300C5, 0xFF7638FA };
    private static final int[] STOP_COLORS = { 0xFFFF5F6D, 0xFFED4956, 0xFFC13584 };

    private boolean active = false;
    private boolean available = true;
    private float pulse = 0f;
    private float cx, cy, r;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path triangle = new Path();
    private final float density;
    private ValueAnimator pulseAnim;

    public PlayButton(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        setClickable(true);
        setFocusable(true);
        icon.setColor(0xFFFFFFFF);
        icon.setStrokeJoin(Paint.Join.ROUND);
        icon.setStrokeCap(Paint.Cap.ROUND);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2f * density);
        ring.setColor(0xFFED4956);
    }

    public void setActive(boolean a) {
        if (active == a) return;
        active = a;
        updateShader();
        if (active) startPulse(); else stopPulse();
        invalidate();
    }

    public boolean isActive() {
        return active;
    }

    public void setAvailable(boolean a) {
        if (available == a) return;
        available = a;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cx = w / 2f;
        cy = h / 2f;
        r = Math.min(w, h) / 2f - 5f * density;
        updateShader();
    }

    private void updateShader() {
        if (r <= 0) return;
        int[] colors = active ? STOP_COLORS : PLAY_COLORS;
        fill.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r, colors, null, Shader.TileMode.CLAMP));
    }

    private void startPulse() {
        if (pulseAnim != null) return;
        pulseAnim = ValueAnimator.ofFloat(0f, 1f);
        pulseAnim.setDuration(1100);
        pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnim.setRepeatMode(ValueAnimator.RESTART);
        pulseAnim.setInterpolator(new DecelerateInterpolator());
        pulseAnim.addUpdateListener(a -> {
            pulse = (float) a.getAnimatedValue();
            invalidate();
        });
        pulseAnim.start();
    }

    private void stopPulse() {
        if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
        }
        pulse = 0f;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (active) startPulse();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopPulse();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (r <= 0) return;
        if (!available) {
            fill.setShader(null);
            fill.setColor(0xFF1B1B1E);
            canvas.drawCircle(cx, cy, r, fill);
            ring.setColor(0xFF2E2E33);
            ring.setAlpha(255);
            ring.setStrokeWidth(1.5f * density);
            canvas.drawCircle(cx, cy, r - 0.75f * density, ring);
            icon.setColor(0x99FFFFFF);
        } else {
            updateShader();
            fill.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                    active ? STOP_COLORS : PLAY_COLORS, null, Shader.TileMode.CLAMP));
            if (active) {
                ring.setColor(0xFFED4956);
                ring.setStrokeWidth(2f * density);
                ring.setAlpha((int) (130 * (1f - pulse)));
                float rr = r + 4f * density + pulse * 12f * density;
                canvas.drawCircle(cx, cy, rr, ring);
            }
            canvas.drawCircle(cx, cy, r, fill);
            icon.setColor(0xFFFFFFFF);
        }
        if (!active) {
            float s = r * 0.36f;
            float ox = r * 0.03f;
            float halfW = s * 0.82f;
            triangle.reset();
            triangle.moveTo(cx - halfW + ox, cy - s);
            triangle.lineTo(cx - halfW + ox, cy + s);
            triangle.lineTo(cx + halfW + ox, cy);
            triangle.close();
            icon.setStyle(Paint.Style.FILL_AND_STROKE);
            icon.setStrokeWidth(6f * density);
            canvas.drawPath(triangle, icon);
        } else {
            float half = r * 0.33f;
            rect.set(cx - half, cy - half, cx + half, cy + half);
            icon.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(rect, 6f * density, 6f * density, icon);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start();
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            animate().scaleX(1f).scaleY(1f).setDuration(140).start();
        }
        return super.onTouchEvent(event);
    }
}
