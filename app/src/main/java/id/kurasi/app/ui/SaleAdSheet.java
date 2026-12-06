package id.kurasi.app.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.ItemPhotos;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.util.AdCollage;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.SaleAd;

/** Iklan jual: teks siap tempel ke marketplace, dan gambar berisi foto-foto barangnya. */
final class SaleAdSheet {
    private SaleAdSheet() {}

    static void show(Activity a, Item item, Models.Collection col) {
        SaleAd.Input in = new SaleAd.Input();
        in.name = item.name;
        in.condition = item.condition;
        in.extras = item.extras;
        in.acquiredAt = item.acquiredAt;
        in.note = item.note;
        in.nego = true;
        in.details = details(item, col);
        // saat angka disamarkan, harga tidak diisikan otomatis supaya tidak terlihat orang di sebelah
        in.price = Prefs.hideValue(a) ? 0 : item.value;

        NeoSheet s = new NeoSheet(a, "Iklan jual");
        s.body().addView(Ui.label(a, "Harga yang ditawarkan"));
        EditText price = new EditText(a, null, 0, R.style.Neo_Input);
        price.setHint("Kosongkan kalau harga lewat pesan");
        price.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (in.price > 0) price.setText(String.format(new java.util.Locale("id", "ID"), "%,d", in.price));
        s.body().addView(price, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Neo.dp(a, 48)));

        LinearLayout options = new LinearLayout(a);
        TextView nego = Ui.chip(a, "Bisa nego", true, null);
        TextView note = Ui.chip(a, "Sertakan catatan", false, null);
        options.addView(nego);
        if (!item.note.trim().isEmpty()) options.addView(note);
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ol.topMargin = Neo.dp(a, 10);
        s.body().addView(options, ol);

        s.body().addView(Ui.label(a, "Teks iklan (boleh diubah)"));
        EditText text = new EditText(a, null, 0, R.style.Neo_Input);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setSingleLine(false);
        text.setMinLines(6);
        text.setGravity(Gravity.TOP);
        text.setTextSize(14);
        text.setPadding(Neo.dp(a, 14), Neo.dp(a, 12), Neo.dp(a, 14), Neo.dp(a, 12));
        s.body().addView(text, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        Runnable refresh = () -> text.setText(SaleAd.text(in, System.currentTimeMillis()));
        price.addTextChangedListener(new MoneyWatcher(price, () -> {
            in.price = Fmt.parseMoney(price.getText());
            refresh.run();
        }));
        nego.setOnClickListener(v -> {
            in.nego = !in.nego;
            nego.setSelected(in.nego);
            refresh.run();
        });
        note.setOnClickListener(v -> {
            in.withNote = !in.withNote;
            note.setSelected(in.withNote);
            refresh.run();
        });
        refresh.run();

        s.addButton("Bagikan foto dan teks", 0, () -> {
            String priceText = in.price > 0 ? Fmt.rp(in.price) + (in.nego ? " · nego" : "") : "Harga lewat pesan";
            CardShare.sharePng(a, AdCollage.build(a, ItemPhotos.all(item), item.name, priceText),
                    "iklan_" + item.code + ".png", text.getText().toString(), "Bagikan iklan");
        });
        s.addButton("Salin teks saja", 1, () -> {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Iklan " + item.name, text.getText().toString()));
            Toast.makeText(a, "Teks iklan disalin", Toast.LENGTH_SHORT).show();
        });
        s.show();
    }

    /** Isian detail koleksi untuk iklan, tanggal ditulis terbaca. */
    private static List<String[]> details(Item item, Models.Collection col) {
        List<String[]> out = new ArrayList<>();
        if (col == null) return out;
        for (Models.FieldDef f : col.fields) {
            String v = item.values.get(f.id);
            if (v == null || v.trim().isEmpty()) continue;
            if (Models.T_DATE.equals(f.type)) {
                try {
                    v = Fmt.date(Long.parseLong(v));
                } catch (NumberFormatException ignored) {
                }
            }
            out.add(new String[]{f.name, v});
        }
        return out;
    }
}
