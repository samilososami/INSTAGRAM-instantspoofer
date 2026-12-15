package com.samilososami.instantspoofer;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.res.ColorStateList;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.samilososami.instantspoofer.ui.GradientTextView;
import com.samilososami.instantspoofer.ui.StoryPreviewView;
import com.samilososami.instantspoofer.ui.Ui;
import com.samilososami.instantspoofer.util.Deps;
import com.samilososami.instantspoofer.util.MediaProcessor;
import com.samilososami.instantspoofer.util.Prefs;
import com.samilososami.instantspoofer.util.Root;
import com.samilososami.instantspoofer.util.SpooferConfig;

import java.io.File;

/** Main screen: pick media -> story preview -> start/stop the virtual camera. */
public class MainActivity extends Activity {
    private static final int REQ_PICK = 101;
    private static final int REQ_NOTIF = 102;

    private final Handler main = new Handler(Looper.getMainLooper());
    private StoryPreviewView preview;
    private LinearLayout placeholder;
    private TextView metaText, chooseBtn, startBtn, statusLine, targetChip, warnText, progressText;
    private LinearLayout progressRow;
    private volatile boolean busy = false;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshState();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF); } catch (Throwable ignored) {}
        }
        SpooferService.ensureChannel(this);
        buildUi();
        restoreMedia();
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, new IntentFilter(SpooferService.ACTION_STATE), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, new IntentFilter(SpooferService.ACTION_STATE));
        }
        receiverRegistered = true;
        refreshState();
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private void buildUi() {
        int W = getResources().getDisplayMetrics().widthPixels;
        int H = getResources().getDisplayMetrics().heightPixels;
        int maxW = W - Ui.dp(this, 72);
        int ph = (int) (H * 0.40f);
        ph = Math.min(ph, Ui.dp(this, 420));
        int pw = ph * 9 / 16;
        if (pw > maxW) { pw = maxW; ph = pw * 16 / 9; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.ig_bg));
        root.setFitsSystemWindows(true);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ----- header -----
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 2));

        GradientTextView title = new GradientTextView(this);
        title.setText("InstantSpoofer");
        title.setTypeface(Ui.SCRIPT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setGravity(Gravity.START);
        title.setIncludeFontPadding(false);
        header.addView(title, lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        header.addView(sp);

        ImageButton gear = new ImageButton(this);
        gear.setImageResource(R.drawable.ic_gear);
        gear.setColorFilter(0xFFFFFFFF);
        gear.setBackgroundResource(R.drawable.bg_circle_filled_dark);
        gear.setContentDescription("Ajustes");
        gear.setLayoutParams(lp(Ui.dp(this, 42), Ui.dp(this, 42)));
        Ui.press(gear);
        gear.setOnClickListener(v -> {
            v.animate().rotation(90f).setDuration(220).withEndAction(() -> {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                overridePendingTransition(R.anim.slide_in, R.anim.fade_out);
                v.setRotation(0f);
            }).start();
        });
        header.addView(gear);
        root.addView(header, lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

        // ----- target chip -----
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 4));
        targetChip = Ui.text(this, "App objetivo · Instagram", 12, getColor(R.color.ig_text), Ui.MEDIUM);
        targetChip.setBackgroundResource(R.drawable.bg_chip);
        targetChip.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        Ui.press(targetChip);
        targetChip.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        chipRow.addView(targetChip);
        root.addView(chipRow, lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // ----- scroll content -----
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), Ui.dp(this, 16));

        warnText = Ui.text(this, "", 13, 0xFFFFB020, Ui.MEDIUM);
        warnText.setGravity(Gravity.CENTER);
        warnText.setBackgroundResource(R.drawable.bg_card);
        int wp = Ui.dp(this, 12);
        warnText.setPadding(wp, wp, wp, wp);
        warnText.setVisibility(View.GONE);
        LinearLayout.LayoutParams wlp = lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = Ui.dp(this, 10);
        content.addView(warnText, wlp);

        // preview with gradient ring
        FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundResource(R.drawable.bg_preview_ring);
        holder.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
        holder.setClipToPadding(true);
        holder.setLayoutParams(lp(pw, ph));
        preview = new StoryPreviewView(this);
        holder.addView(preview, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        placeholder = new LinearLayout(this);
        placeholder.setOrientation(LinearLayout.VERTICAL);
        placeholder.setGravity(Gravity.CENTER);
        ImageView phIcon = new ImageView(this);
        phIcon.setImageResource(R.drawable.ic_image);
        phIcon.setColorFilter(0xFF4A4A4A);
        placeholder.addView(phIcon, lp(Ui.dp(this, 38), Ui.dp(this, 38)));
        TextView phText = Ui.text(this, "Elige una foto o un vídeo\npara ver la vista previa", 13, getColor(R.color.ig_text_tertiary), Ui.MEDIUM);
        phText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ptlp = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ptlp.topMargin = Ui.dp(this, 10);
        placeholder.addView(phText, ptlp);
        holder.addView(placeholder, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        content.addView(holder);

        metaText = Ui.text(this, "Ningún elemento seleccionado", 13, getColor(R.color.ig_text_secondary), Ui.REGULAR);
        metaText.setGravity(Gravity.CENTER);
        content.addView(metaText, lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView previewLabel = Ui.text(this, "VISTA PREVIA · FORMATO HISTORIA 9:16", 10, getColor(R.color.ig_text_tertiary), Ui.MEDIUM);
        previewLabel.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams pllp = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pllp.topMargin = Ui.dp(this, 6);
        content.addView(previewLabel, pllp);

        content.addView(new View(this), lp(1, Ui.dp(this, 16)));

        chooseBtn = Ui.text(this, "Elegir imagen o vídeo", 16, getColor(R.color.ig_text), Ui.BOLD);
        chooseBtn.setGravity(Gravity.CENTER);
        chooseBtn.setBackgroundResource(R.drawable.bg_btn_primary);
        Ui.tintCompound(chooseBtn, R.drawable.ic_image, 0xFFFFFFFF);
        Ui.press(chooseBtn);
        chooseBtn.setOnClickListener(v -> pickMedia());
        content.addView(chooseBtn, lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));

        progressRow = new LinearLayout(this);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        progressRow.setGravity(Gravity.CENTER);
        progressRow.setVisibility(View.GONE);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        pb.setIndeterminateTintList(ColorStateList.valueOf(getColor(R.color.ig_blue)));
        progressRow.addView(pb, lp(Ui.dp(this, 20), Ui.dp(this, 20)));
        progressText = Ui.text(this, "Procesando…", 14, getColor(R.color.ig_text_secondary), Ui.REGULAR);
        LinearLayout.LayoutParams ptl = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ptl.leftMargin = Ui.dp(this, 10);
        progressRow.addView(progressText, ptl);
        LinearLayout.LayoutParams prlp = lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
        prlp.topMargin = Ui.dp(this, 6);
        content.addView(progressRow, prlp);

        startBtn = Ui.text(this, "Iniciar cámara virtual", 17, getColor(R.color.ig_text), Ui.BOLD);
        startBtn.setGravity(Gravity.CENTER);
        startBtn.setBackgroundResource(R.drawable.bg_btn_gradient);
        Ui.tintCompound(startBtn, R.drawable.ic_play, 0xFFFFFFFF);
        Ui.press(startBtn);
        startBtn.setOnClickListener(v -> onStartClicked());
        LinearLayout.LayoutParams sblp = lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 60));
        sblp.topMargin = Ui.dp(this, 8);
        content.addView(startBtn, sblp);

        statusLine = Ui.text(this, "", 13, getColor(R.color.ig_green), Ui.MEDIUM);
        statusLine.setGravity(Gravity.CENTER);
        statusLine.setVisibility(View.GONE);
        LinearLayout.LayoutParams stlp = lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(this, 10);
        content.addView(statusLine, stlp);

        content.addView(new View(this), lp(1, Ui.dp(this, 22)));

        TextView credits = Ui.text(this, "Creado por Sami González Kamel (@samilososami)", 13,
                getColor(R.color.ig_text_secondary), Ui.MEDIUM);
        credits.setGravity(Gravity.CENTER);
        content.addView(credits, lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView repo = Ui.text(this, getString(R.string.repo_label), 12, getColor(R.color.ig_blue), Ui.MEDIUM);
        repo.setGravity(Gravity.CENTER);
        repo.getPaint().setUnderlineText(true);
        Ui.tintCompound(repo, R.drawable.ic_link, getColor(R.color.ig_blue));
        repo.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.repo_url))));
            } catch (Throwable ignored) {}
        });
        LinearLayout.LayoutParams rlp = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 6);
        content.addView(repo, rlp);

        scroll.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    // ---------- media picking & processing ----------

    private void pickMedia() {
        if (busy) return;
        if (Prefs.active(this)) stopCamera();
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (Throwable t) {
            toast("No se pudo abrir el selector de archivos");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null && data.getData() != null) {
            processMedia(data.getData());
        }
    }

    private String displayName(Uri uri) {
        String name = null;
        try (android.database.Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Throwable ignored) {}
        return name == null ? "media" : name;
    }

    private File mediaFile() {
        return new File(getFilesDir(), "spoofer_media.mp4");
    }

    private void setBusy(boolean b, String message) {
        busy = b;
        progressRow.setVisibility(b ? View.VISIBLE : View.GONE);
        if (message != null) progressText.setText(message);
        chooseBtn.setAlpha(b ? 0.5f : 1f);
        chooseBtn.setEnabled(!b);
        refreshState();
    }

    private void processMedia(Uri uri) {
        if (busy) return;
        setBusy(true, "Procesando archivo…");
        new Thread(() -> {
            final String name = displayName(uri);
            File work = new File(getCacheDir(), "work");
            if (!work.exists()) work.mkdirs();
            File src = new File(work, "source.tmp");
            final boolean copied = MediaProcessor.copyUri(this, uri, src);
            String kind = copied ? MediaProcessor.kindOf(this, uri, name) : "image";
            File out = mediaFile();
            if (out.exists()) out.delete();
            StringBuilder info = new StringBuilder();
            main.post(() -> progressText.setText("video".equals(kind) ? "Ajustando vídeo (máx. 1 min)…" : "Preparando imagen…"));
            final boolean ok = copied && MediaProcessor.normalize(src, kind, out, info);
            Bitmap bmp = null;
            String badge = "";
            if (ok) {
                if ("image".equals(kind)) {
                    bmp = MediaProcessor.decodeScaled(src.getAbsolutePath(), 1080);
                    badge = "FOTO";
                } else {
                    bmp = MediaProcessor.frameAt(out.getAbsolutePath(), 300_000L);
                    if (bmp == null) bmp = MediaProcessor.frameAt(out.getAbsolutePath(), 0L);
                    long dur = Math.min(MediaProcessor.videoDurationMs(out.getAbsolutePath()), 60000L);
                    badge = "VÍDEO · " + MediaProcessor.formatDuration(dur);
                }
            }
            src.delete();
            final Bitmap fbmp = bmp;
            final String fbadge = badge;
            final String fkind = kind;
            final String finfo = info.toString();
            runOnUiThread(() -> {
                setBusy(false, null);
                if (!ok || fbmp == null) {
                    toast("No se pudo procesar ese archivo. Prueba con otro.");
                    return;
                }
                Prefs.setMediaKind(MainActivity.this, fbadge.startsWith("FOTO") ? "image" : "video");
                Prefs.setMediaName(MainActivity.this, name);
                Prefs.setMediaInfo(MainActivity.this, finfo);
                Prefs.setMediaReady(MainActivity.this, true);
                showPreview(fbmp, fbadge, name + " · " + finfo);
            });
        }, "media-process").start();
    }

    private void showPreview(Bitmap bmp, String badge, String meta) {
        preview.setMedia(bmp, badge);
        placeholder.setVisibility(View.GONE);
        metaText.setText(meta);
        preview.setAlpha(0.4f);
        preview.animate().alpha(1f).setDuration(260).start();
        preview.setScaleX(0.98f);
        preview.setScaleY(0.98f);
        preview.animate().scaleX(1f).scaleY(1f).setDuration(260).start();
        refreshState();
    }

    private void restoreMedia() {
        final File out = mediaFile();
        if (!Prefs.mediaReady(this)) {
            if (out.exists()) out.delete();
            return;
        }
        if (!out.exists()) {
            Prefs.clearMedia(this);
            return;
        }
        final String kind = Prefs.mediaKind(this);
        final String name = Prefs.mediaName(this);
        final String info = Prefs.mediaInfo(this);
        new Thread(() -> {
            final Bitmap bmp = MediaProcessor.frameAt(out.getAbsolutePath(), 0L);
            final String badge;
            if ("image".equals(kind)) badge = "FOTO";
            else {
                long dur = Math.min(MediaProcessor.videoDurationMs(out.getAbsolutePath()), 60000L);
                badge = "VÍDEO · " + MediaProcessor.formatDuration(dur);
            }
            runOnUiThread(() -> {
                if (bmp != null) showPreview(bmp, badge, name + (info.isEmpty() ? "" : " · " + info));
            });
        }, "media-restore").start();
    }

    // ---------- activate / deactivate ----------

    private void onStartClicked() {
        if (busy) return;
        if (Prefs.active(this)) { stopCamera(); return; }
        if (!Prefs.mediaReady(this) || !mediaFile().exists()) {
            toast("Elige primero una imagen o un vídeo");
            return;
        }
        setBusy(true, "Iniciando cámara virtual…");
        new Thread(() -> {
            if (!Root.isRoot()) {
                finishBusyWithError("No hay root. Concede root a InstantSpoofer en KernelSU y vuelve a intentarlo.");
                return;
            }
            final String target = Prefs.targetPackage(this);
            if (!Deps.isPackageInstalled(this, target)) {
                String label = Deps.labelOf(this, target);
                finishBusyWithError(target.equals(Deps.INSTAGRAM)
                        ? "Instagram no está instalado en este dispositivo."
                        : "La app objetivo (" + label + ") no está instalada.");
                return;
            }
            Root.Result r = SpooferConfig.activate(this, target, mediaFile());
            if (!r.ok() || !r.out.contains("OK")) {
                finishBusyWithError("No se pudo activar la cámara virtual (" + r.out.replace('\n', ' ') + ")");
                return;
            }
            Prefs.setActive(MainActivity.this, true);
            try {
                startForegroundService(new Intent(this, SpooferService.class).setAction(SpooferService.ACTION_START));
            } catch (Throwable t) {
                // older quirks: fall back to startService
                startService(new Intent(this, SpooferService.class).setAction(SpooferService.ACTION_START));
            }
            runOnUiThread(() -> {
                setBusy(false, null);
                refreshState();
                startBtn.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).withEndAction(() ->
                        startBtn.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
                if (Prefs.autoOpen(this)) {
                    try {
                        Intent li = getPackageManager().getLaunchIntentForPackage(target);
                        if (li != null) startActivity(li);
                        else toast("Abre " + Deps.labelOf(this, target) + " manualmente");
                    } catch (Throwable ignored) {}
                }
            });
        }, "spoofer-activate").start();
    }

    private void finishBusyWithError(String msg) {
        runOnUiThread(() -> {
            setBusy(false, null);
            toast(msg);
        });
    }

    private void stopCamera() {
        Prefs.setActive(this, false);
        try {
            startService(new Intent(this, SpooferService.class).setAction(SpooferService.ACTION_STOP));
        } catch (Throwable ignored) {}
        refreshState();
    }

    private void refreshState() {
        String target = Prefs.targetPackage(this);
        String label = Deps.labelOf(this, target);
        targetChip.setText("App objetivo · " + label);
        boolean installed = Deps.isPackageInstalled(this, target);
        if (!installed) {
            warnText.setVisibility(View.VISIBLE);
            warnText.setText(target.equals(Deps.INSTAGRAM)
                    ? "Instagram no está instalado en este dispositivo. Instálalo o elige otra app objetivo en Ajustes."
                    : "La app objetivo (" + label + ") no está instalada. Elígela de nuevo en Ajustes.");
        } else {
            warnText.setVisibility(View.GONE);
        }
        boolean active = Prefs.active(this);
        boolean ready = Prefs.mediaReady(this);
        if (active) {
            startBtn.setText("Detener cámara virtual");
            startBtn.setBackgroundResource(R.drawable.bg_btn_danger);
            Ui.tintCompound(startBtn, R.drawable.ic_stop, 0xFFFFFFFF);
            statusLine.setVisibility(View.VISIBLE);
            statusLine.setText("● Activa · abre " + label + " y entra en la cámara de historias");
        } else {
            startBtn.setText("Iniciar cámara virtual");
            startBtn.setBackgroundResource(R.drawable.bg_btn_gradient);
            Ui.tintCompound(startBtn, R.drawable.ic_play, 0xFFFFFFFF);
            statusLine.setVisibility(View.GONE);
        }
        startBtn.setAlpha((active || ready) && !busy ? 1f : 0.45f);
        chooseBtn.setAlpha(busy ? 0.5f : 1f);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
        if (!Prefs.mediaReady(this) && !busy && preview != null) {
            preview.clear();
            placeholder.setVisibility(View.VISIBLE);
            metaText.setText("Ningún elemento seleccionado");
        }
    }

    @Override
    protected void onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(stateReceiver); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }
}
