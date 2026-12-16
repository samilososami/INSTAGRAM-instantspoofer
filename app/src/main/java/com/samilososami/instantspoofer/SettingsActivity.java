package com.samilososami.instantspoofer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.samilososami.instantspoofer.ui.GradientTextView;
import com.samilososami.instantspoofer.ui.Ui;
import com.samilososami.instantspoofer.util.Deps;
import com.samilososami.instantspoofer.util.Lang;
import com.samilososami.instantspoofer.util.Prefs;

/** Language, target app picker entry, behavior options and credits. */
public class SettingsActivity extends Activity {
    private static final String VERSION = "1.1.3";

    private ImageView targetIcon;
    private TextView targetLabel, targetPackage;
    private String appliedLang;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Lang.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appliedLang = Lang.get(this);
        buildUi();
        refreshTarget();
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private LinearLayout.LayoutParams lpTop(int w, int h, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = Ui.dp(this, topDp);
        return p;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.ig_bg));
        root.setFitsSystemWindows(true);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 4));
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(0xFFFFFFFF);
        back.setBackgroundResource(R.drawable.bg_circle_dark);
        back.setContentDescription("Back");
        back.setLayoutParams(lp(Ui.dp(this, 44), Ui.dp(this, 44)));
        Ui.press(back);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = Ui.text(this, getString(R.string.s_title), 21, getColor(R.color.ig_text), Ui.BOLD);
        LinearLayout.LayoutParams tlp = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.weight = 1f;
        tlp.leftMargin = Ui.dp(this, 8);
        header.addView(title, tlp);
        root.addView(header, lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), Ui.dp(this, 28));

        int p = Ui.dp(this, 14);

        // language row
        LinearLayout langRow = new LinearLayout(this);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        langRow.setBackgroundResource(R.drawable.bg_row);
        langRow.setPadding(p, Ui.dp(this, 10), p, Ui.dp(this, 10));
        TextView langTitle = Ui.text(this, getString(R.string.lang_label), 15, getColor(R.color.ig_text), Ui.MEDIUM);
        LinearLayout.LayoutParams ltlp = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT);
        ltlp.weight = 1f;
        langRow.addView(langTitle, ltlp);
        langRow.addView(Ui.langToggle(this, this::recreate));
        content.addView(langRow);

        // target app entry
        content.addView(sectionLabel(getString(R.string.s_target)), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 22));
        LinearLayout targetRow = new LinearLayout(this);
        targetRow.setOrientation(LinearLayout.HORIZONTAL);
        targetRow.setGravity(Gravity.CENTER_VERTICAL);
        targetRow.setBackgroundResource(R.drawable.bg_row);
        targetRow.setPadding(p, p, p, p);
        targetIcon = new ImageView(this);
        targetRow.addView(targetIcon, lp(Ui.dp(this, 40), Ui.dp(this, 40)));
        LinearLayout targetCol = new LinearLayout(this);
        targetCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tclp = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT);
        tclp.weight = 1f;
        tclp.leftMargin = Ui.dp(this, 12);
        targetCol.setLayoutParams(tclp);
        targetLabel = Ui.text(this, "", 15, getColor(R.color.ig_text), Ui.MEDIUM);
        targetLabel.setMaxLines(1);
        targetLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        targetCol.addView(targetLabel);
        targetPackage = Ui.text(this, "", 11, getColor(R.color.ig_text_tertiary), Ui.REGULAR);
        targetPackage.setMaxLines(1);
        targetPackage.setEllipsize(android.text.TextUtils.TruncateAt.END);
        targetCol.addView(targetPackage);
        targetRow.addView(targetCol);
        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron);
        chev.setColorFilter(getColor(R.color.ig_text_tertiary));
        targetRow.addView(chev, lp(Ui.dp(this, 22), Ui.dp(this, 22)));
        Ui.press(targetRow);
        targetRow.setOnClickListener(v -> {
            startActivity(new Intent(this, AppPickerActivity.class));
            overridePendingTransition(R.anim.slide_in, R.anim.fade_out);
        });
        content.addView(targetRow, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 12));

        // auto open
        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setOrientation(LinearLayout.HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        autoRow.setBackgroundResource(R.drawable.bg_row);
        autoRow.setPadding(p, p, p, p);
        LinearLayout autoCol = new LinearLayout(this);
        autoCol.setOrientation(LinearLayout.VERTICAL);
        autoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        autoCol.addView(Ui.text(this, getString(R.string.s_auto_open), 15, getColor(R.color.ig_text), Ui.MEDIUM));
        TextView autoSub = Ui.text(this, getString(R.string.s_auto_open_sub), 12, getColor(R.color.ig_text_secondary), Ui.REGULAR);
        autoSub.setLineSpacing(Ui.dp(this, 1), 1f);
        autoCol.addView(autoSub, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 2));
        autoRow.addView(autoCol);
        Switch sw = new Switch(this);
        sw.setChecked(Prefs.autoOpen(this));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Prefs.setAutoOpen(SettingsActivity.this, isChecked);
            }
        });
        autoRow.addView(sw, lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        content.addView(autoRow, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 12));

        // tutorial
        LinearLayout tutRow = new LinearLayout(this);
        tutRow.setOrientation(LinearLayout.HORIZONTAL);
        tutRow.setGravity(Gravity.CENTER_VERTICAL);
        tutRow.setBackgroundResource(R.drawable.bg_row);
        tutRow.setPadding(p, p, p, p);
        ImageView tutIcon = new ImageView(this);
        tutIcon.setImageResource(R.drawable.ic_info);
        tutIcon.setColorFilter(getColor(R.color.ig_text_secondary));
        tutRow.addView(tutIcon, lp(Ui.dp(this, 22), Ui.dp(this, 22)));
        TextView tutText = Ui.text(this, getString(R.string.s_tutorial), 15, getColor(R.color.ig_text), Ui.MEDIUM);
        LinearLayout.LayoutParams tlp2 = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp2.weight = 1f;
        tlp2.leftMargin = Ui.dp(this, 12);
        tutRow.addView(tutText, tlp2);
        ImageView chev2 = new ImageView(this);
        chev2.setImageResource(R.drawable.ic_chevron);
        chev2.setColorFilter(getColor(R.color.ig_text_tertiary));
        tutRow.addView(chev2, lp(Ui.dp(this, 22), Ui.dp(this, 22)));
        Ui.press(tutRow);
        tutRow.setOnClickListener(v -> {
            startActivity(new Intent(this, OnboardingActivity.class).putExtra("from_settings", true));
            overridePendingTransition(R.anim.slide_in, R.anim.fade_out);
        });
        content.addView(tutRow, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));

        // about
        content.addView(sectionLabel(getString(R.string.s_about)), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 24));
        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.VERTICAL);
        about.setBackgroundResource(R.drawable.bg_card);
        about.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));

        GradientTextView brand = new GradientTextView(this);
        brand.setText(getString(R.string.app_name));
        brand.setTypeface(Ui.SCRIPT);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        brand.setGravity(Gravity.START);
        brand.setLayoutParams(lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        about.addView(brand);
        about.addView(Ui.text(this, getString(R.string.s_version, VERSION), 12, getColor(R.color.ig_text_tertiary), Ui.REGULAR),
                lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 4));
        about.addView(Ui.text(this, getString(R.string.s_credits), 14, getColor(R.color.ig_text), Ui.MEDIUM),
                lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 12));
        TextView repo = Ui.text(this, getString(R.string.repo_label), 13, getColor(R.color.ig_blue), Ui.MEDIUM);
        repo.getPaint().setUnderlineText(true);
        Ui.tintCompound(repo, R.drawable.ic_link, getColor(R.color.ig_blue));
        repo.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        repo.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.repo_url))));
            } catch (Throwable ignored) {}
        });
        about.addView(repo);
        content.addView(about, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 12));

        scroll.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private TextView sectionLabel(String s) {
        TextView t = Ui.text(this, s.toUpperCase(), 11, getColor(R.color.ig_text_secondary), Ui.MEDIUM);
        t.setLetterSpacing(0.12f);
        return t;
    }

    private void refreshTarget() {
        String pkg = Prefs.targetPackage(this);
        try { targetIcon.setImageDrawable(getPackageManager().getApplicationIcon(pkg)); }
        catch (Throwable t) { targetIcon.setImageResource(android.R.drawable.sym_def_app_icon); }
        targetLabel.setText(Deps.labelOf(this, pkg));
        targetPackage.setText(pkg);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedLang != null && !appliedLang.equals(Lang.get(this))) {
            recreate();
            return;
        }
        refreshTarget();
    }
}
