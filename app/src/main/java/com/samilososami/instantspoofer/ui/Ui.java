package com.samilososami.instantspoofer.ui;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.samilososami.instantspoofer.R;
import com.samilososami.instantspoofer.util.Lang;

/** Tiny builder helpers so the screens stay readable without XML layouts. */
public final class Ui {
    public static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    public static final Typeface BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL);
    public static final Typeface SCRIPT = Typeface.create("cursive", Typeface.BOLD);

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    public static View spacer(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dp)));
        return v;
    }

    public static void press(View v) {
        v.setOnTouchListener((view, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) animate(view, 0.96f);
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) animate(view, 1f);
            return false;
        });
    }

    private static void animate(View v, float scale) {
        v.animate().scaleX(scale).scaleY(scale).setDuration(90).setInterpolator(new DecelerateInterpolator()).start();
    }

    public static void fadeInUp(View v, int delayMs) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 16));
        v.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(340)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    public static void pop(View v) {
        v.setScaleX(0.6f);
        v.setScaleY(0.6f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
    }

    public static void pulse(View v) {
        ObjectAnimator a = ObjectAnimator.ofFloat(v, View.ALPHA, 1f, 0.35f);
        a.setDuration(700);
        a.setRepeatMode(ObjectAnimator.REVERSE);
        a.setRepeatCount(ObjectAnimator.INFINITE);
        a.start();
    }

    /** Instagram-style gradient ring with an icon in the middle. */
    public static FrameLayout iconBadge(Context c, int iconRes, int sizeDp) {
        int size = dp(c, sizeDp);
        FrameLayout outer = new FrameLayout(c);
        outer.setBackgroundResource(R.drawable.bg_icon_circle);
        View inner = new View(c);
        inner.setBackgroundResource(R.drawable.bg_icon_circle_inner);
        outer.addView(inner, new FrameLayout.LayoutParams(size - dp(c, 6), size - dp(c, 6), Gravity.CENTER));
        ImageView iv = new ImageView(c);
        iv.setImageResource(iconRes);
        iv.setColorFilter(0xFFFFFFFF);
        int is = dp(c, sizeDp * 0.42f);
        outer.addView(iv, new FrameLayout.LayoutParams(is, is, Gravity.CENTER));
        outer.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return outer;
    }

    /** Circle used for status marks: green with check, blue with check, or dark hollow. */
    public static FrameLayout statusCircle(Context c, int state, int sizeDp) {
        // state: 0 = pending (dark hollow), 1 = ok (green + check), 2 = blue + check, 3 = error (danger)
        int size = dp(c, sizeDp);
        FrameLayout f = new FrameLayout(c);
        if (state == 1) f.setBackgroundResource(R.drawable.bg_circle_filled_green);
        else if (state == 2) f.setBackgroundResource(R.drawable.bg_circle_filled_blue);
        else if (state == 3) f.setBackgroundResource(R.drawable.bg_btn_danger);
        else f.setBackgroundResource(R.drawable.bg_circle_filled_dark);
        if (state == 1 || state == 2) {
            ImageView iv = new ImageView(c);
            iv.setImageResource(R.drawable.ic_check);
            iv.setColorFilter(0xFFFFFFFF);
            int is = dp(c, sizeDp * 0.62f);
            f.addView(iv, new FrameLayout.LayoutParams(is, is, Gravity.CENTER));
        }
        f.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return f;
    }

    public static void tintCompound(TextView tv, int leftRes, int color) {
        Drawable d = tv.getContext().getDrawable(leftRes);
        if (d != null) {
            d = d.mutate();
            d.setTint(color);
            int s = dp(tv.getContext(), 22);
            d.setBounds(0, 0, s, s);
        }
        tv.setCompoundDrawables(d, null, null, null);
        tv.setCompoundDrawablePadding(dp(tv.getContext(), 10));
    }

    /** Pill with ES / EN language buttons. */
    public static LinearLayout langToggle(final Context c, final Runnable onChange) {
        final String cur = Lang.get(c);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setBackgroundResource(R.drawable.bg_lang_pill);
        int pad = dp(c, 3);
        box.setPadding(pad, pad, pad, pad);
        TextView es = langItem(c, "ES", Lang.ES.equals(cur));
        TextView en = langItem(c, "EN", Lang.EN.equals(cur));
        es.setContentDescription("Español");
        en.setContentDescription("English");
        es.setOnClickListener(v -> {
            if (!Lang.ES.equals(Lang.get(c))) { Lang.set(c, Lang.ES); onChange.run(); }
        });
        en.setOnClickListener(v -> {
            if (!Lang.EN.equals(Lang.get(c))) { Lang.set(c, Lang.EN); onChange.run(); }
        });
        box.addView(es);
        box.addView(en);
        return box;
    }

    private static TextView langItem(Context c, String label, boolean selected) {
        TextView t = text(c, label, 12, selected ? 0xFF000000 : 0xFFA8A8A8, MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(0.06f);
        t.setPadding(dp(c, 14), dp(c, 6), dp(c, 14), dp(c, 6));
        if (selected) t.setBackgroundResource(R.drawable.bg_lang_selected);
        return t;
    }
}
