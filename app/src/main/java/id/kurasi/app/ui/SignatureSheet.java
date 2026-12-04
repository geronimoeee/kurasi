package id.kurasi.app.ui;

import android.app.Activity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.SignatureView;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;

/** Tanda tangan di kartu, misalnya untuk barang yang ditandatangani langsung oleh pembuat atau idolanya. */
final class SignatureSheet {
    private SignatureSheet() {}

    private static final String[] INK_NAMES = {"Hitam", "Putih", "Emas", "Biru"};
    private static final int[] INKS = {0xFF111112, 0xFFFFFFFF, 0xFFE8B931, 0xFF1F4FD8};

    static void show(Activity a, Item item, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Tanda tangan di kartu");
        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setText("Tulis dengan jari. Tanda tangannya tampil di pojok foto kartu, juga saat kartu dibagikan.");
        info.setTextSize(14);
        s.body().addView(info);

        SignatureView pad = new SignatureView(a, Neo.WHITE);
        pad.setBackground(Neo.flat(a, Neo.WHITE, 16));
        pad.setClipToOutline(true);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Neo.dp(a, 190));
        pl.topMargin = Neo.dp(a, 12);
        s.body().addView(pad, pl);

        s.body().addView(Ui.label(a, "Warna tinta"));
        LinearLayout inks = new LinearLayout(a);
        List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < INKS.length; i++) {
            final int index = i;
            TextView chip = Ui.chip(a, INK_NAMES[i], i == 0, null);
            chip.setOnClickListener(v -> {
                for (int k = 0; k < chips.size(); k++) chips.get(k).setSelected(k == index);
                pad.setInk(INKS[index]);
                // tinta terang ditulis di atas latar gelap supaya terlihat
                boolean light = index == 1 || index == 2;
                pad.setBackdrop(light ? Neo.STAGE : Neo.WHITE);
            });
            chips.add(chip);
            inks.addView(chip);
        }
        s.body().addView(inks);

        s.body().addView(Ui.button(a, "Simpan tanda tangan", 0, v -> {
            if (pad.isEmpty()) {
                android.widget.Toast.makeText(a, "Tanda tangannya belum ditulis", android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            android.graphics.Bitmap bmp = pad.export(900);
            s.dismiss();
            new Thread(() -> {
                try {
                    String path = ImageStore.savePng(a, bmp);
                    Repo.get(a).setSignature(item.id, path);
                    a.runOnUiThread(after);
                } catch (Exception e) {
                    a.runOnUiThread(() -> android.widget.Toast.makeText(a, "Gagal menyimpan tanda tangan",
                            android.widget.Toast.LENGTH_SHORT).show());
                }
            }).start();
        }), Ui.fullWidth(a, 58, 14));
        s.body().addView(Ui.button(a, "Ulangi", 1, v -> pad.clear()), Ui.fullWidth(a, 54, 10));
        if (item.signature != null && !item.signature.isEmpty()) {
            s.addButton("Hapus tanda tangan", 2, () -> {
                Repo.get(a).setSignature(item.id, "");
                after.run();
            });
        }
        s.show();
    }
}
