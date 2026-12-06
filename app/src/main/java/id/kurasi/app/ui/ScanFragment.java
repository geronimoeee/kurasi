package id.kurasi.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;
import id.kurasi.app.data.SharedCard;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.CardCode;
import id.kurasi.app.util.LoanReceipt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.QrUtil;
import id.kurasi.app.util.Rarity;
import id.kurasi.app.widget.KurasiWidget;

/** Pindai QR di barang: buka kartunya atau catat peminjaman/pengembalian. */
public class ScanFragment extends ScreenFragment {
    private DecoratedBarcodeView scanner;
    private Repo repo;
    private boolean busy;
    private boolean keepBusy;
    private long lastWarn;

    private final ActivityResultLauncher<String> askCamera = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) scanner.resume();
                else {
                    toast("Scan QR butuh izin kamera. Aktifkan lewat Pengaturan HP.");
                    goHome();
                }
            });

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_scan, container, false);
        repo = Repo.get(ctx());
        scanner = root.findViewById(R.id.scanner);
        scanner.setStatusText("");
        root.findViewById(R.id.btnClose).setOnClickListener(v -> goHome());

        // senter untuk memindai di tempat gelap, hanya tampil kalau HP punya lampu kilat
        android.widget.ImageView torch = root.findViewById(R.id.btnTorch);
        if (ctx().getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            torch.setVisibility(android.view.View.VISIBLE);
            final boolean[] on = {false};
            torch.setOnClickListener(v -> {
                on[0] = !on[0];
                if (on[0]) scanner.setTorchOn();
                else scanner.setTorchOff();
                torch.setBackground(on[0] ? Neo.card(ctx(), Neo.PRIMARY, 99, 3) : Neo.card(ctx(), Neo.PAPER, 99, 3));
                torch.setImageTintList(android.content.res.ColorStateList.valueOf(on[0] ? Neo.ON_FILL : Neo.INK));
                torch.setContentDescription(on[0] ? "Matikan senter" : "Nyalakan senter");
            });
        }
        BarcodeCallback cb = result -> onRead(result.getText(),
                result.getBarcodeFormat() == com.google.zxing.BarcodeFormat.QR_CODE);
        scanner.decodeContinuous(cb);
        return root;
    }

    /** Isi kode yang terbaca: label barang, label lokasi, bukti pinjam, kartu teman, atau barcode kemasan. */
    private void onRead(String text, boolean qr) {
        if (busy || text == null) return;
        if (!qr) {
            String barcode = id.kurasi.app.util.Barcodes.fromScan(text);
            if (barcode == null) {
                warn("Barcode ini tidak berisi angka produk.");
                return;
            }
            busy = true;
            scanner.pause();
            showBarcode(barcode);
            return;
        }
        String place = QrUtil.parseLocation(text);
        if (place != null) {
            busy = true;
            scanner.pause();
            showLocation(place);
            return;
        }
        CardCode.Card shared = CardCode.parse(text);
        if (shared != null) {
            busy = true;
            scanner.pause();
            showShared(shared);
            return;
        }
        List<String> receipt = LoanReceipt.codes(text);
        if (receipt != null) {
            busy = true;
            scanner.pause();
            showReceipt(receipt);
            return;
        }
        if (id.kurasi.app.util.Transfer.Ticket.parse(text) != null) {
            busy = true;
            scanner.pause();
            startActivity(new Intent(ctx(), MoveActivity.class).putExtra(MoveActivity.EXTRA_TICKET, text));
            busy = false;
            return;
        }
        String code = QrUtil.parse(text);
        if (code == null) {
            warn("QR ini bukan dari Kurasi. Arahkan ke label QR yang dicetak dari aplikasi ini.");
            return;
        }
        Item it = repo.itemByCode(code);
        if (it == null) {
            warn("Kartu " + code + " tidak ada di binder ini, mungkin sudah dihapus.");
            return;
        }
        busy = true;
        scanner.pause();
        showFound(it);
    }

    /** Kembali ke halaman Binder di pager. */
    private void goHome() {
        if (requireActivity() instanceof BinderActivity) ((BinderActivity) requireActivity()).goToPage(0);
    }

    private void warn(String msg) {
        long now = System.currentTimeMillis();
        if (now - lastWarn > 2500) {
            lastWarn = now;
            toast(msg);
        }
    }

    private void showFound(Item it) {
        Loan active = repo.activeLoan(it.id);
        NeoSheet s = new NeoSheet(ctx(), it.name);
        LinearLayout body = s.body();
        TextView t = new TextView(ctx(), null, 0, R.style.Neo_Mono);
        boolean owned = Models.S_OWNED.equals(it.status) && !it.onOrder;
        String status = it.onOrder && Models.S_OWNED.equals(it.status) ? "DIPESAN, BELUM DATANG" : active != null ? "DIPINJAM " + active.borrower.toUpperCase(java.util.Locale.ROOT) + " · KEMBALI " + Fmt.date(active.dueAt).toUpperCase(java.util.Locale.ROOT)
                : owned ? (it.location.isEmpty() ? "DIMILIKI · DI RAK"
                : "DISIMPAN DI " + it.location.toUpperCase(java.util.Locale.ROOT)) : Models.S_SOLD.equals(it.status) ? "SUDAH TERJUAL" : "MASIH DI WISHLIST";
        t.setText(it.code + " · " + Rarity.of(it.score).label + "\n" + status);
        body.addView(t);
        keepBusy = false;
        if (active != null || owned) {
            s.addButton(active != null ? "Tandai sudah kembali" : "Pinjamkan", 0, () -> {
                // pemindai tetap berhenti sampai sheet peminjaman ditutup, supaya QR yang sama
                // tidak terbaca lagi dan membuka sheet kedua
                keepBusy = true;
                LoanSheet.show(requireActivity(), it, null).onDismiss(() -> {
                    busy = false;
                    if (isAdded() && isResumed()) scanner.resume();
                });
            });
        }
        s.addButton("Buka kartu", 1, () ->
                startActivity(new Intent(ctx(), CardActivity.class).putExtra("id", it.id)));
        s.onDismiss(() -> {
            if (keepBusy) return;
            busy = false;
            if (isAdded() && isResumed()) scanner.resume();
        });
        s.show();
    }

    /** Label QR lokasi simpan: tampilkan barang yang tercatat di sana. */
    private void showLocation(String place) {
        NeoSheet s = new NeoSheet(ctx(), place);
        List<Item> here = new ArrayList<>();
        for (Item it : repo.items(0, Models.S_OWNED, null)) if (it.location.equalsIgnoreCase(place)) here.add(it);
        TextView t = new TextView(ctx(), null, 0, R.style.Neo_Label);
        t.setText(here.isEmpty() ? "BELUM ADA BARANG YANG TERCATAT DI SINI" : here.size() + " BARANG DI SINI");
        s.body().addView(t);
        for (int i = 0; i < Math.min(12, here.size()); i++) {
            Item it = here.get(i);
            TextView row = new TextView(ctx(), null, 0, R.style.Neo_Body);
            row.setText(it.code + " · " + it.name + (it.loaned ? " (dipinjam)" : ""));
            row.setBackground(Neo.flat(ctx(), Neo.PAPER, 12));
            row.setPadding(Neo.dp(ctx(), 12), Neo.dp(ctx(), 9), Neo.dp(ctx(), 12), Neo.dp(ctx(), 9));
            row.setOnClickListener(v -> {
                s.dismiss();
                startActivity(new Intent(ctx(), CardActivity.class).putExtra("id", it.id));
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.topMargin = Neo.dp(ctx(), 8);
            s.body().addView(row, rl);
        }
        if (here.size() > 12) {
            TextView more = new TextView(ctx(), null, 0, R.style.Neo_Label);
            more.setText(("+" + (here.size() - 12) + " barang lain").toUpperCase(java.util.Locale.ROOT));
            s.body().addView(more);
        }
        s.addButton("Buka Lokasi simpan", 0, () -> startActivity(new Intent(ctx(), LocationsActivity.class)));
        s.addButton("Tutup", 1, null);
        s.onDismiss(() -> {
            busy = false;
            if (isAdded() && isResumed()) scanner.resume();
        });
        s.show();
    }

    /** Barcode kemasan: cek apakah barangnya sudah punya sebelum membeli lagi. */
    private void showBarcode(String barcode) {
        List<Item> found = repo.itemsByBarcode(barcode);
        NeoSheet s = new NeoSheet(ctx(), found.isEmpty() ? "Belum punya" : "Sudah ada");
        TextView t = new TextView(ctx(), null, 0, R.style.Neo_Mono);
        StringBuilder b = new StringBuilder("BARCODE " + barcode);
        if (found.isEmpty()) {
            b.append("\nBARANG INI BELUM TERCATAT DI KOLEKSI ATAU WISHLIST");
        }
        for (Item it : found) {
            String where = Models.S_OWNED.equals(it.status) ? (it.location.isEmpty() ? "DIMILIKI"
                    : "DI " + it.location.toUpperCase(java.util.Locale.ROOT))
                    : Models.S_WISHLIST.equals(it.status) ? "DI WISHLIST" : "SUDAH DILEPAS";
            b.append("\n").append(it.code).append(" · ").append(it.name.toUpperCase(java.util.Locale.ROOT))
                    .append(" · ").append(where);
        }
        t.setText(b.toString());
        s.body().addView(t);
        if (!found.isEmpty()) {
            Item first = found.get(0);
            s.addButton("Buka " + first.name, 0, () ->
                    startActivity(new Intent(ctx(), CardActivity.class).putExtra("id", first.id)));
        }
        if (!repo.collections().isEmpty()) {
            s.addButton(found.isEmpty() ? "Tambah ke binder" : "Tetap tambah ke binder", found.isEmpty() ? 0 : 1, () ->
                    startActivity(new Intent(ctx(), ItemFormActivity.class).putExtra("barcode", barcode)));
            s.addButton("Tambah ke wishlist", 1, () -> startActivity(new Intent(ctx(), ItemFormActivity.class)
                    .putExtra("barcode", barcode).putExtra("wishlist", true)));
        }
        s.addButton("Tutup", 1, null);
        s.onDismiss(() -> {
            busy = false;
            if (isAdded() && isResumed()) scanner.resume();
        });
        s.show();
    }

    /** Kartu yang dikirim teman lewat QR: tampilkan isinya, lalu boleh disimpan ke wishlist. */
    private void showShared(CardCode.Card c) {
        NeoSheet s = new NeoSheet(ctx(), c.name);
        StringBuilder b = new StringBuilder();
        if (!c.collection.isEmpty()) b.append(c.collection.toUpperCase(java.util.Locale.ROOT));
        if (!c.condition.isEmpty()) b.append(b.length() > 0 ? " · " : "").append(c.condition);
        if (c.value > 0) b.append(b.length() > 0 ? " · " : "").append(Fmt.rpJt(c.value).toUpperCase(java.util.Locale.ROOT));
        for (String[] d : c.details) b.append('\n').append(d[0]).append(": ").append(d[1]);
        if (!c.from.isEmpty()) b.append("\n\nKartu dari ").append(c.from);
        TextView t = new TextView(ctx(), null, 0, R.style.Neo_Body);
        t.setText(b.toString());
        t.setTextSize(14);
        s.body().addView(t);

        List<Models.Collection> cols = repo.collections();
        long[] chosen = {cols.isEmpty() ? 0 : cols.get(0).id};
        for (Models.Collection col : cols) if (col.name.equalsIgnoreCase(c.collection)) chosen[0] = col.id;
        if (cols.size() > 1) {
            s.body().addView(Ui.label(ctx(), "Simpan ke koleksi"));
            id.kurasi.app.ui.view.FlowLayout chips = new id.kurasi.app.ui.view.FlowLayout(ctx());
            List<TextView> all = new ArrayList<>();
            for (Models.Collection col : cols) {
                TextView chip = Ui.chip(ctx(), col.name, col.id == chosen[0], null);
                chip.setOnClickListener(v -> {
                    chosen[0] = col.id;
                    for (TextView x : all) x.setSelected(x == chip);
                });
                all.add(chip);
                chips.addView(chip);
            }
            s.body().addView(chips);
        }
        keepBusy = false;
        // QR yang sama bisa terpindai dua kali; barang yang sudah tercatat cukup dibuka
        Item existing = null;
        for (Item it : repo.items(0, null, c.name)) if (it.name.equalsIgnoreCase(c.name)) existing = it;
        if (existing != null) {
            long openId = existing.id;
            TextView same = new TextView(ctx(), null, 0, R.style.Neo_Label);
            same.setText(("Barang bernama sama sudah ada di " + (Models.S_WISHLIST.equals(existing.status)
                    ? "wishlist" : "koleksi") + "mu").toUpperCase(java.util.Locale.ROOT));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = Neo.dp(ctx(), 10);
            s.body().addView(same, sl);
            s.addButton("Buka kartu yang sudah ada", 0, () ->
                    startActivity(new Intent(ctx(), CardActivity.class).putExtra("id", openId)));
        }
        if (!cols.isEmpty()) {
            s.addButton(existing != null ? "Tetap simpan ke wishlist" : "Simpan ke wishlist", existing != null ? 1 : 0, () -> {
                long id = repo.saveItem(SharedCard.toWishlist(c, repo.collection(chosen[0]),
                        System.currentTimeMillis()));
                KurasiWidget.refresh(ctx());
                toast(c.name + " masuk wishlist");
                startActivity(new Intent(ctx(), CardActivity.class).putExtra("id", id));
            });
        }
        s.addButton("Tutup", 1, null);
        s.onDismiss(() -> {
            busy = false;
            if (isAdded() && isResumed()) scanner.resume();
        });
        s.show();
    }

    /** Bukti pinjam yang ditunjukkan peminjam saat mengembalikan barang. */
    private void showReceipt(List<String> codes) {
        List<Item> items = new ArrayList<>();
        for (String code : codes) {
            Item it = repo.itemByCode(code);
            if (it != null) items.add(it);
        }
        if (items.size() == 1) {
            showFound(items.get(0));
            return;
        }
        NeoSheet s = new NeoSheet(ctx(), "Bukti pinjam");
        List<Loan> open = new ArrayList<>();
        StringBuilder lines = new StringBuilder();
        for (Item it : items) {
            Loan l = repo.activeLoan(it.id);
            if (l != null) open.add(l);
            if (lines.length() > 0) lines.append("\n\n");
            lines.append(it.code).append(" · ").append(it.name.toUpperCase(java.util.Locale.ROOT)).append('\n')
                    .append(l != null ? "DIPINJAM " + l.borrower.toUpperCase(java.util.Locale.ROOT) : "SUDAH DI RAK");
        }
        TextView t = new TextView(ctx(), null, 0, items.isEmpty() ? R.style.Neo_Body : R.style.Neo_Mono);
        t.setText(items.isEmpty()
                ? "Barang di bukti ini tidak ada di binder. Mungkin buktinya dari HP lain, atau barangnya sudah dihapus."
                : lines.toString());
        s.body().addView(t);
        if (!open.isEmpty()) {
            s.addButton("Tandai " + open.size() + " barang kembali", 0, () -> {
                for (Loan l : open) repo.returnLoan(l.id);
                KurasiWidget.refresh(ctx());
                toast(open.size() + " barang ditandai kembali");
            });
        }
        s.addButton("Tutup", 1, null);
        s.onDismiss(() -> {
            busy = false;
            if (isAdded() && isResumed()) scanner.resume();
        });
        s.show();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (ContextCompat.checkSelfPermission(ctx(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            scanner.resume();
        } else {
            askCamera.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        scanner.pause();
    }
}
