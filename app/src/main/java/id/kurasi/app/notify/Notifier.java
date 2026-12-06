package id.kurasi.app.notify;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.ui.BinderActivity;
import id.kurasi.app.ui.CardActivity;
import id.kurasi.app.ui.SettingsActivity;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Prefs;

/** Kirim notifikasi lokal: target harga wishlist, jatuh tempo pinjaman, garansi, dan batas bulanan. */
public final class Notifier {
    private Notifier() {}

    private static final String CHANNEL = "kurasi_reminders";

    private static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL,
                    c.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT);
            c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    public static boolean canPost(Context c) {
        if (!Prefs.notificationsOn(c) || !NotificationManagerCompat.from(c).areNotificationsEnabled()) return false;
        return Build.VERSION.SDK_INT < 33
                || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Kirim notifikasi yang membuka [open] saat diketuk. Mengembalikan false kalau tidak bisa tampil (izin ditolak
     * atau dimatikan), supaya pemanggil tidak menandainya sudah terkirim.
     */
    private static boolean send(Context c, int id, String title, String text, Intent open) {
        if (!canPost(c)) return false;
        ensureChannel(c);
        if (Build.VERSION.SDK_INT >= 26 && c.getSystemService(NotificationManager.class)
                .getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) {
            return false;
        }
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pi);
        try {
            NotificationManagerCompat.from(c).notify(id, b.build());
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /** itemId > 0 membuka kartunya, selain itu membuka Binder. */
    public static boolean post(Context c, int id, String title, String text, long itemId) {
        return send(c, id, title, text, itemId > 0 ? new Intent(c, CardActivity.class).putExtra("id", itemId)
                : new Intent(c, BinderActivity.class));
    }

    /** Notifikasi versi baru. Mengetuknya membuka Binder dan langsung menawarkan pembaruan. */
    public static boolean updateAvailable(Context c, String version) {
        return send(c, 50_000, "Kurasi versi " + version + " tersedia",
                "Ketuk untuk melihat apa yang baru dan memperbarui.",
                new Intent(c, BinderActivity.class).putExtra(BinderActivity.EXTRA_UPDATE, true));
    }

    /** Pengingat cadangan. Mengetuknya membuka Pengaturan, tempat tombol cadangan berada. */
    public static boolean backupDue(Context c) {
        return send(c, 60_000, "Waktunya mencadangkan data",
                "Koleksimu hanya tersimpan di HP ini. Cadangkan lewat Pengaturan supaya tidak ikut hilang.",
                new Intent(c, SettingsActivity.class));
    }

    /** Cadangan otomatis tidak bisa ditulis. Mengetuknya membuka Pengaturan untuk memilih ulang folder. */
    public static boolean autoBackupFailed(Context c) {
        return send(c, 60_001, "Cadangan otomatis gagal",
                "Folder cadangan tidak bisa ditulis. Pilih ulang foldernya lewat Pengaturan.",
                new Intent(c, SettingsActivity.class));
    }

    public static void wishlistHit(Context c, Item it) {
        post(c, (int) (10_000 + it.id), "Harga turun: " + it.name,
                "Sekarang " + Fmt.rp(it.price) + ", sudah di bawah target " + Fmt.rp(it.targetPrice) + ".", it.id);
    }

    public static boolean loanDue(Context c, Loan l, boolean late) {
        return post(c, (int) (20_000 + l.id),
                late ? "Pinjaman terlambat" : "Pinjaman jatuh tempo besok",
                l.itemName + " dipinjam " + l.borrower + ", jatuh tempo " + Fmt.date(l.dueAt) + ".", l.itemId);
    }

    public static boolean warranty(Context c, Item it, int days) {
        return post(c, (int) (30_000 + it.id), "Garansi hampir habis",
                it.name + ": sisa " + days + " hari (sampai " + Fmt.date(it.warrantyUntil) + ").", it.id);
    }

    /** Hari jadi satu barang. Mengetuknya membuka kartu, tempat gambar hari jadinya bisa dibagikan. */
    public static boolean anniversary(Context c, Item it, int years) {
        return post(c, (int) (70_000 + it.id), years + " tahun bersama " + it.name,
                "Hari ini hari jadinya. Ketuk untuk melihat kartu dan membagikan kartu hari jadinya.", it.id);
    }

    /** Banyak hari jadi sekaligus, dijadikan satu pemberitahuan supaya tidak berderet. */
    public static boolean anniversaries(Context c, int count, String first) {
        return post(c, 69_999, count + " barang berulang tahun hari ini",
                first + " dan " + (count - 1) + " barang lain. Buka kartunya untuk membagikan kartu hari jadi.", 0);
    }

    /** Satu jadwal perawatan yang sudah waktunya. */
    public static boolean care(Context c, id.kurasi.app.data.Models.Care t, int daysLeft) {
        return post(c, (int) (80_000 + t.id), t.name + ": " + t.itemName,
                (daysLeft < 0 ? "Terlambat " + -daysLeft + " hari. " : "Waktunya hari ini. ")
                        + "Ketuk untuk membuka kartunya, lalu tandai Sudah di Perawatan.", t.itemId);
    }

    /** Waktunya memotret perkembangan barang lagi; membuka layar foto perkembangannya. */
    public static boolean progress(Context c, Item it, int daysLate) {
        return send(c, (int) (90_000 + it.id), "Foto perkembangan " + it.name,
                (daysLate > 0 ? "Sudah lewat " + daysLate + " hari dari jadwal. " : "Waktunya foto lagi hari ini. ")
                        + "Ketuk untuk memotret dan membandingkannya.",
                new Intent(c, id.kurasi.app.ui.ProgressActivity.class)
                        .putExtra(id.kurasi.app.ui.ProgressActivity.EXTRA_ID, it.id));
    }

    /** Pengingat perawatan yang sudah dikerjakan tidak perlu tetap tampil. */
    public static void cancelCare(Context c, long careId) {
        NotificationManagerCompat.from(c).cancel((int) (80_000 + careId));
        NotificationManagerCompat.from(c).cancel(79_999);
    }

    /** Banyak jadwal perawatan sekaligus, dijadikan satu pemberitahuan yang membuka daftar perawatan. */
    public static boolean cares(Context c, int count, String first) {
        return send(c, 79_999, count + " jadwal perawatan sudah waktunya",
                first + " dan " + (count - 1) + " jadwal lain. Ketuk untuk melihat semuanya.",
                new Intent(c, id.kurasi.app.ui.CareActivity.class));
    }

    /** Barang habis pakai mendekati atau melewati tanggal kedaluwarsa. */
    public static boolean expiry(Context c, Item it, int daysLeft) {
        return post(c, (int) (100_000 + it.id), daysLeft <= 0 ? "Sudah kedaluwarsa: " + it.name
                        : "Hampir kedaluwarsa: " + it.name,
                "Tanggal kedaluwarsa " + Fmt.date(it.expiresAt) + " (" + id.kurasi.app.util.Expiry.text(daysLeft) + ").",
                it.id);
    }

    /** Nilai satu barang sudah naik melewati ambang sinyal jual. */
    public static boolean sellSignal(Context c, Item it, int pct, boolean hidden) {
        return post(c, (int) (110_000 + it.id), "Nilai " + it.name + " naik " + pct + "%",
                (hidden ? "" : "Dibeli " + Fmt.rp(it.price) + ", sekarang " + Fmt.rp(it.value) + ". ")
                        + "Kalau memang mau dilepas, ini saat yang bagus.", it.id);
    }

    /** Banyak barang sekaligus melewati ambang sinyal jual. */
    public static boolean sellSignals(Context c, int count, String first, int threshold) {
        return post(c, 109_999, count + " barang nilainya naik " + threshold + "% atau lebih",
                first + " dan " + (count - 1) + " barang lain. Lihat daftarnya di lonceng Binder.", 0);
    }

    /** Barang milik teman harus dikembalikan besok atau sudah lewat. Membuka daftar barang teman. */
    public static boolean borrowedDue(Context c, id.kurasi.app.data.Models.Borrowed b, boolean late) {
        return send(c, (int) (120_000 + b.id), late ? "Barang teman terlambat dikembalikan" : "Kembalikan besok",
                b.name + (b.owner.isEmpty() ? "" : " milik " + b.owner) + ", tempo " + Fmt.date(b.dueAt) + ".",
                new Intent(c, id.kurasi.app.ui.BorrowedActivity.class));
    }

    /** Tenggat pelunasan pre-order sudah dekat atau lewat. */
    public static boolean payDue(Context c, Item it, int daysLeft, boolean hidden) {
        long left = id.kurasi.app.util.PreOrder.remaining(it.price, it.deposit);
        return post(c, (int) (130_000 + it.id), daysLeft < 0 ? "Pelunasan terlambat: " + it.name
                        : "Pelunasan " + it.name,
                "Tenggat " + Fmt.date(it.payDue) + " (" + id.kurasi.app.util.PreOrder.payText(daysLeft) + ")."
                        + (hidden || it.price <= 0 ? "" : " Sisa " + Fmt.rp(left) + "."), it.id);
    }

    /** Perkiraan tiba pesanan sudah lewat. */
    public static boolean arrival(Context c, Item it, int daysLeft) {
        return post(c, (int) (140_000 + it.id), "Sudah datang? " + it.name,
                "Perkiraan tibanya " + Fmt.date(it.arriveEta) + (daysLeft < 0 ? ", sudah lewat " + -daysLeft + " hari" : "")
                        + ". Tandai sudah datang di kartunya, atau tanyakan ke penjualnya.", it.id);
    }

    /** Masa tunggu barang incaran selesai. */
    public static boolean waitOver(Context c, Item it) {
        return post(c, (int) (150_000 + it.id), "Masih mau " + it.name + "?",
                "Masa tunggunya sudah selesai. Kalau masih mau, silakan; kalau tidak, keluarkan dari wishlist.", it.id);
    }

    /** Target tantangan tidak belanja tercapai. */
    public static boolean noBuyReached(Context c, int days) {
        return post(c, 160_000, "Target tercapai: " + days + " hari tanpa belanja",
                "Hebat, koleksimu tetap terpilih. Lanjutkan untuk memecahkan rekormu sendiri.", 0);
    }

    public static boolean limit(Context c, int pct, long used, long limit) {
        return post(c, 40_000, pct >= 100 ? "Pengeluaran melewati batas" : "Pengeluaran hampir mencapai batas",
                "Bulan ini sudah " + Fmt.rp(used) + " dari batas " + Fmt.rp(limit) + " (" + pct + "%).", 0);
    }
}
