package id.kurasi.app.ui;

import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import id.kurasi.app.R;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.widget.KurasiWidget;

/** Layar PIN 4 angka, dengan opsi sidik jari atau wajah, dan jalan keluar lewat kunci layar HP kalau lupa PIN. */
public class LockActivity extends BaseActivity {
    /** Pembuktian untuk reset PIN: sidik jari, wajah, atau PIN/pola kunci layar HP. */
    private static final int DEVICE_OWNER = BiometricManager.Authenticators.BIOMETRIC_WEAK
            | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    private final StringBuilder entry = new StringBuilder();
    private LinearLayout dots;
    private TextView hint;
    private boolean waiting;
    private BiometricPrompt activePrompt;

    @Override
    protected boolean requiresLock() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // seluruh layar gelap, termasuk area status bar dan navigasi
        getWindow().setBackgroundDrawable(new ColorDrawable(Neo.STAGE));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(32), dp(16), dp(32), dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(scroll);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), scroll);
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // di layar pendek semuanya dirapatkan supaya keypad muat tanpa digulir
        boolean small = getResources().getConfiguration().screenHeightDp < 720;
        if (small) root.setPadding(dp(32), dp(4), dp(32), dp(4));
        root.addView(logo, new LinearLayout.LayoutParams(dp(small ? 72 : 124), dp(small ? 60 : 108)));

        TextView brand = new TextView(this, null, 0, R.style.Neo_Display);
        brand.setText("KURASI");
        brand.setTextSize(small ? 28 : 48);
        brand.setTextColor(Neo.STAGE_TEXT);
        root.addView(brand, wrap(0));
        hint = new TextView(this, null, 0, R.style.Neo_Mono);
        hint.setText("MASUKKAN PIN");
        hint.setTextColor(Neo.STAGE_MUTED);
        root.addView(hint, wrap(4));

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dl = wrap(small ? 8 : 22);
        dl.bottomMargin = dp(small ? 6 : 18);
        root.addView(dots, dl);

        GridLayout pad = new GridLayout(this);
        pad.setColumnCount(3);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫"};
        for (String k : keys) {
            TextView b = new TextView(this, null, 0, R.style.Neo_Display);
            b.setText(k);
            b.setTextSize(small ? 24 : 32);
            b.setTextColor(Neo.STAGE_TEXT);
            b.setGravity(Gravity.CENTER);
            if (!k.isEmpty()) {
                b.setBackgroundResource(R.drawable.bg_stage_button);
                b.setContentDescription("⌫".equals(k) ? "Hapus angka" : k);
                b.setOnClickListener(v -> press(k));
            }
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = dp(small ? 60 : 72);
            lp.height = dp(small ? 60 : 72);
            lp.setMargins(dp(10), dp(small ? 3 : 7), dp(10), dp(small ? 3 : 7));
            pad.addView(b, lp);
        }
        root.addView(pad, wrap(0));

        TextView forgot = new TextView(this, null, 0, R.style.Neo_Body);
        forgot.setText("Lupa PIN? Buka dengan kunci layar HP");
        forgot.setTextSize(14);
        forgot.setTextColor(Neo.PRIMARY);
        forgot.setGravity(Gravity.CENTER);
        forgot.setMinHeight(dp(48));
        forgot.setPadding(dp(12), 0, dp(12), 0);
        forgot.setClickable(true);
        forgot.setFocusable(true);
        forgot.setOnClickListener(v -> forgotPin());
        root.addView(forgot, wrap(small ? 0 : 8));
        drawDots();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                moveTaskToBack(true);
            }
        });

        if (Prefs.useBiometric(this) && BiometricManager.from(this).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS) {
            authenticate(new BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Buka Kurasi")
                    .setNegativeButtonText("Pakai PIN")
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .build(), this::unlock);
        }
    }

    private LinearLayout.LayoutParams wrap(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        return lp;
    }

    private void authenticate(BiometricPrompt.PromptInfo info, Runnable success) {
        if (activePrompt != null) activePrompt.cancelAuthentication();
        activePrompt = new BiometricPrompt(this, ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        success.run();
                    }
                });
        activePrompt.authenticate(info);
    }

    /** Lupa PIN: pemilik HP membuktikan diri dengan kunci layar, lalu PIN Kurasi dihapus. Data tidak disentuh. */
    private void forgotPin() {
        if (BiometricManager.from(this).canAuthenticate(DEVICE_OWNER) != BiometricManager.BIOMETRIC_SUCCESS) {
            NeoSheet s = new NeoSheet(this, "Belum bisa direset");
            s.body().addView(message("HP ini belum memakai kunci layar. Pasang PIN, pola, atau sidik jari di "
                    + "Pengaturan HP, lalu ketuk lagi \"Lupa PIN\"."));
            s.addButton("Mengerti", 0, null).show();
            return;
        }
        NeoSheet s = new NeoSheet(this, "Reset PIN?");
        s.body().addView(message("Buka kunci layar HP-mu. Setelah berhasil, PIN Kurasi dihapus dan kamu bisa "
                + "memasang yang baru di Pengaturan. Data koleksimu tetap utuh."));
        s.addButton("Lanjut", 0, () -> authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Reset PIN Kurasi")
                .setAllowedAuthenticators(DEVICE_OWNER)
                .build(), () -> {
            Prefs.setPin(this, "");
            Prefs.setUseBiometric(this, false);
            KurasiWidget.refresh(this);
            toast("PIN dihapus. Pasang PIN baru di Pengaturan.");
            unlock();
        }));
        s.addButton("Batal", 1, null).show();
    }

    private TextView message(String text) {
        TextView t = new TextView(this, null, 0, R.style.Neo_Body);
        t.setText(text);
        t.setTextSize(14);
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        showWait();
    }

    @Override
    protected void onPause() {
        super.onPause();
        hint.removeCallbacks(tick);
    }

    private final Runnable tick = this::showWait;

    /** Tampilkan hitung mundur selama PIN belum boleh dicoba lagi. Mengembalikan true selama masih menunggu. */
    private boolean showWait() {
        hint.removeCallbacks(tick);
        long wait = Prefs.pinWaitMs(this);
        if (wait > 0) {
            waiting = true;
            hint.setText("TUNGGU " + (wait + 999) / 1000 + " DETIK LAGI");
            hint.postDelayed(tick, 500);
            return true;
        }
        if (waiting) {
            waiting = false;
            hint.setText("MASUKKAN PIN");
        }
        return false;
    }

    private void press(String k) {
        if (showWait()) return;
        if ("⌫".equals(k)) {
            if (entry.length() > 0) entry.deleteCharAt(entry.length() - 1);
        } else if (entry.length() < 4) {
            entry.append(k);
        }
        drawDots();
        if (entry.length() == 4) {
            if (Prefs.checkPin(this, entry.toString())) {
                unlock();
            } else {
                Prefs.pinFailed(this);
                entry.setLength(0);
                hint.setText("PIN SALAH, COBA LAGI");
                drawDots();
                showWait();
            }
        }
    }

    private void drawDots() {
        dots.removeAllViews();
        for (int i = 0; i < 4; i++) {
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            boolean filled = i < entry.length();
            g.setColor(filled ? Neo.PRIMARY : 0);
            g.setStroke(dp(2), filled ? Neo.PRIMARY : Neo.STAGE_LINE);
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(20), dp(20));
            lp.setMargins(dp(8), 0, dp(8), 0);
            dots.addView(d, lp);
        }
    }

    private void unlock() {
        Prefs.pinSucceeded(this);
        Lock.markUnlocked();
        finish();
    }
}
