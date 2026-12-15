package com.samilososami.instantspoofer.ui;

import android.content.Context;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.Gravity;
import android.widget.TextView;

/** TextView filled with the Instagram gradient. */
public class GradientTextView extends TextView {
    private static final int[] IG = {0xFFFFD600, 0xFFFF7A00, 0xFFFF0069, 0xFFD300C5, 0xFF7638FA};
    private int[] colors = IG;

    public GradientTextView(Context c) {
        super(c);
        setGravity(Gravity.CENTER);
        setSingleLine(false);
        setIncludeFontPadding(false);
    }

    public void setGradientColors(int[] c) {
        colors = c;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            getPaint().setShader(new LinearGradient(0, 0, w, h * 0.6f, colors, null, Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        if (getWidth() > 0) {
            getPaint().setShader(new LinearGradient(0, 0, getWidth(), getHeight() * 0.6f, colors, null, Shader.TileMode.CLAMP));
        }
    }
}
