package id.kurasi.app.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.AuditSession;
import id.kurasi.app.util.LoanReceipt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.QrUtil;
import id.kurasi.app.widget.KurasiWidget;

/** Pemindai beruntun untuk cek koleksi: setiap label QR yang terbaca langsung dicentang tanpa berhenti. */
public class AuditScanActivity extends BaseActivity {
    /** Label yang sama tidak diproses lagi dalam jeda ini, selama kamera masih mengarah ke sana. */
    private static final long REPEAT_MS = 2500;

    private DecoratedBarcodeView scanner;
    private TextView progress, result;
    private Repo repo;
    private String lastText = "";
    private long lastAt;
    private boolean asking, asked;

    private final ActivityResultLauncher<String> askCamera = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) scanner.resume();
                else {
                    toast("Scan QR butuh izin kamera. Kamu masih bisa mencentang manual.");
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawable(new ColorDrawable(Neo.STAGE));
        setContentView(R.layout.activity_audit_scan);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(),
                getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);

        repo = Repo.get(this);
        scanner = findViewById(R.id.scanner);
        scanner.setStatusText("");
        progress = findViewById(R.id.progress);
        result = findViewById(R.id.result);
        findViewById(R.id.btnClose).setOnClickListener(v -> finish());
        TextView done = findViewById(R.id.btnDone);
        done.setOnClickListener(v -> finish());

        ImageView torch = findViewById(R.id.btnTorch);
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            torch.setVisibility(View.VISIBLE);
            final boolean[] on = {false};
            torch.setOnClickListener(v -> {
                on[0] = !on[0];
                if (on[0]) scanner.setTorchOn();
                else scanner.setTorchOff();
                torch.setBackground(Neo.card(this, on[0] ? Neo.PRIMARY : Neo.PAPER, 99, 3));
                torch.setImageTintList(android.content.res.ColorStateList.valueOf(on[0] ? Neo.ON_FILL : Neo.INK));
                torch.setContentDescription(on[0] ? "Matikan senter" : "Nyalakan senter");
            });
        }

        BarcodeCallback callback = read -> {
            String text = read.getText();
            if (asking || text == null) return;
            long now = SystemClock.elapsedRealtime();
            if (text.equals(lastText) && now - lastAt < REPEAT_MS) {
                lastAt = now;
                return;
            }
            lastText = text;
            lastAt = now;
            handle(text);
        };
        scanner.decodeContinuous(callback);
    }

    private void handle(String text) {
        AuditSession session = AuditActivity.current(this);
        if (session == null) {
            finish();
            return;
        }
        String code = QrUtil.parse(text);
        if (code == null) {
            // bukti pinjam tidak membuktikan barangnya ada di rak, jadi tidak dihitung
            show(LoanReceipt.codes(text) != null ? "Ini bukti pinjam. Scan label di barangnya."
                    : "QR ini bukan dari Kurasi.", Neo.PINK);
            return;
        }
        Item it = repo.itemByCode(code);
        if (it == null) {
            show("Kartu " + code + " tidak ada di binder.", Neo.PINK);
        } else if (session.collectionId > 0 && it.collectionId != session.collectionId) {
            show(it.name + " bukan bagian dari cek ini.", Neo.ORANGE);
        } else if (!Models.S_OWNED.equals(it.status)) {
            show(it.name + (Models.S_SOLD.equals(it.status) ? " tercatat sudah terjual." : " masih di wishlist."),
                    Neo.ORANGE);
        } else if (it.onOrder) {
            show(it.name + " tercatat masih dipesan. Tandai sudah datang di kartunya.", Neo.ORANGE);
        } else if (it.loaned) {
            askReturn(session, it);
        } else if (!session.mark(it.code)) {
            show(it.name + " sudah dicek.", Neo.PAPER);
        } else {
            Prefs.setAuditSession(this, session.encode());
            scanner.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            show("Ditemukan: " + it.name, Neo.MINT);
            refreshProgress();
        }
    }

    /** Barang yang tercatat dipinjam ternyata ada di tangan: tawarkan untuk mencatatnya kembali. */
    private void askReturn(AuditSession session, Item it) {
        Loan loan = repo.activeLoan(it.id);
        if (loan == null) return;
        asking = true;
        scanner.pause();
        NeoSheet s = new NeoSheet(this, it.name);
        TextView t = new TextView(this, null, 0, R.style.Neo_Body);
        t.setText("Barang ini masih tercatat dipinjam " + loan.borrower + ". Sudah kembali?");
        s.body().addView(t);
        s.addButton("Ya, sudah kembali", 0, () -> {
            repo.returnLoan(loan.id);
            KurasiWidget.refresh(this);
            session.mark(it.code);
            Prefs.setAuditSession(this, session.encode());
            show("Ditemukan: " + it.name, Neo.MINT);
            refreshProgress();
        });
        s.addButton("Biarkan dipinjam", 1, null);
        s.onDismiss(() -> {
            asking = false;
            lastAt = SystemClock.elapsedRealtime();
            scanner.resume();
        });
        s.show();
    }

    private void show(String message, int color) {
        result.setText(message);
        result.setBackground(Neo.flatOnFill(this, color, 16));
        result.setTextColor(color == Neo.PAPER ? Neo.INK : Neo.ON_FILL);
        result.announceForAccessibility(message);
    }

    private void refreshProgress() {
        AuditSession session = AuditActivity.current(this);
        if (session == null) return;
        List<String> expected = new ArrayList<>();
        for (Item it : repo.items(session.collectionId, Models.S_OWNED, null)) {
            if (!it.loaned && !it.onOrder) expected.add(it.code);
        }
        int found = session.countFound(expected);
        progress.setText(found + " / " + expected.size() + " DITEMUKAN");
        if (!expected.isEmpty() && found == expected.size()) show("Semua barang sudah ditemukan.", Neo.MINT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshProgress();
        if (asking) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            scanner.resume();
        } else if (!asked) {
            asked = true;
            askCamera.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        scanner.pause();
    }
}
