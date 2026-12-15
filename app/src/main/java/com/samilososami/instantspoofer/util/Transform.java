package com.samilososami.instantspoofer.util;

/**
 * Square-crop transform shared by the preview and the media processor.
 * scale >= 1; ox / oy are the image-centre offsets in square-side units.
 */
public final class Transform {
    public static final float MIN_SCALE = 1f;
    public static final float MAX_SCALE = 5f;
    public float scale = 1f;
    public float ox = 0f;
    public float oy = 0f;

    public Transform() {}

    public Transform(float scale, float ox, float oy) {
        this.scale = clampScale(scale);
        this.ox = ox;
        this.oy = oy;
    }

    public static float clampScale(float s) {
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
    }

    public boolean isIdentity() {
        return scale <= 1.0005f && Math.abs(ox) < 0.0005f && Math.abs(oy) < 0.0005f;
    }

    public void reset() {
        scale = 1f;
        ox = 0f;
        oy = 0f;
    }

    private static float clampF(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public void clampFor(float iw, float ih) {
        if (iw <= 0 || ih <= 0) return;
        float b = 1f / Math.min(iw, ih);
        float maxX = Math.max(0f, (iw * b * scale - 1f) / 2f);
        float maxY = Math.max(0f, (ih * b * scale - 1f) / 2f);
        ox = clampF(ox, -maxX, maxX);
        oy = clampF(oy, -maxY, maxY);
    }

    /** Visible square region in source pixels (upright image). out = {left, top, right, bottom}. */
    public void srcRect(float iw, float ih, float[] out) {
        clampFor(iw, ih);
        float b = 1f / Math.min(iw, ih);
        float vis = Math.min(iw, ih) / scale;
        float icx = iw / 2f - ox / (b * scale);
        float icy = ih / 2f - oy / (b * scale);
        out[0] = clampF(icx - vis / 2f, 0f, iw);
        out[1] = clampF(icy - vis / 2f, 0f, ih);
        out[2] = clampF(icx + vis / 2f, 0f, iw);
        out[3] = clampF(icy + vis / 2f, 0f, ih);
    }

    /** Visible region normalized to 0..1 (top-left origin). out = {xL, yT, xR, yB}. */
    public void normRect(float iw, float ih, float[] out) {
        float[] r = new float[4];
        srcRect(iw, ih, r);
        out[0] = r[0] / iw;
        out[1] = r[1] / ih;
        out[2] = r[2] / iw;
        out[3] = r[3] / ih;
    }
}
