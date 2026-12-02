package id.kurasi.app.ui;

import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import id.kurasi.app.util.Neo;

/**
 * Dasar untuk layar berisi daftar vertikal: judul + tombol kembali di atas,
 * lalu isi yang dibangun ulang setiap layar muncul.
 */
public abstract class ScrollScreenActivity extends BaseActivity {
    protected LinearLayout content;

    protected abstract String screenTitle();

    protected abstract void build();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Neo.BG);
        sv.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(12), dp(24), dp(32));
        sv.addView(content);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    /** Bangun ulang seluruh isi layar (header + build()). */
    protected void rebuild() {
        content.removeAllViews();
        LinearLayout header = Ui.header(this, screenTitle(), null, this::onBackTapped);
        decorateHeader(header);
        content.addView(header);
        build();
    }

    @Override
    protected void onUndone() {
        rebuild();
    }

    /** Layar yang butuh tombol tambahan di header menimpanya. */
    protected void decorateHeader(LinearLayout header) {
    }

    /** Dipanggil saat tombol kembali di header diketuk. Layar dengan isian bisa menimpanya. */
    protected void onBackTapped() {
        finish();
    }

    protected LinearLayout.LayoutParams wrapTop(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        return lp;
    }
}
