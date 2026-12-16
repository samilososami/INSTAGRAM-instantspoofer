package com.samilososami.instantspoofer;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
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
import android.widget.TextView;
import android.widget.Toast;

import com.samilososami.instantspoofer.ui.GradientTextView;
import com.samilososami.instantspoofer.ui.InstantPreviewView;
import com.samilososami.instantspoofer.ui.PlayButton;
import com.samilososami.instantspoofer.ui.Ui;
import com.samilososami.instantspoofer.util.Deps;
import com.samilososami.instantspoofer.util.Lang;
import com.samilososami.instantspoofer.util.MediaProcessor;
import com.samilososami.instantspoofer.util.Prefs;
import com.samilososami.instantspoofer.util.Root;
import com.samilososami.instantspoofer.util.SpooferConfig;
import com.samilososami.instantspoofer.util.Transform;

import java.io.File;
import java.util.ArrayList;

/** Main screen: square instant preview with gestures and the play/stop button. */
public class MainActivity extends Activity {
    private static final int REQ_PICK = 101;
    private static final int REQ_NOTIF = 102;

    private final Handler main = new Handler(Looper.getMainLooper());
    private InstantPreviewView preview;
    private LinearLayout emptyOverlay;
    private PlayButton playBtn;
    private LinearLayout statusChip;
    private View statusDot;
    private TextView statusChipText;
    private LinearLayout progressRow;
    private TextView progressText;

    private volatile boolean busy = false;
    private String busyText = "";
    private boolean receiverRegistered = false;
    private boolean dotPulsing = false;
    private ObjectAnimator dotAnim;
    private String appliedLang;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshState();
        }
    };

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Lang.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appliedLang = Lang.get(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF); } catch (Throwable ignored) {}
        }
        SpooferService.ensureChannel(this);
        buildUi();
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, new IntentFilter(SpooferService.ACTION_STATE), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, new IntentFilter(SpooferService.ACTION_STATE));
        }
        receiverRegistered = true;
        restoreMedia();
        refreshState();
        if (Prefs.active(this)) {
            try {
                startForegroundService(new Intent(this, SpooferService.class).setAction(SpooferService.ACTION_START));
            } catch (Throwable ignored) {}
        }
        handleShareIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShareIntent(intent);
    }

    private void handleShareIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
        android.net.Uri uri = null;
        try {
            if (Intent.ACTION_SEND.equals(action)) {
                uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            } else {
                ArrayList<android.net.Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if (list != null && !list.isEmpty()) uri = list.get(0);
            }
        } catch (Throwable ignored) {}
        if (uri == null) return;
        // Only accept content:// URIs from other providers whose MIME type is image/* or video/*.
        try {
            if (!"content".equals(uri.getScheme())) return;
            String auth = uri.getAuthority();
            if (auth == null || auth.startsWith(getPackageName())) return;
            String type = getContentResolver().getType(uri);
            if (type == null) type = intent.getType();
            if (type == null || !(type.startsWith("image/") || type.startsWith("video/"))) return;
        } catch (Throwable t) {
            return;
        }
        // clear so a configuration change does not reload the shared file again
        intent.setAction(null);
        if (Prefs.active(this)) stopCamera();
        processMedia(uri);
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private void buildUi() {
        int W = getResources().getDisplayMetrics().widthPixels;
        int H = getResources().getDisplayMetrics().heightPixels;
        int margin = Ui.dp(this, 20);
        int S = Math.min(W - margin * 2, (int) (H * 0.52f));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.ig_bg));
        root.setFitsSystemWindows(true);

        // header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 16), 0);
        GradientTextView wordmark = new GradientTextView(this);
        wordmark.setText(getString(R.string.app_name));
        wordmark.setTypeface(Ui.SCRIPT);
        wordmark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        wordmark.setGravity(Gravity.START);
        wordmark.setIncludeFontPadding(false);
        header.addView(wordmark, lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        header.addView(sp);
        ImageButton gear = new ImageButton(this);
        gear.setImageResource(R.drawable.ic_gear);
        gear.setColorFilter(0xFFFFFFFF);
        gear.setBackgroundResource(R.drawable.bg_circle_filled_dark);
        gear.setContentDescription("Settings");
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
        root.addView(header, lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        // body centered
        FrameLayout body = new FrameLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams colLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        body.addView(col, colLp);

        FrameLayout holder = new FrameLayout(this);
        LinearLayout.LayoutParams hlp = lp(S, S);
        holder.setLayoutParams(hlp);
        preview = new InstantPreviewView(this);
        preview.setRingWidth(Ui.dp(this, 5));
        preview.setContentDescription(getString(R.string.m_cd_preview));
        preview.setListener(new InstantPreviewView.Listener() {
            @Override
            public void onTap() {
                if (!busy) pickMedia();
            }

            @Override
            public void onTransformChanged() {
                Transform t = preview.getTransform();
                Prefs.setTransform(MainActivity.this, t.scale, t.ox, t.oy);
            }
        });
        holder.addView(preview, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        emptyOverlay = new LinearLayout(this);
        emptyOverlay.setOrientation(LinearLayout.VERTICAL);
        emptyOverlay.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyOverlay.setClickable(false);
        emptyOverlay.setFocusable(false);
        FrameLayout plusCircle = new FrameLayout(this);
        plusCircle.setBackgroundResource(R.drawable.bg_circle_filled_dark);
        ImageView plus = new ImageView(this);
        plus.setImageResource(R.drawable.ic_plus);
        plus.setColorFilter(0xFFFFFFFF);
        plusCircle.addView(plus, new FrameLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38), Gravity.CENTER));
        emptyOverlay.addView(plusCircle, lp(Ui.dp(this, 92), Ui.dp(this, 92)));
        TextView hint = Ui.text(this, getString(R.string.m_select_hint), 13.5f, 0xFFDADADA, Ui.MEDIUM);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(Ui.dp(this, 2), 1f);
        hint.setClickable(false);
        hint.setFocusable(false);
        LinearLayout.LayoutParams hintLp = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Ui.dp(this, 18);
        emptyOverlay.addView(hint, hintLp);
        FrameLayout.LayoutParams ovLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        holder.addView(emptyOverlay, ovLp);

        col.addView(holder, hlp);

        playBtn = new PlayButton(this);
        LinearLayout.LayoutParams plp = lp(Ui.dp(this, 94), Ui.dp(this, 94));
        plp.topMargin = Ui.dp(this, 28);
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        playBtn.setLayoutParams(plp);
        playBtn.setOnClickListener(v -> onPlayClicked());
        col.addView(playBtn);

        FrameLayout statusBox = new FrameLayout(this);
        LinearLayout.LayoutParams slp = lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        slp.topMargin = Ui.dp(this, 10);
        statusBox.setLayoutParams(slp);

        statusChip = new LinearLayout(this);
        statusChip.setOrientation(LinearLayout.HORIZONTAL);
        statusChip.setGravity(Gravity.CENTER_VERTICAL);
        statusChip.setBackgroundResource(R.drawable.bg_chip_active);
        int cph = Ui.dp(this, 14), cpv = Ui.dp(this, 8);
        statusChip.setPadding(cph, cpv, cph, cpv);
        statusChip.setVisibility(View.GONE);
        statusDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(getColor(R.color.ig_green));
        statusDot.setBackground(dot);
        statusChip.addView(statusDot, lp(Ui.dp(this, 8), Ui.dp(this, 8)));
        statusChipText = Ui.text(this, "", 13, getColor(R.color.ig_green), Ui.MEDIUM);
        LinearLayout.LayoutParams clp = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = Ui.dp(this, 8);
        statusChip.addView(statusChipText, clp);
        statusBox.addView(statusChip, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        progressRow = new LinearLayout(this);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        progressRow.setGravity(Gravity.CENTER_VERTICAL);
        progressRow.setVisibility(View.GONE);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        pb.setIndeterminateTintList(ColorStateList.valueOf(getColor(R.color.ig_blue)));
        progressRow.addView(pb, lp(Ui.dp(this, 20), Ui.dp(this, 20)));
        progressText = Ui.text(this, "", 13, getColor(R.color.ig_text_secondary), Ui.MEDIUM);
        LinearLayout.LayoutParams ptl = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ptl.leftMargin = Ui.dp(this, 10);
        progressRow.addView(progressText, ptl);
        statusBox.addView(progressRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        col.addView(statusBox);
        root.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private File sourceFile() {
        return new File(getFilesDir(), "spoofer_source");
    }

    private File mediaFile() {
        return new File(getFilesDir(), "spoofer_media.mp4");
    }

    private String displayName(android.net.Uri uri) {
        String name = null;
        try (android.database.Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Throwable ignored) {}
        return name == null ? "media" : name;
    }

    private void pickMedia() {
        if (busy) return;
        if (Prefs.active(this)) stopCamera();
        Intent i;
        if (Build.VERSION.SDK_INT >= 33) {
            i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.setType("*/*");
            i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 1);
        } else {
            i = new Intent(Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        }
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (Throwable t) {
            toast(getString(R.string.m_err_process));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null && data.getData() != null) {
            processMedia(data.getData());
        }
    }

    private void setBusy(boolean b, String message) {
        busy = b;
        if (message != null) busyText = message;
        refreshState();
    }

    private void setBusyText(String message) {
        busyText = message;
        progressText.setText(message);
    }

    private void processMedia(android.net.Uri uri) {
        if (busy) return;
        setBusy(true, getString(R.string.m_processing));
        new Thread(() -> {
            final String name = displayName(uri);
            File tmp = new File(getCacheDir(), "pick.tmp");
            boolean copied = MediaProcessor.copyUri(this, uri, tmp);
            String kind = copied ? MediaProcessor.kindOf(this, uri, name) : "image";
            File src = sourceFile();
            Bitmap bmp = null;
            boolean ok = false;
            if (copied) {
                try { if (src.exists()) src.delete(); } catch (Throwable ignored) {}
                ok = tmp.renameTo(src);
                if (!ok) ok = MediaProcessor.copyUri(this, uri, src);
            }
            try { tmp.delete(); } catch (Throwable ignored) {}
            if (ok) {
                main.post(() -> { if (busy) setBusyText(getString("video".equals(kind) ? R.string.m_processing_video : R.string.m_processing_image)); });
                if ("image".equals(kind)) {
                    bmp = MediaProcessor.decodeScaled(src.getAbsolutePath(), 1440);
                } else {
                    bmp = MediaProcessor.frameAt(src.getAbsolutePath(), 300_000L);
                    if (bmp == null) bmp = MediaProcessor.frameAt(src.getAbsolutePath(), 0L);
                    if (bmp == null) bmp = MediaProcessor.frameAt(src.getAbsolutePath(), -1L);
                    if (bmp == null) bmp = MediaProcessor.placeholderBitmap();
                }
            }
            final boolean fok = ok && bmp != null;
            final Bitmap fbmp = bmp;
            final String fkind = kind;
            runOnUiThread(() -> {
                setBusy(false, null);
                if (!fok) {
                    toast(getString(R.string.m_err_process));
                    return;
                }
                Prefs.setMediaKind(MainActivity.this, fkind);
                Prefs.setMediaName(MainActivity.this, name);
                Prefs.setMediaReady(MainActivity.this, true);
                Prefs.resetTransform(MainActivity.this);
                showMedia(fbmp, new Transform());
            });
        }, "media-pick").start();
    }

    private void showMedia(Bitmap bmp, Transform t) {
        preview.setMedia(bmp, t);
        preview.setAlpha(0.5f);
        preview.animate().alpha(1f).setDuration(240).start();
        preview.setScaleX(0.97f);
        preview.setScaleY(0.97f);
        preview.animate().scaleX(1f).scaleY(1f).setDuration(260).start();
        if (emptyOverlay.getVisibility() == View.VISIBLE) {
            emptyOverlay.animate().alpha(0f).setDuration(160).withEndAction(() -> emptyOverlay.setVisibility(View.GONE)).start();
        }
        refreshState();
    }

    private void restoreMedia() {
        final File src = sourceFile();
        if (!Prefs.mediaReady(this)) {
            return;
        }
        if (!src.exists()) {
            Prefs.clearMedia(this);
            return;
        }
        final String kind = Prefs.mediaKind(this);
        final Transform t = Prefs.mediaTransform(this);
        new Thread(() -> {
            Bitmap bmp;
            if ("image".equals(kind)) {
                bmp = MediaProcessor.decodeScaled(src.getAbsolutePath(), 1440);
            } else {
                bmp = MediaProcessor.frameAt(src.getAbsolutePath(), 300_000L);
                if (bmp == null) bmp = MediaProcessor.frameAt(src.getAbsolutePath(), 0L);
            }
            if (bmp == null) bmp = MediaProcessor.placeholderBitmap();
            final Bitmap fb = bmp;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                preview.setMedia(fb, t);
                emptyOverlay.setVisibility(View.GONE);
                refreshState();
            });
        }, "media-restore").start();
    }

    private void onPlayClicked() {
        if (busy) return;
        if (Prefs.active(this)) {
            stopCamera();
            return;
        }
        if (!Prefs.mediaReady(this) || !sourceFile().exists()) {
            toast(getString(R.string.m_pick_first));
            return;
        }
        final String kind = Prefs.mediaKind(this);
        final Transform tr = preview.getTransform();
        setBusy(true, getString(R.string.m_starting));
        new Thread(() -> {
            if (!Root.isRoot()) {
                finishBusyWithError(getString(R.string.m_err_no_root));
                return;
            }
            final String target = Prefs.targetPackage(this);
            final String label = Deps.labelOf(this, target);
            if (!Deps.isPackageInstalled(this, target)) {
                finishBusyWithError(getString(R.string.m_err_not_installed, label));
                return;
            }
            main.post(() -> {
                if (busy) setBusyText(getString("video".equals(kind) ? R.string.m_processing_video : R.string.m_processing_image));
            });
            File out = mediaFile();
            StringBuilder err = new StringBuilder();
            boolean ok = MediaProcessor.normalize(this, sourceFile(), kind, out, tr, err);
            if (!ok) {
                finishBusyWithError(getString(R.string.m_err_process));
                return;
            }
            main.post(() -> { if (busy) setBusyText(getString(R.string.m_starting)); });
            Root.Result r = SpooferConfig.activate(this, target, out);
            if (!r.ok() || !r.out.contains("OK")) {
                finishBusyWithError(getString(R.string.m_err_activate));
                return;
            }
            Prefs.setActive(this, true);
            try {
                startForegroundService(new Intent(this, SpooferService.class).setAction(SpooferService.ACTION_START));
            } catch (Throwable t) {
                try { startService(new Intent(this, SpooferService.class).setAction(SpooferService.ACTION_START)); } catch (Throwable ignored) {}
            }
            runOnUiThread(() -> {
                setBusy(false, null);
                refreshState();
                playBtn.animate().scaleX(1.12f).scaleY(1.12f).setDuration(140).withEndAction(() ->
                        playBtn.animate().scaleX(1f).scaleY(1f).setDuration(160).start()).start();
                if (Prefs.autoOpen(MainActivity.this)) {
                    try {
                        Intent li = getPackageManager().getLaunchIntentForPackage(target);
                        if (li != null) startActivity(li);
                        else toast(getString(R.string.m_open_manually, label));
                    } catch (Throwable ignored) {}
                }
            });
        }, "spoofer-run").start();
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

    private void startDotPulse() {
        if (dotPulsing) return;
        dotPulsing = true;
        dotAnim = ObjectAnimator.ofFloat(statusDot, View.ALPHA, 1f, 0.25f);
        dotAnim.setDuration(700);
        dotAnim.setRepeatCount(ObjectAnimator.INFINITE);
        dotAnim.setRepeatMode(ObjectAnimator.REVERSE);
        dotAnim.start();
    }

    private void stopDotPulse() {
        dotPulsing = false;
        if (dotAnim != null) {
            dotAnim.cancel();
            dotAnim = null;
        }
        if (statusDot != null) statusDot.setAlpha(1f);
    }

    private void refreshState() {
        if (playBtn == null) return;
        String target = Prefs.targetPackage(this);
        String label = Deps.labelOf(this, target);
        boolean active = Prefs.active(this);
        boolean ready = Prefs.mediaReady(this) && sourceFile().exists();

        playBtn.setAvailable(active || ready);
        playBtn.setActive(active);
        playBtn.setContentDescription(getString(active ? R.string.m_cd_stop : R.string.m_cd_play));

        if (busy) {
            progressRow.setVisibility(View.VISIBLE);
            progressText.setText(busyText);
            statusChip.setVisibility(View.GONE);
            stopDotPulse();
        } else if (active) {
            progressRow.setVisibility(View.GONE);
            statusChip.setVisibility(View.VISIBLE);
            statusChipText.setText(getString(R.string.m_active, label));
            startDotPulse();
        } else {
            progressRow.setVisibility(View.GONE);
            statusChip.setVisibility(View.GONE);
            stopDotPulse();
        }
        if (!ready && !busy) {
            if (preview.hasMedia()) preview.clear();
            if (emptyOverlay.getVisibility() != View.VISIBLE) {
                emptyOverlay.setVisibility(View.VISIBLE);
                emptyOverlay.setAlpha(1f);
            }
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedLang != null && !appliedLang.equals(Lang.get(this))) {
            recreate();
            return;
        }
        refreshState();
    }

    @Override
    protected void onDestroy() {
        stopDotPulse();
        if (receiverRegistered) {
            try { unregisterReceiver(stateReceiver); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }
}
