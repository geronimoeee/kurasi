package id.kurasi.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.AuditSession;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;

/**
 * Cek koleksi: mencocokkan barang yang ada di rak dengan catatan. Barang ditandai lewat scan QR beruntun
 * atau dicentang manual. Barang yang sedang dipinjam tidak dihitung hilang.
 */
public class AuditActivity extends ScrollScreenActivity {
    private static final int SHOWN = 30;

    /** Bagian daftar yang sudah diminta tampil semua. */
    private final Set<String> expanded = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            ArrayList<String> open = savedInstanceState.getStringArrayList("expanded");
            if (open != null) expanded.addAll(open);
        }
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList("expanded", new ArrayList<>(expanded));
    }

    @Override
    protected String screenTitle() {
        return "Cek koleksi";
    }

    /** Pengecekan yang sedang berjalan, atau null. Pengecekan untuk koleksi yang sudah dihapus dibuang. */
    static AuditSession current(android.content.Context c) {
        AuditSession s = AuditSession.decode(Prefs.auditSession(c));
        if (s != null && s.collectionId > 0 && Repo.get(c).collection(s.collectionId) == null) {
            Prefs.setAuditSession(c, "");
            return null;
        }
        return s;
    }

    static String scopeName(android.content.Context c, long collectionId) {
        Collection col = collectionId > 0 ? Repo.get(c).collection(collectionId) : null;
        return col == null ? "Semua koleksi" : col.name;
    }

    @Override
    protected void build() {
        AuditSession session = current(this);
        if (session == null) buildStart();
        else buildProgress(session);
    }

    // ------------------------------------------------------------ belum mulai

    private void buildStart() {
        Repo repo = Repo.get(this);
        LinearLayout intro = stage();
        intro.addView(stageText("Apakah semua barangmu masih ada?", R.style.Neo_Display, 26, Neo.STAGE_TEXT));
        TextView how = stageText("Pilih cakupan, lalu scan label QR satu per satu atau centang manual. "
                + "Barang yang belum ditemukan akan terlihat.", R.style.Neo_Body, 14, Neo.STAGE_MUTED);
        intro.addView(how, wrapTop(6));
        String[] last = Prefs.auditLast(this).split("\n", 4);
        if (last.length == 4) {
            try {
                TextView t = stageText(("Cek terakhir " + Fmt.date(Long.parseLong(last[0])) + " · " + last[3] + " · "
                        + last[1] + " dari " + last[2] + " ditemukan"), R.style.Neo_Mono, 11, Neo.PRIMARY);
                intro.addView(t, wrapTop(12));
            } catch (NumberFormatException ignored) {
                // catatan rusak diabaikan
            }
        }
        content.addView(intro, wrapTop(14));

        List<Item> owned = repo.items(0, Models.S_OWNED, null);
        if (owned.isEmpty()) {
            content.addView(note("Belum ada barang yang bisa dicek. Tambahkan item dulu di Binder."), wrapTop(16));
            return;
        }
        content.addView(Ui.label(this, "Mulai cek"));
        content.addView(scopeRow(0, "Semua koleksi", Neo.PRIMARY, owned.size()), wrapTop(6));
        for (Collection col : repo.collections()) {
            int n = 0;
            for (Item it : owned) if (it.collectionId == col.id) n++;
            if (n > 0) content.addView(scopeRow(col.id, col.name, Neo.soften(col.color), n), wrapTop(12));
        }
    }

    private View scopeRow(long collectionId, String name, int color, int count) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(14), dp(14), dp(16), dp(18));
        box.setOnClickListener(v -> {
            Prefs.setAuditSession(this, new AuditSession(collectionId, System.currentTimeMillis()).encode());
            expanded.clear();
            rebuild();
        });
        View dot = new View(this);
        dot.setBackground(Neo.flat(this, color, 99));
        box.addView(dot, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView n = new TextView(this, null, 0, R.style.Neo_Display);
        n.setText(name.toUpperCase(Locale.ROOT));
        n.setTextSize(20);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nl.setMarginStart(dp(12));
        box.addView(n, nl);
        TextView c = new TextView(this, null, 0, R.style.Neo_Label);
        c.setText(count + " BARANG");
        box.addView(c);
        return box;
    }

    // ------------------------------------------------------------ sedang berjalan

    private void buildProgress(AuditSession session) {
        List<Item> missing = new ArrayList<>(), found = new ArrayList<>(), away = new ArrayList<>();
        for (Item it : Repo.get(this).items(session.collectionId, Models.S_OWNED, null, Repo.SORT_NAME)) {
            // pesanan yang belum datang memang belum ada di rak
            if (it.onOrder) continue;
            if (it.loaned) away.add(it);
            else if (session.has(it.code)) found.add(it);
            else missing.add(it);
        }
        int total = missing.size() + found.size();

        LinearLayout panel = stage();
        panel.addView(stageText((scopeName(this, session.collectionId) + " · mulai " + Fmt.date(session.startedAt))
                .toUpperCase(Locale.ROOT), R.style.Neo_Mono, 11, Neo.STAGE_MUTED));
        panel.addView(stageText(found.size() + " / " + total, R.style.Neo_Display, 64, Neo.STAGE_TEXT), wrapTop(8));
        panel.addView(stageText(total > 0 && missing.isEmpty() ? "Semua barang ditemukan" : "barang ditemukan",
                R.style.Neo_Body, 14, missing.isEmpty() ? Neo.MINT : Neo.STAGE_MUTED), wrapTop(2));
        LinearLayout track = new LinearLayout(this);
        track.setBackground(Neo.flatOnFill(this, Neo.STAGE_LINE, 8));
        int pct = total == 0 ? 0 : found.size() * 100 / total;
        View fill = new View(this);
        fill.setBackground(Neo.flatOnFill(this, missing.isEmpty() ? Neo.MINT : Neo.PRIMARY, 8));
        track.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, pct));
        track.addView(new View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100 - pct));
        LinearLayout.LayoutParams tl = wrapTop(12);
        tl.height = dp(14);
        panel.addView(track, tl);
        content.addView(panel, wrapTop(14));

        if (!missing.isEmpty()) {
            content.addView(Ui.button(this, "Scan QR barang", 0, v ->
                    startActivity(new Intent(this, AuditScanActivity.class))), Ui.fullWidth(this, 58, 16));
        }
        section(session, "Belum ditemukan", missing, "Ketuk untuk centang manual");
        section(session, "Sedang dipinjam, tidak dihitung", away, null);
        section(session, "Sudah ditemukan", found, "Ketuk untuk batalkan centang");

        content.addView(Ui.button(this, "Selesaikan cek", missing.isEmpty() ? 0 : 1,
                v -> finishSheet(session, found.size(), total, missing)), Ui.fullWidth(this, 58, 24));
        content.addView(Ui.button(this, "Batalkan cek", 2, v -> new NeoSheet(this, "Batalkan cek?")
                .addButton("Lanjut mengecek", 0, null)
                .addButton("Ya, batalkan", 2, () -> {
                    Prefs.setAuditSession(this, "");
                    rebuild();
                })
                .show()), Ui.fullWidth(this, 58, 12));
    }

    private void section(AuditSession session, String title, List<Item> items, String hint) {
        if (items.isEmpty()) return;
        content.addView(Ui.label(this, title + " · " + items.size()));
        if (hint != null) content.addView(note(hint));
        boolean all = expanded.contains(title);
        int shown = all ? items.size() : Math.min(items.size(), SHOWN);
        for (int i = 0; i < shown; i++) content.addView(itemRow(session, items.get(i)), wrapTop(10));
        if (shown < items.size()) {
            content.addView(Ui.button(this, "Tampilkan " + (items.size() - shown) + " lainnya", 1, v -> {
                expanded.add(title);
                rebuild();
            }), Ui.fullWidth(this, 54, 12));
        }
    }

    private View itemRow(AuditSession session, Item it) {
        boolean checked = session.has(it.code);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.flat(this, Neo.PAPER, 16));
        box.setPadding(dp(10), dp(8), dp(12), dp(8));
        box.addView(Ui.thumb(this, it.photo), new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(it.name);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);
        TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
        meta.setText((it.code + " · " + it.collectionName).toUpperCase(Locale.ROOT));
        info.addView(meta);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(12));
        il.setMarginEnd(dp(8));
        box.addView(info, il);

        if (it.loaned) {
            // barang di tangan orang lain: dibuka kartunya untuk dicatat kembali
            box.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", it.id)));
            return box;
        }
        ImageView mark = new ImageView(this);
        mark.setBackground(Neo.flat(this, checked ? Neo.MINT : Neo.BG, 99));
        mark.setPadding(dp(7), dp(7), dp(7), dp(7));
        if (checked) {
            mark.setImageResource(R.drawable.ic_check);
            mark.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.ON_FILL));
        }
        box.addView(mark, new LinearLayout.LayoutParams(dp(34), dp(34)));
        box.setContentDescription(it.name + (checked ? ", sudah ditemukan" : ", belum ditemukan"));
        box.setOnClickListener(v -> {
            if (checked) session.unmark(it.code);
            else session.mark(it.code);
            Prefs.setAuditSession(this, session.encode());
            rebuild();
        });
        return box;
    }

    private void finishSheet(AuditSession session, int found, int total, List<Item> missing) {
        String scope = scopeName(this, session.collectionId);
        StringBuilder report = new StringBuilder("Cek koleksi Kurasi, " + Fmt.date(System.currentTimeMillis())
                + "\n" + scope + ": " + found + " dari " + total + " barang ditemukan.");
        if (!missing.isEmpty()) {
            report.append("\n\nBelum ditemukan:");
            for (Item it : missing) report.append("\n- ").append(it.code).append(' ').append(it.name);
        }

        NeoSheet s = new NeoSheet(this, missing.isEmpty() ? "Lengkap" : "Ada yang belum ketemu");
        s.body().addView(note(missing.isEmpty()
                ? found + " dari " + total + " barang ditemukan."
                : found + " dari " + total + " barang ditemukan. " + missing.size()
                + " barang belum ketemu dan tercantum di hasil yang bisa dibagikan."));
        s.addButton("Simpan hasil dan selesai", 0, () -> {
            Prefs.setAuditLast(this, System.currentTimeMillis() + "\n" + found + "\n" + total + "\n" + scope);
            Prefs.setAuditSession(this, "");
            toast("Hasil cek disimpan");
            rebuild();
        });
        s.addButton("Bagikan hasil", 1, () -> startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, report.toString()), "Bagikan hasil cek")));
        s.addButton("Lanjut mengecek", 1, null);
        s.show();
    }

    // ------------------------------------------------------------ komponen

    private LinearLayout stage() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_stage);
        box.setPadding(dp(18), dp(16), dp(18), dp(18));
        return box;
    }

    private TextView stageText(String text, int style, int sizeSp, int color) {
        TextView t = new TextView(this, null, 0, style);
        t.setText(text);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        return t;
    }

    private TextView note(String text) {
        TextView t = new TextView(this, null, 0, R.style.Neo_Body);
        t.setText(text);
        t.setTextSize(13);
        return t;
    }
}
