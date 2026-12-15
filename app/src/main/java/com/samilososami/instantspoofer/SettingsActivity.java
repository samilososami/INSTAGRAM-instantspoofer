package com.samilososami.instantspoofer;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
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
import android.widget.Toast;

import com.samilososami.instantspoofer.ui.GradientTextView;
import com.samilososami.instantspoofer.ui.Ui;
import com.samilososami.instantspoofer.util.Deps;
import com.samilososami.instantspoofer.util.Prefs;
import com.samilososami.instantspoofer.util.SpooferConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

/** Target app picker, behavior switches and credits. */
public class SettingsActivity extends Activity {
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
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        selectedPkg = Prefs.targetPackage(this);
        buildUi();
        loadApps();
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
        back.setContentDescription("Atrás");
        back.setLayoutParams(lp(Ui.dp(this, 44), Ui.dp(this, 44)));
        Ui.press(back);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = Ui.text(this, "Ajustes", 21, getColor(R.color.ig_text), Ui.BOLD);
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
        content.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 28));

        content.addView(sectionLabel("APP OBJETIVO"));
        TextView sub = Ui.text(this, "Elige en qué aplicación se sustituirá la cámara. Por defecto, Instagram. Al cambiarla se detiene la cámara virtual si estaba activa.",
                13, getColor(R.color.ig_text_secondary), Ui.REGULAR);
        sub.setLineSpacing(Ui.dp(this, 2), 1f);
        content.addView(sub, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 2));

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(listBox, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 12));

        content.addView(sectionLabel("COMPORTAMIENTO"), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 24));

        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setOrientation(LinearLayout.HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        autoRow.setBackgroundResource(R.drawable.bg_row);
        int p = Ui.dp(this, 14);
        autoRow.setPadding(p, p, p, p);
        LinearLayout autoCol = new LinearLayout(this);
        autoCol.setOrientation(LinearLayout.VERTICAL);
        autoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        autoCol.addView(Ui.text(this, "Abrir la app al iniciar", 15, getColor(R.color.ig_text), Ui.MEDIUM));
        TextView autoSub = Ui.text(this, "Lanza la app objetivo automáticamente al activar la cámara virtual.", 12, getColor(R.color.ig_text_secondary), Ui.REGULAR);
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

        LinearLayout tutRow = new LinearLayout(this);
        tutRow.setOrientation(LinearLayout.HORIZONTAL);
        tutRow.setGravity(Gravity.CENTER_VERTICAL);
        tutRow.setBackgroundResource(R.drawable.bg_row);
        tutRow.setPadding(p, p, p, p);
        ImageView tutIcon = new ImageView(this);
        tutIcon.setImageResource(R.drawable.ic_info);
        tutIcon.setColorFilter(getColor(R.color.ig_text_secondary));
        tutRow.addView(tutIcon, lp(Ui.dp(this, 22), Ui.dp(this, 22)));
        TextView tutText = Ui.text(this, "Volver a ver el tutorial", 15, getColor(R.color.ig_text), Ui.MEDIUM);
        LinearLayout.LayoutParams tlp2 = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp2.weight = 1f;
        tlp2.leftMargin = Ui.dp(this, 12);
        tutRow.addView(tutText, tlp2);
        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron);
        chev.setColorFilter(getColor(R.color.ig_text_tertiary));
        tutRow.addView(chev, lp(Ui.dp(this, 22), Ui.dp(this, 22)));
        Ui.press(tutRow);
        tutRow.setOnClickListener(v -> {
            startActivity(new Intent(this, OnboardingActivity.class).putExtra("from_settings", true));
            overridePendingTransition(R.anim.slide_in, R.anim.fade_out);
        });
        content.addView(tutRow, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));

        content.addView(sectionLabel("ACERCA DE"), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 24));

        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.VERTICAL);
        about.setBackgroundResource(R.drawable.bg_card);
        about.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));

        GradientTextView brand = new GradientTextView(this);
        brand.setText("InstantSpoofer");
        brand.setTypeface(Ui.SCRIPT);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        brand.setGravity(Gravity.START);
        brand.setLayoutParams(lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        about.addView(brand);
        about.addView(Ui.text(this, "Versión 1.0.0 · cámara virtual para historias (Camera2)", 12, getColor(R.color.ig_text_tertiary), Ui.REGULAR),
                lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 4));
        about.addView(Ui.text(this, "Creado por Sami González Kamel (@samilososami)", 14, getColor(R.color.ig_text), Ui.MEDIUM),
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
        TextView t = Ui.text(this, s, 11, getColor(R.color.ig_text_secondary), Ui.MEDIUM);
        t.setLetterSpacing(0.12f);
        return t;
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
        }, "settings-apps").start();
    }

    private void rebuildList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        for (AppEntry e : apps) {
            listBox.addView(buildRow(e));
        }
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
        if (e.pkg.equals(selectedPkg)) return;
        changing = true;
        final String oldPkg = selectedPkg;
        final boolean wasActive = Prefs.active(this);
        new Thread(() -> {
            if (wasActive) {
                try { SpooferConfig.deactivate(SettingsActivity.this, oldPkg); } catch (Throwable ignored) {}
            }
            runOnUiThread(() -> {
                if (wasActive) {
                    Prefs.setActive(SettingsActivity.this, false);
                    try { stopService(new Intent(SettingsActivity.this, SpooferService.class)); } catch (Throwable ignored) {}
                }
                Prefs.setTargetPackage(SettingsActivity.this, e.pkg);
                selectedPkg = e.pkg;
                changing = false;
                rebuildList();
                Toast.makeText(SettingsActivity.this, "App objetivo: " + e.label, Toast.LENGTH_SHORT).show();
            });
        }, "settings-target").start();
    }
}
