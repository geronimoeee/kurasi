package id.kurasi.app.ui;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Trash;
import id.kurasi.app.data.Repo;
import id.kurasi.app.data.TrashRule;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.widget.KurasiWidget;

/** Tempat sampah: item yang dihapus menunggu di sini sebelum dibuang selamanya. */
public class TrashActivity extends ScrollScreenActivity {

    @Override
    protected String screenTitle() {
        return "Tempat sampah";
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        long now = System.currentTimeMillis();
        repo.purgeTrash(now);
        List<Trash> list = repo.trash();

        TextView intro = new TextView(this, null, 0, R.style.Neo_Body);
        intro.setText(list.isEmpty() ? "Tempat sampah kosong. Item yang kamu hapus akan muncul di sini."
                : "Item di sini dibuang selamanya setelah " + TrashRule.KEEP_DAYS + " hari. Ketuk untuk memulihkan.");
        intro.setTextSize(14);
        content.addView(intro, wrapTop(16));

        for (Trash t : list) content.addView(row(t, now), wrapTop(12));

        if (!list.isEmpty()) {
            content.addView(Ui.button(this, "Kosongkan tempat sampah", 2, v ->
                    new NeoSheet(this, "Kosongkan sampah?")
                            .addButton("Ya, buang " + list.size() + " item selamanya", 2, () -> {
                                repo.emptyTrash();
                                toast("Tempat sampah dikosongkan");
                                rebuild();
                            })
                            .addButton("Batal", 1, null)
                            .show()), Ui.fullWidth(this, 58, 24));
        }
    }

    private View row(Trash t, long now) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(10), dp(10), dp(14), dp(14));
        box.setOnClickListener(v -> actions(t));
        box.addView(Ui.thumb(this, t.photo), new LinearLayout.LayoutParams(dp(64), dp(64)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Display);
        name.setText(t.name.toUpperCase(Locale.ROOT));
        name.setTextSize(20);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);
        TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
        meta.setText((t.code + " · " + t.collectionName).toUpperCase(Locale.ROOT));
        info.addView(meta);
        int left = TrashRule.daysLeft(t.deletedAt, now);
        TextView tag = new TextView(this, null, 0, R.style.Neo_Mono);
        tag.setTextSize(10);
        tag.setText("SISA " + left + " HARI");
        tag.setBackground(Neo.flat(this, left <= 3 ? Neo.PINK : left <= 7 ? Neo.ORANGE : Neo.COMMON, 99));
        tag.setTextColor(Neo.ON_FILL);
        tag.setPadding(dp(8), dp(1), dp(8), dp(1));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = dp(6);
        info.addView(tag, tl);

        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(12));
        box.addView(info, il);
        return box;
    }

    private void actions(Trash t) {
        Repo repo = Repo.get(this);
        TextView when = new TextView(this, null, 0, R.style.Neo_Body);
        when.setText("Dihapus " + Fmt.date(t.deletedAt) + ".");
        when.setTextSize(14);
        NeoSheet s = new NeoSheet(this, t.name);
        s.body().addView(when);
        s.addButton("Pulihkan", 0, () -> {
            long id = repo.restoreTrash(t.id);
            if (id == 0) {
                toast("Item tidak bisa dipulihkan");
                return;
            }
            KurasiWidget.refresh(this);
            toast("Item dipulihkan");
            startActivity(new Intent(this, CardActivity.class).putExtra("id", id));
        });
        s.addButton("Hapus selamanya", 2, () -> new NeoSheet(this, "Hapus selamanya?")
                .addButton("Ya, hapus selamanya", 2, () -> {
                    repo.deleteTrash(t.id);
                    rebuild();
                })
                .addButton("Batal", 1, null)
                .show());
        s.show();
    }
}
