package id.kurasi.app.ui;

import android.content.Intent;
import android.widget.ImageView;

import androidx.viewpager2.widget.ViewPager2;

import id.kurasi.app.R;
import id.kurasi.app.ui.view.GlassDock;

/**
 * Dock melayang di bawah: Binder, Scan, Statistik, dan tambah item.
 * Menggeser lensa dock tidak menyeret halaman; halaman berganti saat jari dilepas. Menggeser halaman dengan jari
 * tetap menggerakkan lensa.
 */
public final class Dock {
    private Dock() {}

    private static final int[] ICONS = {R.id.dockBinder, R.id.dockScan, R.id.dockStats};

    public static void bind(BaseActivity a, ViewPager2 pager) {
        GlassDock dock = a.findViewById(R.id.dock);

        // pager -> dock: lensa mengikuti posisi halaman, termasuk posisi pecahan saat sedang digeser
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrolled(int position, float offset, int offsetPx) {
                dock.setProgress(position + offset);
                dock.invalidate(); // blur dihitung ulang karena isi di belakang dock bergeser
            }

            @Override
            public void onPageSelected(int position) {                dock.setProgress(position);
            }
        });

        // dock -> pager: halaman berganti di tempat dengan pudar singkat, lensa meluncur ke tab tujuan
        GlassDock.OnTabSelected open = index -> {
            dock.settle(index);
            if (pager.getCurrentItem() == index) return;
            pager.setCurrentItem(index, false);
            pager.setAlpha(0.35f);
            pager.animate().alpha(1f).setDuration(180).start();
        };
        dock.setListeners(open);

        // pendengar klik pada ikon tetap dipasang untuk pembaca layar (TalkBack) dan papan ketik
        for (int i = 0; i < ICONS.length; i++) {
            final int index = i;
            ImageView v = a.findViewById(ICONS[i]);
            v.setOnClickListener(x -> open.onSelected(index));
        }
        a.findViewById(R.id.dockAdd).setOnClickListener(v ->
                a.startActivity(new Intent().setClassName(a, "id.kurasi.app.ui.ItemFormActivity")));
    }
}
