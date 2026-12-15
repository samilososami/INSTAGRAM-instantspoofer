package com.samilososami.instantspoofer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.samilososami.instantspoofer.ui.GradientTextView;
import com.samilososami.instantspoofer.ui.Ui;
import com.samilososami.instantspoofer.util.Deps;
import com.samilososami.instantspoofer.util.Lang;
import com.samilososami.instantspoofer.util.Prefs;
import com.samilososami.instantspoofer.util.Root;

/** First-run flow: welcome -> root -> requirements -> target app. */
public class OnboardingActivity extends Activity {
    private static final int P_WELCOME = 0, P_ROOT = 1, P_DEPS = 2, P_TARGET = 3;

    private FrameLayout contentBox;
    private ImageButton backBtn;
    private LinearLayout langBox;
    private final View[] pages = new View[4];
    private final View[] dots = new View[4];
    private int current = 0;
    private boolean fromSettings = false;

    private boolean rootOk = false;
    private boolean vectorOk = false, zygiskOk = false, modOk = false, checkingDeps = false;
    private boolean checkingRoot = false;

    private StatusRow rootRow;
    private TextView rootBtn;

    private StatusRow rowVector, rowZygisk, rowModule;
    private TextView depsBtn;

    private ImageView targetIcon;
    private TextView targetTitle, targetBody;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Lang.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        fromSettings = getIntent().getBooleanExtra("from_settings", false);
        if (Prefs.onboarded(this) && !fromSettings) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.ig_bg));
        root.setFitsSystemWindows(true);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int tp = Ui.dp(this, 16);
        top.setPadding(tp, Ui.dp(this, 8), tp, 0);
        backBtn = new ImageButton(this);
        backBtn.setImageResource(R.drawable.ic_back);
        backBtn.setColorFilter(0xFFFFFFFF);
        backBtn.setBackgroundResource(R.drawable.bg_circle_dark);
        backBtn.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        backBtn.setVisibility(View.INVISIBLE);
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> goPage(current - 1));
        top.addView(backBtn);
        View topSpacer = new View(this);
        topSpacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(topSpacer);
        langBox = Ui.langToggle(this, this::recreate);
        top.addView(langBox);
        root.addView(top, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        contentBox = new FrameLayout(this);
        root.addView(contentBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        dotsRow.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 20));
        for (int i = 0; i < 4; i++) {
            View d = new View(this);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 7), Ui.dp(this, 7));
            dlp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            d.setLayoutParams(dlp);
            d.setBackgroundResource(R.drawable.bg_dot_off);
            dots[i] = d;
            dotsRow.addView(d);
        }
        root.addView(dotsRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(root);

        pages[P_WELCOME] = wrapPage(buildWelcome());
        pages[P_ROOT] = wrapPage(buildRootPage());
        pages[P_DEPS] = wrapPage(buildDepsPage());
        pages[P_TARGET] = wrapPage(buildTargetPage());
        for (int i = 0; i < 4; i++) {
            pages[i].setVisibility(View.GONE);
            contentBox.addView(pages[i], new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
        current = -1;
        goPage(P_WELCOME);
    }

    private LinearLayout pageColumn() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setGravity(Gravity.CENTER_HORIZONTAL);
        int h = Ui.dp(this, 24);
        ll.setPadding(h, Ui.dp(this, 8), h, Ui.dp(this, 16));
        ll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        return ll;
    }

    private ScrollView wrapPage(LinearLayout inner) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(inner);
        return sv;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private LinearLayout.LayoutParams lpTop(int w, int h, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = Ui.dp(this, topDp);
        return p;
    }

    private LinearLayout.LayoutParams lpBottom(int w, int h, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.bottomMargin = Ui.dp(this, bottomDp);
        return p;
    }

    private TextView mkButton(CharSequence text, int bgRes) {
        TextView b = Ui.text(this, text, 16, getColor(R.color.ig_text), Ui.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundResource(bgRes);
        b.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        Ui.press(b);
        return b;
    }

    private TextView title(CharSequence s) {
        TextView t = Ui.text(this, s, 26, getColor(R.color.ig_text), Ui.BOLD);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView body(CharSequence s) {
        TextView t = Ui.text(this, s, 15, getColor(R.color.ig_text_secondary), Ui.REGULAR);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        return t;
    }

    private LinearLayout featureRow(int iconRes, CharSequence head, CharSequence sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(lpBottom(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 16));
        FrameLayout badge = Ui.iconBadge(this, iconRes, 46);
        badge.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        row.addView(badge);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(this, 14);
        col.setLayoutParams(clp);
        col.addView(Ui.text(this, head, 15, getColor(R.color.ig_text), Ui.MEDIUM));
        TextView s = Ui.text(this, sub, 13, getColor(R.color.ig_text_secondary), Ui.REGULAR);
        s.setLineSpacing(Ui.dp(this, 1), 1f);
        col.addView(s);
        row.addView(col);
        return row;
    }

    private class StatusRow {
        final LinearLayout root;
        final FrameLayout circle;
        final TextView subtitle;

        StatusRow(CharSequence head) {
            root = new LinearLayout(OnboardingActivity.this);
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setGravity(Gravity.CENTER_VERTICAL);
            root.setBackgroundResource(R.drawable.bg_card);
            int p = Ui.dp(OnboardingActivity.this, 14);
            root.setPadding(p, p, p, p);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Ui.dp(OnboardingActivity.this, 10);
            root.setLayoutParams(rlp);
            circle = new FrameLayout(OnboardingActivity.this);
            root.addView(circle, new LinearLayout.LayoutParams(Ui.dp(OnboardingActivity.this, 28), Ui.dp(OnboardingActivity.this, 28)));
            LinearLayout col = new LinearLayout(OnboardingActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = Ui.dp(OnboardingActivity.this, 12);
            col.setLayoutParams(clp);
            col.addView(Ui.text(OnboardingActivity.this, head, 15, getColor(R.color.ig_text), Ui.MEDIUM));
            subtitle = Ui.text(OnboardingActivity.this, "", 13, getColor(R.color.ig_text_secondary), Ui.REGULAR);
            col.addView(subtitle);
            root.addView(col);
        }

        void set(int state, CharSequence text) {
            circle.removeAllViews();
            FrameLayout c = Ui.statusCircle(OnboardingActivity.this, state, 26);
            circle.addView(c, new FrameLayout.LayoutParams(Ui.dp(OnboardingActivity.this, 26), Ui.dp(OnboardingActivity.this, 26)));
            subtitle.setText(text);
            Ui.pop(circle);
        }
    }

    private LinearLayout buildWelcome() {
        LinearLayout ll = pageColumn();
        ll.addView(new View(this), lp(1, Ui.dp(this, 18)));

        GradientTextView wm = new GradientTextView(this);
        wm.setText(getString(R.string.app_name));
        wm.setTypeface(Ui.SCRIPT);
        wm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44);
        wm.setMaxLines(1);
        wm.setTextColor(0xFFFFFFFF);
        try {
            wm.setAutoSizeTextTypeUniformWithConfiguration(22, 46, 2, TypedValue.COMPLEX_UNIT_SP);
        } catch (Throwable ignored) {}
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = Ui.dp(this, 20);
        ll.addView(wm, wlp);

        TextView hi = title(getString(R.string.o_welcome_title));
        hi.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        ll.addView(hi, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 18));

        TextView sub = body(getString(R.string.o_welcome_sub));
        ll.addView(sub, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));

        ll.addView(new View(this), lp(1, Ui.dp(this, 26)));

        ll.addView(featureRow(R.drawable.ic_image, getString(R.string.o_feat1_title), getString(R.string.o_feat1_sub)));
        ll.addView(featureRow(R.drawable.ic_video, getString(R.string.o_feat2_title), getString(R.string.o_feat2_sub)));
        ll.addView(featureRow(R.drawable.ic_camera, getString(R.string.o_feat3_title), getString(R.string.o_feat3_sub)));

        ll.addView(new View(this), lp(1, Ui.dp(this, 8)));

        TextView btn = mkButton(getString(R.string.o_start), R.drawable.bg_btn_gradient);
        btn.setOnClickListener(v -> goPage(P_ROOT));
        ll.addView(btn);
        return ll;
    }

    private LinearLayout buildRootPage() {
        LinearLayout ll = pageColumn();
        ll.addView(new View(this), lp(1, Ui.dp(this, 6)));
        FrameLayout badge = Ui.iconBadge(this, R.drawable.ic_shield, 92);
        badge.setLayoutParams(lp(Ui.dp(this, 92), Ui.dp(this, 92)));
        ll.addView(badge);
        ll.addView(title(getString(R.string.o_root_title)), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 20));
        ll.addView(body(getString(R.string.o_root_sub)), lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));
        ll.addView(new View(this), lp(1, Ui.dp(this, 22)));

        rootRow = new StatusRow(getString(R.string.o_root_label));
        ll.addView(rootRow.root);

        rootBtn = mkButton(getString(R.string.o_grant), R.drawable.bg_btn_primary);
        ll.addView(rootBtn, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54), 10));
        rootBtn.setOnClickListener(v -> {
            if (rootOk) { goPage(P_DEPS); return; }
            checkRoot(true);
        });
        rootRow.set(0, getString(R.string.o_checking));
        return ll;
    }

    private void checkRoot(boolean interactive) {
        if (checkingRoot) return;
        checkingRoot = true;
        if (interactive) {
            rootBtn.setText(R.string.o_wait_root);
            rootBtn.setAlpha(0.6f);
        }
        new Thread(() -> {
            final boolean ok = Root.isRoot();
            runOnUiThread(() -> {
                checkingRoot = false;
                rootOk = ok;
                rootBtn.setAlpha(1f);
                if (ok) {
                    rootRow.set(1, getString(R.string.o_root_ok));
                    rootBtn.setText(R.string.o_continue);
                    rootBtn.setBackgroundResource(R.drawable.bg_btn_gradient);
                    Ui.pop(rootBtn);
                } else {
                    rootRow.set(0, getString(R.string.o_root_no));
                    rootBtn.setText(R.string.o_grant);
                    rootBtn.setBackgroundResource(R.drawable.bg_btn_primary);
                    if (interactive) {
                        Toast.makeText(this, R.string.o_root_denied, Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }, "onboarding-root").start();
    }

    private LinearLayout buildDepsPage() {
        LinearLayout ll = pageColumn();
        ll.addView(new View(this), lp(1, Ui.dp(this, 6)));
        FrameLayout badge = Ui.iconBadge(this, R.drawable.ic_puzzle, 92);
        badge.setLayoutParams(lp(Ui.dp(this, 92), Ui.dp(this, 92)));
        ll.addView(badge);
        ll.addView(title(getString(R.string.o_deps_title)), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 20));
        ll.addView(body(getString(R.string.o_deps_sub)), lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));
        ll.addView(new View(this), lp(1, Ui.dp(this, 20)));

        rowVector = new StatusRow(getString(R.string.o_dep_vector));
        rowZygisk = new StatusRow(getString(R.string.o_dep_zygisk));
        rowModule = new StatusRow(getString(R.string.o_dep_module));
        ll.addView(rowVector.root);
        ll.addView(rowZygisk.root);
        ll.addView(rowModule.root);

        depsBtn = mkButton(getString(R.string.o_retry), R.drawable.bg_btn_secondary);
        ll.addView(depsBtn, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54), 8));
        depsBtn.setOnClickListener(v -> onDepsButton());
        rowVector.set(0, getString(R.string.o_checking));
        rowZygisk.set(0, getString(R.string.o_checking));
        rowModule.set(0, getString(R.string.o_checking));
        return ll;
    }

    private void checkDeps() {
        if (checkingDeps) return;
        checkingDeps = true;
        new Thread(() -> {
            final boolean v = Deps.hasVector(this);
            final boolean z = Deps.hasZygisk();
            final boolean m = v && Deps.moduleEnabledInVector();
            runOnUiThread(() -> {
                checkingDeps = false;
                vectorOk = v;
                zygiskOk = z;
                modOk = m;
                rowVector.set(v ? 1 : 0, getString(v ? R.string.st_detected : R.string.st_not_found));
                rowZygisk.set(z ? 1 : 0, getString(z ? R.string.st_detected : R.string.st_not_found));
                rowModule.set(m ? 1 : 0, getString(m ? R.string.st_enabled : (v ? R.string.st_disabled : R.string.st_need_vector)));
                if (v && z && m) {
                    depsBtn.setText(R.string.o_continue);
                    depsBtn.setBackgroundResource(R.drawable.bg_btn_gradient);
                } else if (v && z) {
                    depsBtn.setText(R.string.o_enable_module);
                    depsBtn.setBackgroundResource(R.drawable.bg_btn_primary);
                } else {
                    depsBtn.setText(R.string.o_retry);
                    depsBtn.setBackgroundResource(R.drawable.bg_btn_secondary);
                }
                depsBtn.setAlpha(1f);
            });
        }, "onboarding-deps").start();
    }

    private void onDepsButton() {
        if (vectorOk && zygiskOk && modOk) {
            goPage(P_TARGET);
            return;
        }
        if (vectorOk && zygiskOk && !modOk) {
            if (checkingDeps) return;
            checkingDeps = true;
            depsBtn.setAlpha(0.6f);
            depsBtn.setText(R.string.o_enabling);
            new Thread(() -> {
                Deps.enableModuleInVector();
                final boolean ok = Deps.moduleEnabledInVector();
                runOnUiThread(() -> {
                    checkingDeps = false;
                    Toast.makeText(this, ok ? R.string.o_module_ok : R.string.o_module_fail, Toast.LENGTH_SHORT).show();
                    checkDeps();
                });
            }, "onboarding-enable").start();
        } else {
            checkDeps();
        }
    }

    private LinearLayout buildTargetPage() {
        LinearLayout ll = pageColumn();
        ll.addView(new View(this), lp(1, Ui.dp(this, 10)));
        targetIcon = new ImageView(this);
        targetIcon.setLayoutParams(lp(Ui.dp(this, 84), Ui.dp(this, 84)));
        targetIcon.setColorFilter(0xFFFFFFFF);
        targetIcon.setImageResource(R.drawable.ic_camera);
        ll.addView(targetIcon);
        targetTitle = title("");
        ll.addView(targetTitle, lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 20));
        targetBody = body("");
        ll.addView(targetBody, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));
        ll.addView(new View(this), lp(1, Ui.dp(this, 26)));

        TextView btn = mkButton(getString(R.string.o_enter), R.drawable.bg_btn_gradient);
        btn.setOnClickListener(v -> finishOnboarding());
        ll.addView(btn);
        return ll;
    }

    private void refreshTarget() {
        boolean hasIg = Deps.instagramInstalled(this);
        if (hasIg) {
            try {
                targetIcon.setColorFilter(null);
                targetIcon.setImageDrawable(getPackageManager().getApplicationIcon(Deps.INSTAGRAM));
            } catch (Throwable ignored) {}
            targetTitle.setText(R.string.o_target_ok);
            targetBody.setText(R.string.o_target_ok_sub);
        } else {
            targetIcon.setColorFilter(0xFFFFFFFF);
            targetIcon.setImageResource(R.drawable.ic_camera);
            targetTitle.setText(R.string.o_target_missing);
            targetBody.setText(R.string.o_target_missing_sub);
        }
    }

    private void finishOnboarding() {
        Prefs.setOnboarded(this, true);
        Intent i = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
        finish();
    }

    private void goPage(int idx) {
        if (idx < 0 || idx > 3 || idx == current) return;
        final View old = current >= 0 ? pages[current] : null;
        final View next = pages[idx];
        current = idx;
        backBtn.setVisibility(idx == P_WELCOME ? View.INVISIBLE : View.VISIBLE);
        langBox.setVisibility(idx == P_WELCOME ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) {
            dots[i].setBackgroundResource(i == idx ? R.drawable.bg_dot_on : R.drawable.bg_dot_off);
            dots[i].animate().scaleX(i == idx ? 1.3f : 1f).scaleY(i == idx ? 1.3f : 1f).setDuration(180).start();
        }
        int dx = Ui.dp(this, 36);
        if (old != null) {
            old.animate().alpha(0f).translationX(-dx).setDuration(150).withEndAction(() -> {
                old.setVisibility(View.GONE);
                old.setAlpha(1f);
                old.setTranslationX(0f);
            }).start();
        }
        next.setVisibility(View.VISIBLE);
        next.setAlpha(0f);
        next.setTranslationX(dx);
        next.animate().alpha(1f).translationX(0f).setDuration(280).start();
        if (idx == P_ROOT && !rootOk) checkRoot(false);
        if (idx == P_DEPS) checkDeps();
        if (idx == P_TARGET) refreshTarget();
    }

    @Override
    public void onBackPressed() {
        if (current > P_WELCOME) goPage(current - 1);
        else super.onBackPressed();
    }
}
