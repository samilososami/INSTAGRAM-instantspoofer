package com.samilososami.instantspoofer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.samilososami.instantspoofer.ui.Ui;
import com.samilososami.instantspoofer.util.Deps;
import com.samilososami.instantspoofer.util.Lang;
import com.samilososami.instantspoofer.util.Prefs;
import com.samilososami.instantspoofer.util.SpooferConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

/** Full catalog of launchable apps to choose the target app. */
public class AppPickerActivity extends Activity {
    private static class AppEntry {
        String pkg, label;
        Drawable icon;
        AppEntry(String p, String l, Drawable i) { pkg = p; label = l; icon = i; }
    }

    private LinearLayout listBox;
    private final List<AppEntry> apps = new ArrayList<>();
    private String selectedPkg;
    private volatile boolean changing = false;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Lang.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        selectedPkg = Prefs.targetPackage(this);
        buildUi();
        loadApps();
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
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
        back.setOnClickListener(v -> finishPicker());
        header.addView(back);
        TextView title = Ui.text(this, getString(R.string.p_title), 21, getColor(R.color.ig_text), Ui.BOLD);
        LinearLayout.LayoutParams tlp = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.weight = 1f;
        tlp.leftMargin = Ui.dp(this, 8);
        header.addView(title, tlp);
        root.addView(header, lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), Ui.dp(this, 24));
        scroll.addView(listBox, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private void finishPicker() {
        finish();
        overridePendingTransition(R.anim.fade_in, R.anim.slide_out);
    }

    private void loadApps() {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            final LinkedHashMap<String, AppEntry> map = new LinkedHashMap<>();
            try {
                Intent main = new Intent(Intent.ACTION_MAIN, null);
                main.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
                for (ResolveInfo ri : ris) {
                    String pkg = ri.activityInfo.packageName;
                    if (pkg == null || pkg.equals(getPackageName()) || map.containsKey(pkg)) continue;
                    String label;
                    try { label = String.valueOf(ri.loadLabel(pm)); } catch (Throwable t) { label = pkg; }
                    map.put(pkg, new AppEntry(pkg, label, null));
                }
            } catch (Throwable ignored) {}
            if (!map.containsKey(selectedPkg)) {
                map.put(selectedPkg, new AppEntry(selectedPkg, Deps.labelOf(this, selectedPkg), null));
            }
            final List<AppEntry> list = new ArrayList<>(map.values());
            for (AppEntry e : list) {
                try { e.icon = pm.getApplicationIcon(e.pkg); }
                catch (Throwable t) { e.icon = getDrawable(android.R.drawable.sym_def_app_icon); }
            }
            Collections.sort(list, new Comparator<AppEntry>() {
                @Override
                public int compare(AppEntry a, AppEntry b) {
                    boolean ia = a.pkg.equals(Deps.INSTAGRAM) || a.label.toLowerCase().contains("instagram");
                    boolean ib = b.pkg.equals(Deps.INSTAGRAM) || b.label.toLowerCase().contains("instagram");
                    if (ia != ib) return ia ? -1 : 1;
                    return a.label.compareToIgnoreCase(b.label);
                }
            });
            runOnUiThread(() -> {
                apps.clear();
                apps.addAll(list);
                rebuildList();
            });
        }, "picker-apps").start();
    }

    private void rebuildList() {
        listBox.removeAllViews();
        for (AppEntry e : apps) listBox.addView(buildRow(e));
    }

    private LinearLayout buildRow(final AppEntry e) {
        final boolean selected = e.pkg.equals(selectedPkg);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(selected ? R.drawable.bg_selected_row : R.drawable.bg_row);
        int p = Ui.dp(this, 11);
        row.setPadding(p, p, p, p);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = Ui.dp(this, 8);
        row.setLayoutParams(rlp);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(e.icon);
        row.addView(iv, lp(Ui.dp(this, 40), Ui.dp(this, 40)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.weight = 1f;
        clp.leftMargin = Ui.dp(this, 12);
        col.setLayoutParams(clp);
        TextView label = Ui.text(this, e.label, 15, getColor(R.color.ig_text), Ui.MEDIUM);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(label);
        TextView pkg = Ui.text(this, e.pkg, 11, getColor(R.color.ig_text_tertiary), Ui.REGULAR);
        pkg.setMaxLines(1);
        pkg.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(pkg);
        row.addView(col);
        FrameLayout mark = new FrameLayout(this);
        if (selected) {
            FrameLayout c = Ui.statusCircle(this, 2, 24);
            mark.addView(c, new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        }
        row.addView(mark, lp(Ui.dp(this, 26), Ui.dp(this, 26)));
        Ui.press(row);
        row.setOnClickListener(v -> onSelect(e));
        return row;
    }

    private void onSelect(final AppEntry e) {
        if (changing) return;
        if (e.pkg.equals(selectedPkg)) { finishPicker(); return; }
        changing = true;
        final String oldPkg = selectedPkg;
        final boolean wasActive = Prefs.active(this);
        new Thread(() -> {
            if (wasActive) {
                try { SpooferConfig.deactivate(AppPickerActivity.this, oldPkg); } catch (Throwable ignored) {}
            }
            runOnUiThread(() -> {
                if (wasActive) {
                    Prefs.setActive(AppPickerActivity.this, false);
                    try { stopService(new Intent(AppPickerActivity.this, SpooferService.class)); } catch (Throwable ignored) {}
                }
                Prefs.setTargetPackage(AppPickerActivity.this, e.pkg);
                Toast.makeText(AppPickerActivity.this, getString(R.string.s_target_changed, e.label), Toast.LENGTH_SHORT).show();
                finishPicker();
            });
        }, "picker-target").start();
    }
}
