package com.samilososami.instantspoofer;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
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
import com.samilososami.instantspoofer.util.Prefs;
import com.samilososami.instantspoofer.util.Root;

/** Full-screen first-run flow: welcome -> root -> dependencies -> target app. */
public class OnboardingActivity extends Activity {
    private static final int P_WELCOME = 0, P_ROOT = 1, P_DEPS = 2, P_TARGET = 3;

    private FrameLayout contentBox;
    private ImageButton backBtn;
    private View[] pages = new View[4];
    private View[] dots = new View[4];
    private int current = 0;
    private boolean fromSettings = false;

    private boolean rootOk = false;
    private boolean vectorOk = false, zygiskOk = false, modOk = false, checkingDeps = false;
    private boolean checkingRoot = false;

    // page 1
    private StatusRow rootRow;
    private TextView rootBtn, rootHint;
    // page 2
    private StatusRow rowVector, rowZygisk, rowModule;
    private TextView depsBtn, depsHint;
    // page 3
    private ImageView targetIcon;
    private TextView targetTitle, targetBody;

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

        // top bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int tp = Ui.dp(this, 12);
        top.setPadding(tp, Ui.dp(this, 8), tp, 0);
        backBtn = new ImageButton(this);
        backBtn.setImageResource(R.drawable.ic_back);
        backBtn.setColorFilter(0xFFFFFFFF);
        backBtn.setBackgroundResource(R.drawable.bg_circle_dark);
        backBtn.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        backBtn.setVisibility(View.INVISIBLE);
        backBtn.setOnClickListener(v -> goPage(current - 1));
        backBtn.setContentDescription("Atrás");
        top.addView(backBtn);
        View topSpacer = new View(this);
        topSpacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(topSpacer);
        root.addView(top, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        contentBox = new FrameLayout(this);
        root.addView(contentBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // dots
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

    // ---------- page scaffolding ----------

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

    private TextView mkButton(String text, int bgRes) {
        TextView b = Ui.text(this, text, 16, getColor(R.color.ig_text), Ui.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundResource(bgRes);
        b.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        Ui.press(b);
        return b;
    }

    private TextView title(String s) {
        TextView t = Ui.text(this, s, 26, getColor(R.color.ig_text), Ui.BOLD);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView body(String s) {
        TextView t = Ui.text(this, s, 15, getColor(R.color.ig_text_secondary), Ui.REGULAR);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        return t;
    }

    private LinearLayout featureRow(int iconRes, String head, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(lpBottom(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 16));
        FrameLayout badge = Ui.iconBadge(this, iconRes, 46);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46));
        badge.setLayoutParams(blp);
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

    /** Status card with a circle on the left that can be swapped between states. */
    private class StatusRow {
        final LinearLayout root;
        final FrameLayout circle;
        final TextView subtitle;

        StatusRow(String head) {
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

        void set(int state, String text) {
            circle.removeAllViews();
            FrameLayout c = Ui.statusCircle(OnboardingActivity.this, state, 26);
            circle.addView(c, new FrameLayout.LayoutParams(Ui.dp(OnboardingActivity.this, 26), Ui.dp(OnboardingActivity.this, 26)));
            subtitle.setText(text);
            Ui.pop(circle);
        }
    }

    // ---------- page 0: welcome ----------

    private LinearLayout buildWelcome() {
        LinearLayout ll = pageColumn();
        ll.setGravity(Gravity.CENTER_HORIZONTAL);
        ll.addView(new View(this), lp(1, Ui.dp(this, 18)));

        GradientTextView wm = new GradientTextView(this);
        wm.setText("InstantSpoofer");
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

        TextView hi = title("Bienvenido a InstantSpoofer.");
        hi.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        ll.addView(hi, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 18));

        TextView sub = body("Tu foto o vídeo, directo a la cámara de las historias de Instagram. Sin filtros, sin cortes: la cámara virtual emite lo que tú elijas.");
        ll.addView(sub, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));

        ll.addView(new View(this), lp(1, Ui.dp(this, 26)));

        ll.addView(featureRow(R.drawable.ic_image, "Elige una foto o un vídeo",
                "Verás una vista previa en formato historia 9:16 antes de empezar."));
        ll.addView(featureRow(R.drawable.ic_video, "Recorte automático",
                "Los vídeos se ajustan al máximo de 1 minuto que permite Instagram."));
        ll.addView(featureRow(R.drawable.ic_camera, "Cámara virtual",
                "Con un toque, sustituye la cámara dentro de Instagram. Aviso persistente y botón para detenerla."));

        ll.addView(new View(this), lp(1, Ui.dp(this, 8)));

        TextView btn = mkButton("Comenzar", R.drawable.bg_btn_gradient);
        btn.setOnClickListener(v -> goPage(P_ROOT));
        ll.addView(btn);
        return ll;
    }

    // ---------- page 1: root ----------

    private LinearLayout buildRootPage() {
        LinearLayout ll = pageColumn();
        ll.addView(new View(this), lp(1, Ui.dp(this, 6)));
        FrameLayout badge = Ui.iconBadge(this, R.drawable.ic_shield, 92);
        badge.setLayoutParams(lp(Ui.dp(this, 92), Ui.dp(this, 92)));
        ll.addView(badge);
        ll.addView(title("Acceso root"), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 20));
        ll.addView(body("InstantSpoofer necesita root para colocar el contenido en la app objetivo, activar el módulo en Vector y refrescarla automáticamente."),
                lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));
        ll.addView(new View(this), lp(1, Ui.dp(this, 22)));

        rootRow = new StatusRow("Root");
        ll.addView(rootRow.root);

        rootBtn = mkButton("Conceder acceso root", R.drawable.bg_btn_primary);
        ll.addView(rootBtn, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54), 10));
        rootHint = Ui.text(this, "Acepta la petición de KernelSU / Magisk cuando aparezca el diálogo.", 12,
                getColor(R.color.ig_text_tertiary), Ui.REGULAR);
        rootHint.setGravity(Gravity.CENTER);
        ll.addView(rootHint, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));

        rootBtn.setOnClickListener(v -> {
            if (rootOk) { goPage(P_DEPS); return; }
            checkRoot(true);
        });
        rootRow.set(0, "Comprobando…");
        return ll;
    }

    private void checkRoot(boolean interactive) {
        if (checkingRoot) return;
        checkingRoot = true;
        if (interactive) {
            rootBtn.setText("Esperando concesión…");
            rootBtn.setAlpha(0.6f);
            rootHint.setText("Acepta la petición de KernelSU / Magisk cuando aparezca el diálogo.");
        }
        new Thread(() -> {
            final boolean ok = Root.isRoot();
            runOnUiThread(() -> {
                checkingRoot = false;
                rootOk = ok;
                rootBtn.setAlpha(1f);
                if (ok) {
                    rootRow.set(1, "Root concedido");
                    rootBtn.setText("Continuar");
                    rootBtn.setBackgroundResource(R.drawable.bg_btn_gradient);
                    rootHint.setText("Todo listo. Pulsa continuar.");
                    Ui.pop(rootBtn);
                } else {
                    rootRow.set(0, "Sin root todavía");
                    rootBtn.setText("Conceder acceso root");
                    rootBtn.setBackgroundResource(R.drawable.bg_btn_primary);
                    if (interactive) {
                        rootHint.setText("No se concedió root. Abre KernelSU, permite el acceso a InstantSpoofer y vuelve a intentarlo.");
                        Toast.makeText(this, "Root no concedido", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }, "onboarding-root").start();
    }

    // ---------- page 2: dependencies ----------

    private LinearLayout buildDepsPage() {
        LinearLayout ll = pageColumn();
        ll.addView(new View(this), lp(1, Ui.dp(this, 6)));
        FrameLayout badge = Ui.iconBadge(this, R.drawable.ic_puzzle, 92);
        badge.setLayoutParams(lp(Ui.dp(this, 92), Ui.dp(this, 92)));
        ll.addView(badge);
        ll.addView(title("Dependencias"), lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 20));
        ll.addView(body("La cámara virtual se inyecta con un módulo Xposed. Necesitas Vector (o LSPosed) funcionando sobre Zygisk."),
                lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));
        ll.addView(new View(this), lp(1, Ui.dp(this, 20)));

        rowVector = new StatusRow("Vector / LSPosed");
        rowZygisk = new StatusRow("Zygisk (NeoZygisk, Zygisk Next…)");
        rowModule = new StatusRow("Módulo InstantSpoofer");
        ll.addView(rowVector.root);
        ll.addView(rowZygisk.root);
        ll.addView(rowModule.root);

        depsBtn = mkButton("Comprobar de nuevo", R.drawable.bg_btn_secondary);
        ll.addView(depsBtn, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54), 8));
        depsHint = Ui.text(this, "", 12, getColor(R.color.ig_text_tertiary), Ui.REGULAR);
        depsHint.setGravity(Gravity.CENTER);
        ll.addView(depsHint, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));

        depsBtn.setOnClickListener(v -> onDepsButton());
        rowVector.set(0, "Comprobando…");
        rowZygisk.set(0, "Comprobando…");
        rowModule.set(0, "Comprobando…");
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
                vectorOk = v; zygiskOk = z; modOk = m;
                rowVector.set(v ? 1 : 0, v ? "Detectado" : "No encontrado");
                rowZygisk.set(z ? 1 : 0, z ? "Detectado" : "No encontrado");
                rowModule.set(m ? 1 : 0, m ? "Activado en Vector" : (v ? "Pendiente de activar" : "Necesita Vector"));
                if (v && z && m) {
                    depsBtn.setText("Continuar");
                    depsBtn.setBackgroundResource(R.drawable.bg_btn_gradient);
                    depsHint.setText("Todo listo.");
                } else if (v && z) {
                    depsBtn.setText("Activar módulo automáticamente");
                    depsBtn.setBackgroundResource(R.drawable.bg_btn_primary);
                    depsHint.setText("Pulsa el botón para activar InstantSpoofer como módulo en Vector.");
                } else if (!z && v) {
                    depsBtn.setText("Comprobar de nuevo");
                    depsBtn.setBackgroundResource(R.drawable.bg_btn_secondary);
                    depsHint.setText("Instala NeoZygisk (u otro Zygisk) en KernelSU, reinicia y vuelve aquí.");
                } else {
                    depsBtn.setText("Comprobar de nuevo");
                    depsBtn.setBackgroundResource(R.drawable.bg_btn_secondary);
                    depsHint.setText("Instala Vector + NeoZygisk en KernelSU, reinicia y vuelve aquí.");
                }
                depsBtn.setAlpha(1f);
            });
        }, "onboarding-deps").start();
    }

    private void onDepsButton() {
        if (vectorOk && zygiskOk && modOk) { goPage(P_TARGET); return; }
        if (vectorOk && zygiskOk && !modOk) {
            if (checkingDeps) return;
            checkingDeps = true;
            depsBtn.setAlpha(0.6f);
            depsBtn.setText("Activando…");
            new Thread(() -> {
                final String out = Deps.enableModuleInVector();
                runOnUiThread(() -> {
                    checkingDeps = false;
                    checkDeps();
                    // if it is still disabled, tell the user what Vector said
                    Toast.makeText(this, out.isEmpty() ? "Módulo activado" : out, Toast.LENGTH_SHORT).show();
                });
            }, "onboarding-enable").start();
        } else {
            checkDeps();
        }
    }

    // ---------- page 3: target app ----------

    private LinearLayout buildTargetPage() {
        LinearLayout ll = pageColumn();
        ll.addView(new View(this), lp(1, Ui.dp(this, 10)));
        targetIcon = new ImageView(this);
        targetIcon.setLayoutParams(lp(Ui.dp(this, 84), Ui.dp(this, 84)));
        targetIcon.setColorFilter(0xFFFFFFFF);
        targetIcon.setImageResource(R.drawable.ic_camera);
        ll.addView(targetIcon);
        targetTitle = title("Buscando Instagram…");
        ll.addView(targetTitle, lpTop(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 20));
        targetBody = body("La app objetivo por defecto es Instagram. Puedes cambiarla por otra en cualquier momento desde Ajustes.");
        ll.addView(targetBody, lpTop(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 10));
        ll.addView(new View(this), lp(1, Ui.dp(this, 26)));

        TextView btn = mkButton("Entrar en InstantSpoofer", R.drawable.bg_btn_gradient);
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
            targetTitle.setText("Instagram listo");
            targetBody.setText("Instagram está instalado en este dispositivo. La app se abrirá directamente en Instagram al pulsar Iniciar.");
        } else {
            targetIcon.setColorFilter(0xFFFFFFFF);
            targetIcon.setImageResource(R.drawable.ic_camera);
            targetTitle.setText("Instagram no encontrado");
            targetBody.setText("No hemos encontrado Instagram en este dispositivo. Instálalo o elige otra app objetivo desde Ajustes.");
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

    // ---------- navigation ----------

    private void goPage(int idx) {
        if (idx < 0 || idx > 3 || idx == current) return;
        final View old = current >= 0 ? pages[current] : null;
        final View next = pages[idx];
        current = idx;
        backBtn.setVisibility(idx == P_WELCOME ? View.INVISIBLE : View.VISIBLE);
        for (int i = 0; i < 4; i++) {
            dots[i].setBackgroundResource(i == idx ? R.drawable.bg_dot_on : R.drawable.bg_dot_off);
            dots[i].animate().scaleX(i == idx ? 1.3f : 1f).scaleY(i == idx ? 1.3f : 1f).setDuration(180).start();
        }
        int dx = Ui.dp(this, 60);
        if (old != null) {
            old.animate().alpha(0f).translationX(-dx * 0.6f).setDuration(150).withEndAction(() -> {
                old.setVisibility(View.GONE);
                old.setAlpha(1f);
                old.setTranslationX(0f);
            }).start();
        }
        next.setVisibility(View.VISIBLE);
        next.setAlpha(0f);
        next.setTranslationX(idx > (old == null ? -1 : current) ? 0 : 0);
        next.animate().alpha(1f).translationX(0f).setDuration(280).start();
        next.setTranslationY(Ui.dp(this, 10));
        next.animate().translationY(0f).setDuration(300).start();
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
