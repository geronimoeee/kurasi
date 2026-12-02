package id.kurasi.app.ui;

import android.app.Activity;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.util.LoanReceipt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.QrUtil;
import id.kurasi.app.util.ReceiptCard;

/**
 * Bukti pinjam ber-QR. Peminjam cukup memotret atau men-scan QR-nya dengan kamera HP biasa, tanpa memasang
 * Kurasi dan tanpa internet. Saat barang kembali, QR yang sama bisa discan di Kurasi.
 */
final class ReceiptSheet {
    private ReceiptSheet() {}

    private static final int QR_DP = 240;

    /** [loans] milik satu peminjam dan berisi nama serta kode barang. */
    static void show(Activity a, List<Loan> loans) {
        String borrower = loans.get(0).borrower;
        NeoSheet s = new NeoSheet(a, "Bukti pinjam");
        TextView sub = new TextView(a, null, 0, R.style.Neo_Mono);
        sub.setText(("Untuk " + borrower + " · " + loans.size() + " barang").toUpperCase(Locale.ROOT));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Neo.dp(a, 6);
        s.body().addView(sub, sl);

        // QR selalu di atas putih, juga di mode gelap, supaya kamera mudah membacanya
        ImageView qr = new ImageView(a);
        int pad = Neo.dp(a, 16);
        qr.setPadding(pad, pad, pad, pad);
        qr.setBackground(Neo.flat(a, Neo.WHITE, 20));
        qr.setContentDescription("QR bukti pinjam untuk " + borrower);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(Neo.dp(a, QR_DP), Neo.dp(a, QR_DP));
        ql.gravity = Gravity.CENTER_HORIZONTAL;
        ql.topMargin = Neo.dp(a, 16);
        s.body().addView(qr, ql);
        int qrPx = Neo.dp(a, QR_DP) - 2 * pad;
        Runnable draw = () -> qr.setImageBitmap(
                QrUtil.textBitmap(LoanReceipt.text(Prefs.ownerName(a), loans), qrPx));
        draw.run();

        TextView how = new TextView(a, null, 0, R.style.Neo_Body);
        how.setTextSize(14);
        how.setText("Minta " + borrower + " memotret atau men-scan QR ini dengan kamera HP. Isinya teks biasa, "
                + "jadi terbaca tanpa aplikasi dan tanpa internet. Saat barang kembali, scan QR yang sama di "
                + "halaman Scan Kurasi untuk menandainya kembali.");
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hl.topMargin = Neo.dp(a, 14);
        s.body().addView(how, hl);

        s.body().addView(Ui.label(a, "Nama pemilik (boleh kosong)"));
        EditText owner = new EditText(a, null, 0, R.style.Neo_Input);
        owner.setHint("Namamu");
        owner.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        owner.setText(Prefs.ownerName(a));
        owner.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence t, int x, int y, int z) {
            }

            @Override
            public void onTextChanged(CharSequence t, int x, int y, int z) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                Prefs.setOwnerName(a, e.toString());
                draw.run();
            }
        });
        s.body().addView(owner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Neo.dp(a, 48)));

        s.addButton("Bagikan gambar", 0, () -> {
            String name = Prefs.ownerName(a);
            String text = LoanReceipt.text(name, loans);
            CardShare.sharePng(a, ReceiptCard.build(a, name, loans, text), "bukti_pinjam.png", text,
                    "Bagikan bukti pinjam");
        });
        s.addButton("Tutup", 1, null);
        s.show();
    }
}
