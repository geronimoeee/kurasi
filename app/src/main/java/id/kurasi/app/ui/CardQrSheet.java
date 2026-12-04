package id.kurasi.app.ui;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.util.CardCode;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.QrUtil;

/** Kirim kartu ke teman tanpa internet: teman memindai QR ini dari HP-nya. */
final class CardQrSheet {
    private CardQrSheet() {}

    static void show(Activity a, Item item, Models.Collection col) {
        boolean hidden = Prefs.hideValue(a);
        boolean[] withValue = {!hidden && item.value > 0};
        NeoSheet s = new NeoSheet(a, "Kirim lewat QR");
        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setText("Minta temanmu memindai QR ini dari menu Scan di Kurasi, kartunya bisa langsung disimpan ke "
                + "wishlist-nya. Kamera HP biasa juga bisa membaca isinya. Foto tidak ikut.");
        info.setTextSize(14);
        s.body().addView(info);

        ImageView qr = new ImageView(a);
        qr.setBackground(Neo.flat(a, Neo.WHITE, 18));
        int pad = Neo.dp(a, 14);
        qr.setPadding(pad, pad, pad, pad);
        qr.setAdjustViewBounds(true);
        qr.setContentDescription("Kode QR kartu " + item.name);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ql.topMargin = Neo.dp(a, 14);
        s.body().addView(qr, ql);

        Bitmap[] shown = new Bitmap[1];
        Runnable draw = () -> {
            shown[0] = QrUtil.textBitmap(CardCode.text(card(item, col, withValue[0], Prefs.ownerName(a))), 900);
            qr.setImageBitmap(shown[0]);
        };
        draw.run();

        if (item.value > 0) {
            TextView chip = Ui.chip(a, "Sertakan nilai " + (hidden ? "" : Fmt.jt(item.value)), withValue[0], null);
            chip.setOnClickListener(v -> {
                withValue[0] = !withValue[0];
                chip.setSelected(withValue[0]);
                draw.run();
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.topMargin = Neo.dp(a, 12);
            s.body().addView(chip, cl);
        }
        s.addButton("Bagikan gambar QR", 0, () -> CardShare.sharePng(a, framed(shown[0]),
                "qr_" + item.code + ".png", "Kartu " + item.name + " dari Kurasi", "Bagikan QR kartu"));
        s.addButton("Tutup", 1, null);
        s.show();
    }

    static CardCode.Card card(Item item, Models.Collection col, boolean withValue, String owner) {
        CardCode.Card c = new CardCode.Card();
        c.name = item.name;
        c.collection = col == null ? item.collectionName : col.name;
        c.condition = item.condition;
        c.value = withValue ? item.value : 0;
        c.from = owner;
        if (col != null) {
            for (Models.FieldDef f : col.fields) {
                String v = item.values.get(f.id);
                if (v == null || v.trim().isEmpty()) continue;
                if (Models.T_DATE.equals(f.type)) {
                    try {
                        v = Fmt.date(Long.parseLong(v));
                    } catch (NumberFormatException ignored) {
                    }
                }
                c.details.add(new String[]{f.name, v});
            }
        }
        return c;
    }

    /** QR dengan tepi putih, supaya tetap terbaca saat dibuka di galeri berlatar gelap. */
    private static Bitmap framed(Bitmap qr) {
        int m = qr.getWidth() / 10;
        Bitmap out = Bitmap.createBitmap(qr.getWidth() + 2 * m, qr.getHeight() + 2 * m, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        cv.drawColor(Neo.WHITE);
        cv.drawBitmap(qr, m, m, new Paint());
        return out;
    }
}
