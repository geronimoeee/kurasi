package id.kurasi.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.QrUtil;

/**
 * Pintu masuk dari luar aplikasi: label QR "kurasi:SNK-014" yang dipindai kamera HP membuka kartunya.
 * Layar ini tidak terlihat. Kunci PIN tetap berlaku karena ditangani layar yang dibukanya.
 */
public class OpenCodeActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String code = QrUtil.parse(getIntent().getDataString());
        Item item = code == null || code.isEmpty() ? null : Repo.get(this).itemByCode(code);

        Intent home = new Intent(this, BinderActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (item == null) {
            Toast.makeText(getApplicationContext(),
                    "Kartu dari QR ini tidak ada di binder, mungkin sudah dihapus.", Toast.LENGTH_LONG).show();
            startActivity(home);
        } else {
            Intent card = new Intent(this, CardActivity.class).putExtra("id", item.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // kalau aplikasi belum terbuka, Binder ditaruh di bawah kartu supaya tombol kembali pulang ke sana
            if (BinderActivity.isOpen()) startActivity(card);
            else startActivities(new Intent[]{home, card});
        }
        finish();
    }
}
