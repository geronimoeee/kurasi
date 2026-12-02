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
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.LoanReceipt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.QrUtil;
import id.kurasi.app.util.ScanBasket;
import id.kurasi.app.widget.KurasiWidget;

/** Scan beberapa label beruntun, lalu pinjamkan atau kembalikan semuanya sekaligus. */
public class BatchScanActivity extends BaseActivity {
    static final String EXTRA_RETURN = "return";
    private static final String STATE_IDS = "ids";
    private static final long REPEAT_MS = 2500;

    private DecoratedBarcodeView scanner;
    private TextView progress, result, done;
    private Repo repo;
    private ScanBasket basket;
    private boolean returning, asked;
    private String lastText = "";
    private long lastAt;

    private final ActivityResultLauncher<String> askCamera = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) scanner.resume();
                else {
                    toast("Scan QR butuh izin kamera.");
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawable(new ColorDrawable(Neo.STAGE));
        // tata letaknya sama dengan pemindai cek koleksi
        setContentView(R.layout.activity_audit_scan);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(),
                getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);

        repo = Repo.get(this);
        returning = getIntent().getBooleanExtra(EXTRA_RETURN, false);
        basket = new ScanBasket(returning);
        long[] saved = savedInstanceState == null ? null : savedInstanceState.getLongArray(STATE_IDS);
        if (saved != null) {
            for (long id : saved) {
                Item it = repo.item(id);
                if (it != null) basket.add(it);
            }
        }
        scanner = findViewById(R.id.scanner);
        scanner.setStatusText("");
        progress = findViewById(R.id.progress);
        result = findViewById(R.id.result);
        result.setText(returning ? "Scan barang yang kembali, satu per satu."
                : "Scan barang yang akan dipinjamkan, satu per satu.");
        done = findViewById(R.id.btnDone);
        done.setOnClickListener(v -> finishBasket());
        findViewById(R.id.btnClose).setOnClickListener(v -> finish());

        ImageView torch = findViewById(R.id.btnTorch);
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            torch.setVisibility(View.VISIBLE);
            final boolean[] on = {false};
            torch.setOnClickListener(v -> {
                on[0] = !on[0];
                if (on[0]) scanner.setTorchOn();
                else scanner.setTorchOff();
                torch.setContentDescription(on[0] ? "Matikan senter" : "Nyalakan senter");
            });
        }

        BarcodeCallback callback = read -> {
            String text = read.getText();
            if (text == null) return;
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
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        List<Long> ids = basket.ids();
        long[] array = new long[ids.size()];
        for (int i = 0; i < array.length; i++) array[i] = ids.get(i);
        out.putLongArray(STATE_IDS, array);
    }

    private void handle(String text) {
        List<String> receipt = LoanReceipt.codes(text);
        if (receipt != null) {
            addReceipt(receipt);
            return;
        }
        String code = QrUtil.parse(text);
        if (code == null) {
            show("QR ini bukan dari Kurasi.", Neo.PINK);
            return;
        }
        Item it = repo.itemByCode(code);
        if (it == null) {
            show("Kartu " + code + " tidak ada di binder.", Neo.PINK);
            return;
        }
        switch (basket.add(it)) {
            case ADDED:
                scanner.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                show("Masuk daftar: " + it.name, Neo.MINT);
                refresh();
                break;
            case ALREADY:
                show(it.name + " sudah di daftar.", Neo.PAPER);
                break;
            case ON_LOAN:
                Loan loan = repo.activeLoan(it.id);
                show(it.name + " masih dipinjam" + (loan == null ? "" : " " + loan.borrower) + ".", Neo.ORANGE);
                break;
            case NOT_ON_LOAN:
                show(it.name + " tidak sedang dipinjam.", Neo.ORANGE);
                break;
            default:
                show(it.name + " tidak ada di tangan (terjual atau wishlist).", Neo.ORANGE);
        }
    }

    /** Semua barang di satu bukti pinjam masuk daftar sekaligus. */
    private void addReceipt(List<String> codes) {
        int added = 0;
        for (String code : codes) {
            Item it = repo.itemByCode(code);
            if (it != null && basket.add(it) == ScanBasket.Result.ADDED) added++;
        }
        if (added > 0) {
            scanner.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            show("Dari bukti pinjam: " + added + " barang masuk daftar.", Neo.MINT);
            refresh();
        } else {
            show(returning ? "Barang di bukti ini sudah di daftar atau tidak sedang dipinjam."
                    : "Bukti pinjam berisi barang yang sedang dipinjam. Scan label barangnya.", Neo.ORANGE);
        }
    }

    private void refresh() {
        int n = basket.size();
        progress.setText(n + " DI DAFTAR");
        done.setText(n == 0 ? "SELESAI" : returning ? "TANDAI " + n + " KEMBALI" : "PINJAMKAN " + n + " BARANG");
    }

    private void finishBasket() {
        if (basket.size() == 0) {
            finish();
            return;
        }
        if (returning) {
            int count = 0;
            for (long id : basket.ids()) {
                Loan loan = repo.activeLoan(id);
                if (loan == null) continue;
                repo.returnLoan(loan.id);
                count++;
            }
            KurasiWidget.refresh(this);
            toast(count + " barang ditandai kembali");
            finish();
            return;
        }
        List<Long> ids = new ArrayList<>(basket.ids());
        LoanSheet.showMany(this, ids, count -> {
            KurasiWidget.refresh(this);
            toast(count + " barang dipinjamkan");
            finish();
        });
    }

    private void show(String message, int color) {
        result.setText(message);
        result.setBackground(Neo.flatOnFill(this, color, 16));
        result.setTextColor(color == Neo.PAPER ? Neo.INK : Neo.ON_FILL);
        result.announceForAccessibility(message);
    }

    @Override
    protected void onResume() {
        super.onResume();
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
