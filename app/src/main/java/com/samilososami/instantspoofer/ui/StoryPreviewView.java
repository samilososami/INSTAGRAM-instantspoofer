package com.samilososami.instantspoofer.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

/** Rounded 9:16 story-shaped preview with rule-of-thirds grid and a format badge. */
public class StoryPreviewView extends View {
    private Bitmap bitmap;
    private String badge = "";
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rf = new RectF();
    private float radius;

    public StoryPreviewView(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        radius = 26f * d;
        gridPaint.setColor(0x66FFFFFF);
        gridPaint.setStrokeWidth(Math.max(1f, 0.8f * d));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, 1f * d));
        borderPaint.setColor(0xFF262626);
        chipPaint.setColor(0xCC0A0A0A);
        chipStroke.setStyle(Paint.Style.STROKE);
        chipStroke.setStrokeWidth(Math.max(1f, 1f * d));
        chipStroke.setColor(0x55FFFFFF);
        chipText.setColor(Color.WHITE);
        chipText.setTypeface(Ui.MEDIUM);
        chipText.setTextSize(11f * d);
        chipText.setLetterSpacing(0.08f);
        bgPaint.setColor(0xFF121212);
    }

    public void setMedia(Bitmap b, String badgeText) {
        bitmap = b;
        badge = badgeText == null ? "" : badgeText;
        invalidate();
    }

    public void clear() {
        bitmap = null;
        badge = "";
        invalidate();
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
            int bw = bitmap.getWidth(), bh = bitmap.getHeight();
            int cw, ch;
            float srcAspect = (float) bw / bh, dstAspect = (float) w / h;
            if (srcAspect > dstAspect) { ch = bh; cw = (int) (bh * dstAspect); }
            else { cw = bw; ch = (int) (bw / dstAspect); }
            int cx = (bw - cw) / 2, cy = (bh - ch) / 2;
            canvas.drawBitmap(bitmap, new Rect(cx, cy, cx + cw, cy + ch), new Rect(0, 0, w, h), bmpPaint);
        }
        // rule-of-thirds story grid
        float d = getResources().getDisplayMetrics().density;
        float[] gx = {w / 3f, 2 * w / 3f}, gy = {h / 3f, 2 * h / 3f};
        for (float x : gx) canvas.drawLine(x, 0, x, h, gridPaint);
        for (float y : gy) canvas.drawLine(0, y, w, y, gridPaint);
        // corner marks
        float m = 12 * d, len = 14 * d, sw = 2 * d;
        Paint mark = gridPaint;
        mark.setStrokeWidth(sw);
        mark.setColor(0xCCFFFFFF);
        canvas.drawLine(m, m, m + len, m, mark);
        canvas.drawLine(m, m, m, m + len, mark);
        canvas.drawLine(w - m, m, w - m - len, m, mark);
        canvas.drawLine(w - m, m, w - m, m + len, mark);
        canvas.drawLine(m, h - m, m + len, h - m, mark);
        canvas.drawLine(m, h - m, m, h - m - len, mark);
        canvas.drawLine(w - m, h - m, w - m - len, h - m, mark);
        canvas.drawLine(w - m, h - m, w - m, h - m - len, mark);
        mark.setColor(0x66FFFFFF);
        mark.setStrokeWidth(Math.max(1f, 0.8f * d));
        if (bitmap != null && !badge.isEmpty()) {
            float padH = 10 * d, padV = 6 * d;
            chipText.setTextSize(11 * d);
            float tw = chipText.measureText(badge);
            Paint.FontMetrics fm = chipText.getFontMetrics();
            float th = fm.descent - fm.ascent;
            float left = 12 * d, top = 12 * d;
            RectF chip = new RectF(left, top, left + tw + padH * 2, top + th + padV * 2);
            canvas.drawRoundRect(chip, 999 * d, 999 * d, chipPaint);
            canvas.drawRoundRect(chip, 999 * d, 999 * d, chipStroke);
            canvas.drawText(badge, left + padH, top + padV - fm.ascent, chipText);
        }
        canvas.restore();
        canvas.drawRoundRect(rf, radius, radius, borderPaint);
    }
}
