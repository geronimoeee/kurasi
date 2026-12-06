package id.kurasi.app.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.security.MessageDigest;

/** Pengaturan sederhana di SharedPreferences. */
public final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("kurasi", Context.MODE_PRIVATE);
    }

    public static boolean isFirstRun(Context c) {
        return !sp(c).getBoolean("seeded", false);
    }

    public static void setSeeded(Context c) {
        sp(c).edit().putBoolean("seeded", true).apply();
    }

    /** Tutorial pertama sudah dilihat atau dilewati. */
    public static boolean isOnboarded(Context c) {
        return sp(c).getBoolean("onboarded", false);
    }

    public static void setOnboarded(Context c, boolean done) {
        sp(c).edit().putBoolean("onboarded", done).apply();
    }

    /** Tema: 0 ikuti sistem, 1 terang, 2 gelap. */
    public static int themeMode(Context c) {
        return sp(c).getInt("theme", 0);
    }

    public static void setThemeMode(Context c, int mode) {
        sp(c).edit().putInt("theme", mode).apply();
    }

    /** Batas pengeluaran per bulan (rupiah), 0 = tidak diatur. */
    public static long monthlyLimit(Context c) {
        return sp(c).getLong("limit", 0);
    }

    public static void setMonthlyLimit(Context c, long v) {
        sp(c).edit().putLong("limit", v).apply();
    }

    /** Ambang sinyal jual dalam persen kenaikan nilai, 0 = mati (lihat SellSignal). */
    public static int sellSignal(Context c) {
        return sp(c).getInt("sell_signal", SellSignal.DEFAULT);
    }

    public static void setSellSignal(Context c, int pct) {
        sp(c).edit().putInt("sell_signal", Math.max(0, pct)).apply();
    }

    /** Target tantangan tidak belanja dalam hari, 0 = mati (lihat NoBuy). */
    public static int noBuyTarget(Context c) {
        return sp(c).getInt("nobuy_target", 0);
    }

    public static void setNoBuyTarget(Context c, int days) {
        sp(c).edit().putInt("nobuy_target", Math.max(0, days)).apply();
    }

    /** Masa tunggu bawaan untuk barang wishlist baru, dalam hari (lihat WishWait). */
    public static int wishWaitDays(Context c) {
        return sp(c).getInt("wish_wait", 0);
    }

    public static void setWishWaitDays(Context c, int days) {
        sp(c).edit().putInt("wish_wait", Math.max(0, days)).apply();
    }

    public static boolean notificationsOn(Context c) {
        return sp(c).getBoolean("notif", true);
    }

    public static void setNotificationsOn(Context c, boolean on) {
        sp(c).edit().putBoolean("notif", on).apply();
    }

    /** Nilai koleksi disamarkan di panel Binder (tombol mata). */
    public static boolean hideValue(Context c) {
        return sp(c).getBoolean("hide_value", false);
    }

    public static void setHideValue(Context c, boolean hide) {
        sp(c).edit().putBoolean("hide_value", hide).apply();
    }

    // ---- PIN
    public static boolean hasPin(Context c) {
        return !sp(c).getString("pin", "").isEmpty();
    }

    public static void setPin(Context c, String pin) {
        sp(c).edit().putString("pin", pin == null || pin.isEmpty() ? "" : hash(pin)).apply();
        pinSucceeded(c);
    }

    public static boolean checkPin(Context c, String pin) {
        return hash(pin).equals(sp(c).getString("pin", ""));
    }

    /** Sisa jeda (milidetik) sebelum PIN boleh dicoba lagi, 0 kalau boleh sekarang. */
    @android.annotation.SuppressLint("ApplySharedPref") // jeda PIN harus tersimpan seketika, sama seperti pinFailed
    public static long pinWaitMs(Context c) {
        long wait = sp(c).getLong("pin_wait", 0);
        long start = sp(c).getLong("pin_wait_start", 0);
        long now = SystemClock.elapsedRealtime();
        // HP dinyalakan ulang: hitung jeda dari sekarang
        if (wait > 0 && now < start) sp(c).edit().putLong("pin_wait_start", now).commit();
        return PinGuard.remaining(wait, start, now);
    }

    /** Catat satu PIN salah. Disimpan seketika supaya menutup paksa aplikasi tidak menghapus hitungannya. */
    @android.annotation.SuppressLint("ApplySharedPref")
    public static void pinFailed(Context c) {
        int fails = sp(c).getInt("pin_fails", 0) + 1;
        sp(c).edit().putInt("pin_fails", fails)
                .putLong("pin_wait", PinGuard.waitAfter(fails))
                .putLong("pin_wait_start", SystemClock.elapsedRealtime())
                .commit();
    }

    public static void pinSucceeded(Context c) {
        sp(c).edit().remove("pin_fails").remove("pin_wait").remove("pin_wait_start").apply();
    }

    public static boolean useBiometric(Context c) {
        return sp(c).getBoolean("bio", false);
    }

    public static void setUseBiometric(Context c, boolean on) {
        sp(c).edit().putBoolean("bio", on).apply();
    }

    public static long lastUpdateCheck(Context c) {
        return sp(c).getLong("update_check", 0);
    }

    public static void setLastUpdateCheck(Context c, long at) {
        sp(c).edit().putLong("update_check", at).apply();
    }

    /** Pengingat sekali sehari: simpan jenis notifikasi yang sudah terkirim. */
    public static boolean wasNotified(Context c, String key) {
        return sp(c).getBoolean("n_" + key, false);
    }

    public static void markNotified(Context c, String key) {
        sp(c).edit().putBoolean("n_" + key, true).apply();
    }

    /** Waktu data terakhir dicadangkan atau dipulihkan, 0 = belum pernah. */
    public static long lastBackup(Context c) {
        return sp(c).getLong("backup_at", 0);
    }

    public static void setLastBackup(Context c, long at) {
        sp(c).edit().putLong("backup_at", at).apply();
    }

    public static long lastBackupReminder(Context c) {
        return sp(c).getLong("backup_reminded_at", 0);
    }

    public static void setLastBackupReminder(Context c, long at) {
        sp(c).edit().putLong("backup_reminded_at", at).apply();
    }

    // ---- cadangan otomatis
    /** Alamat folder (tree URI) untuk cadangan otomatis, kosong = mati. */
    public static String autoBackupFolder(Context c) {
        return sp(c).getString("auto_folder", "");
    }

    public static String autoBackupFolderName(Context c) {
        return sp(c).getString("auto_folder_name", "");
    }

    /** Pasang atau (dengan alamat kosong) matikan. Catatan waktu folder sebelumnya dibuang. */
    public static void setAutoBackupFolder(Context c, String folder, String name) {
        sp(c).edit().putString("auto_folder", folder).putString("auto_folder_name", name)
                .remove("auto_at").remove("auto_failed_at").apply();
    }

    /** Waktu cadangan otomatis terakhir yang berhasil, 0 = belum pernah. */
    public static long autoBackupAt(Context c) {
        return sp(c).getLong("auto_at", 0);
    }

    public static void setAutoBackupDone(Context c, long at) {
        sp(c).edit().putLong("auto_at", at).remove("auto_failed_at").apply();
    }

    /** Waktu kegagalan terakhir, 0 kalau percobaan terakhir tidak gagal. */
    public static long autoBackupFailedAt(Context c) {
        return sp(c).getLong("auto_failed_at", 0);
    }

    public static void setAutoBackupFailed(Context c, long at) {
        sp(c).edit().putLong("auto_failed_at", at).apply();
    }

    /** Badan kartu memakai warna dari fotonya, bukan warna tier. */
    public static boolean cardToneFromPhoto(Context c) {
        return sp(c).getBoolean("card_tone_photo", false);
    }

    public static void setCardToneFromPhoto(Context c, boolean on) {
        sp(c).edit().putBoolean("card_tone_photo", on).apply();
    }

    /** Nama pemain terakhir di Adu kartu. */
    public static String duelName(Context c, int player) {
        return sp(c).getString("duel_name_" + player, "Pemain " + (player + 1));
    }

    public static void setDuelName(Context c, int player, String name) {
        sp(c).edit().putString("duel_name_" + player, name == null ? "" : name.trim()).apply();
    }

    /** Poin tertinggi permainan Tebak harga, 0 kalau belum pernah main. */
    public static int guessBest(Context c) {
        return sp(c).getInt("guess_best", 0);
    }

    public static void setGuessBest(Context c, int points) {
        sp(c).edit().putInt("guess_best", points).apply();
    }

    /** Nama pemilik yang ditulis di bukti pinjam, kosong kalau belum diisi. */
    public static String ownerName(Context c) {
        return sp(c).getString("owner_name", "");
    }

    public static void setOwnerName(Context c, String name) {
        sp(c).edit().putString("owner_name", name == null ? "" : name.trim()).apply();
    }

    // ---- cek koleksi
    /** Pengecekan yang sedang berjalan (lihat AuditSession), kosong kalau tidak ada. */
    public static String auditSession(Context c) {
        return sp(c).getString("audit", "");
    }

    public static void setAuditSession(Context c, String session) {
        sp(c).edit().putString("audit", session).apply();
    }

    /** Hasil cek terakhir: waktu, jumlah ditemukan, jumlah seharusnya, cakupan; satu per baris. */
    public static String auditLast(Context c) {
        return sp(c).getString("audit_last", "");
    }

    public static void setAuditLast(Context c, String result) {
        sp(c).edit().putString("audit_last", result).apply();
    }

    /** Dipanggil saat data diganti atau dihapus semua, karena catatan cek merujuk data lama. */
    public static void clearAudit(Context c) {
        sp(c).edit().remove("audit").remove("audit_last").apply();
    }

    private static String hash(String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(("kurasi:" + pin).getBytes("UTF-8"));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format(java.util.Locale.ROOT, "%02x", x));
            return b.toString();
        } catch (Exception e) {
            return pin;
        }
    }
}
