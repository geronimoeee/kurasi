package id.kurasi.app.notify;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Anniversary;
import id.kurasi.app.util.CareDue;
import id.kurasi.app.util.AutoBackup;
import id.kurasi.app.util.BackupReminder;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Updater;
import id.kurasi.app.widget.KurasiWidget;

/**
 * Pemeriksaan harian: pinjaman jatuh tempo, garansi hampir habis, batas pengeluaran bulanan, pelunasan dan kedatangan
 * pre-order, masa tunggu wishlist, tantangan tidak belanja, dan cadangan data. Penyusutan nilai juga dijalankan di sini.
 * Tiap pengingat hanya dikirim sekali per hari/tahap supaya tidak berulang. Pengingat yang gagal tampil
 * (misalnya izin notifikasi ditolak) tidak ditandai, jadi dicoba lagi di pemeriksaan berikutnya.
 */
public class ReminderWorker extends Worker {
    private static final long DAY = 24L * 3600 * 1000;
    private static final String UNIQUE = "kurasi_daily_check";

    public ReminderWorker(@NonNull Context c, @NonNull WorkerParameters p) {
        super(c, p);
    }

    public static void schedule(Context c) {
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(ReminderWorker.class, 24, TimeUnit.HOURS)
                .setInitialDelay(1, TimeUnit.HOURS).build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.KEEP, req);
    }

    public static void runNow(Context c) {
        WorkManager.getInstance(c).enqueue(new OneTimeWorkRequest.Builder(ReminderWorker.class).build());
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        Repo.get(c).refreshScores();
        Repo.get(c).purgeTrash(System.currentTimeMillis());
        // penyusutan nilai per koleksi tetap jalan walau notifikasi dimatikan
        Repo.get(c).applyDepreciation(System.currentTimeMillis());
        KurasiWidget.refresh(c);
        // cadangan otomatis tetap jalan walau notifikasi dimatikan
        if (AutoBackup.runIfDue(c) == AutoBackup.Outcome.FAILED) {
            // satu pemberitahuan per rentetan gagal, dikunci ke keberhasilan terakhir
            String key = "auto_failed_" + Prefs.autoBackupAt(c);
            if (!Prefs.wasNotified(c, key) && Notifier.autoBackupFailed(c)) Prefs.markNotified(c, key);
        }
        if (!Prefs.notificationsOn(c)) return Result.success();
        Repo repo = Repo.get(c);
        long now = System.currentTimeMillis();
        String today = new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date(now));
        String month = today.substring(0, 6);

        // pinjaman yang jatuh tempo besok atau sudah lewat
        for (Loan l : repo.loansDueBefore(now + DAY)) {
            String key = "loan_" + l.id + "_" + today;
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.loanDue(c, l, l.dueAt < now)) Prefs.markNotified(c, key);
        }

        // garansi: 30 hari dan 7 hari sebelum habis
        for (Item it : repo.items(0, null, null)) {
            if (it.warrantyUntil <= now || !Models.S_OWNED.equals(it.status)) continue;
            long days = (long) Math.ceil((it.warrantyUntil - now) / (double) DAY);
            String stage = days <= 7 ? "7" : days <= 30 ? "30" : null;
            if (stage == null) continue;
            String key = "war_" + it.id + "_" + stage;
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.warranty(c, it, (int) days)) Prefs.markNotified(c, key);
        }

        // hari jadi barang: sekali per barang per tahun
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        List<Item> birthdays = new java.util.ArrayList<>();
        List<Integer> ages = new java.util.ArrayList<>();
        for (Item it : repo.items(0, Models.S_OWNED, null)) {
            int years = Anniversary.yearsOn(it.acquiredAt, now, tz);
            if (years > 0 && !Prefs.wasNotified(c, "anniv_" + it.id + "_" + years)) {
                birthdays.add(it);
                ages.add(years);
            }
        }
        if (birthdays.size() > 3) {
            if (Notifier.anniversaries(c, birthdays.size(), birthdays.get(0).name)) {
                for (int i = 0; i < birthdays.size(); i++) {
                    Prefs.markNotified(c, "anniv_" + birthdays.get(i).id + "_" + ages.get(i));
                }
            }
        } else {
            for (int i = 0; i < birthdays.size(); i++) {
                if (Notifier.anniversary(c, birthdays.get(i), ages.get(i))) {
                    Prefs.markNotified(c, "anniv_" + birthdays.get(i).id + "_" + ages.get(i));
                }
            }
        }

        // jadwal perawatan: sekali per jadwal per tanggal jatuh tempo, jadi setelah dirawat bisa mengingatkan lagi
        List<Models.Care> careDue = new java.util.ArrayList<>();
        List<String> careKeys = new java.util.ArrayList<>();
        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT);
        for (Models.Care t : CareDue.byDue(repo.allCare())) {
            if (!CareDue.isDue(t, now, tz)) continue;
            String key = "care_" + t.id + "_" + day.format(new java.util.Date(CareDue.dueAt(t)));
            if (Prefs.wasNotified(c, key)) continue;
            careDue.add(t);
            careKeys.add(key);
        }
        if (careDue.size() > 3) {
            if (Notifier.cares(c, careDue.size(), careDue.get(0).name + " " + careDue.get(0).itemName)) {
                for (String key : careKeys) Prefs.markNotified(c, key);
            }
        } else {
            for (int i = 0; i < careDue.size(); i++) {
                Models.Care t = careDue.get(i);
                if (Notifier.care(c, t, CareDue.daysLeft(CareDue.dueAt(t), now, tz))) {
                    Prefs.markNotified(c, careKeys.get(i));
                }
            }
        }

        // foto perkembangan: sekali per barang per tanggal jatuh tempo, dihitung dari foto terakhir
        for (long[] p : repo.progressReminders()) {
            Item it = repo.item(p[0]);
            if (it == null || it.progressEvery <= 0) continue;
            long due = p[1] + it.progressEvery * DAY;
            int left = CareDue.daysLeft(due, now, tz);
            if (left > 0) continue;
            String key = "prog_" + it.id + "_" + day.format(new java.util.Date(due));
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.progress(c, it, -left)) Prefs.markNotified(c, key);
        }

        // barang teman yang harus dikembalikan besok atau sudah lewat: sekali per hari
        for (Models.Borrowed b : repo.borrowedDueBefore(now + DAY)) {
            String key = "bor_" + b.id + "_" + today;
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.borrowedDue(c, b, b.dueAt < now)) Prefs.markNotified(c, key);
        }

        // kedaluwarsa: sebulan, seminggu, dan pada harinya; dikunci ke tanggalnya supaya tanggal baru diingatkan lagi
        for (Item it : repo.expiringBefore(now + 31 * DAY)) {
            int left = id.kurasi.app.util.Expiry.daysLeft(it.expiresAt, now, tz);
            String stage = id.kurasi.app.util.Expiry.stage(left);
            if (stage == null) continue;
            String key = "exp_" + it.id + "_" + day.format(new java.util.Date(it.expiresAt)) + "_" + stage;
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.expiry(c, it, left)) Prefs.markNotified(c, key);
        }

        // pelunasan pre-order: tiga hari sebelum, pada harinya, dan sekali setelah lewat; dikunci ke tanggalnya
        for (Item it : repo.payDueBefore(now + (id.kurasi.app.util.PreOrder.PAY_WARN_DAYS + 1) * DAY)) {
            int left = id.kurasi.app.util.PreOrder.daysLeft(it.payDue, now, tz);
            String stage = id.kurasi.app.util.PreOrder.payStage(left);
            if (stage == null) continue;
            String key = "po_pay_" + it.id + "_" + day.format(new java.util.Date(it.payDue)) + "_" + stage;
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.payDue(c, it, left, Prefs.hideValue(c))) Prefs.markNotified(c, key);
        }

        // pesanan yang perkiraan tibanya sudah lewat: sekali per tanggal perkiraan
        for (Item it : repo.arrivalsBefore(now + DAY)) {
            int left = id.kurasi.app.util.PreOrder.daysLeft(it.arriveEta, now, tz);
            if (left > 0) continue;
            String key = "po_eta_" + it.id + "_" + day.format(new java.util.Date(it.arriveEta));
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.arrival(c, it, left)) Prefs.markNotified(c, key);
        }

        // masa tunggu wishlist selesai: sekali per tanggal selesai
        for (Item it : repo.waitOverBefore(now + DAY)) {
            if (!id.kurasi.app.util.WishWait.done(it.waitUntil, now, tz)) continue;
            String key = "wait_" + it.id + "_" + day.format(new java.util.Date(it.waitUntil));
            if (Prefs.wasNotified(c, key)) continue;
            if (Notifier.waitOver(c, it)) Prefs.markNotified(c, key);
        }

        // tantangan tidak belanja tercapai: sekali per pembelian terakhir dan target
        int noBuyTarget = Prefs.noBuyTarget(c);
        if (noBuyTarget > 0) {
            List<Long> bought = repo.purchaseDates();
            int[] streak = id.kurasi.app.util.NoBuy.streak(bought, now, tz);
            if (streak[0] >= noBuyTarget) {
                long last = 0;
                for (Long at : bought) if (at <= now) last = Math.max(last, at);
                String key = "nobuy_" + day.format(new java.util.Date(last)) + "_" + noBuyTarget;
                if (!Prefs.wasNotified(c, key) && Notifier.noBuyReached(c, streak[0])) Prefs.markNotified(c, key);
            }
        }

        // sinyal jual: sekali per barang per ambang
        int threshold = Prefs.sellSignal(c);
        List<Item> rising = new java.util.ArrayList<>();
        for (Item it : repo.sellSignals(threshold)) {
            if (!Prefs.wasNotified(c, "sell_" + it.id + "_" + threshold)) rising.add(it);
        }
        if (rising.size() > 3) {
            if (Notifier.sellSignals(c, rising.size(), rising.get(0).name, threshold)) {
                for (Item it : rising) Prefs.markNotified(c, "sell_" + it.id + "_" + threshold);
            }
        } else {
            boolean hidden = Prefs.hideValue(c);
            for (Item it : rising) {
                int pct = id.kurasi.app.util.SellSignal.gainPct(it.price, it.value);
                if (Notifier.sellSignal(c, it, pct, hidden)) Prefs.markNotified(c, "sell_" + it.id + "_" + threshold);
            }
        }

        // batas pengeluaran bulanan: 80% dan 100%
        long limit = Prefs.monthlyLimit(c);
        if (limit > 0) {
            long used = repo.spendThisMonth();
            int pct = (int) (used * 100 / limit);
            String stage = pct >= 100 ? "100" : pct >= 80 ? "80" : null;
            if (stage != null) {
                String key = "lim_" + month + "_" + stage;
                if (!Prefs.wasNotified(c, key)) {
                    if (Notifier.limit(c, pct, used, limit)) Prefs.markNotified(c, key);
                }
            }
        }
        // data belum dicadangkan lebih dari dua minggu
        if (BackupReminder.isDue(now, Prefs.lastBackup(c), Prefs.lastBackupReminder(c), repo.firstItemAt())
                && Notifier.backupDue(c)) {
            Prefs.setLastBackupReminder(c, now);
        }
        // versi baru di GitHub: beri tahu sekali per versi
        try {
            Updater.Info info = Updater.fetchNewer(c);
            if (info != null && !Prefs.wasNotified(c, "upd_" + info.version)
                    && Notifier.updateAvailable(c, info.version)) {
                Prefs.markNotified(c, "upd_" + info.version);
            }
        } catch (Exception ignored) {
            // tanpa internet atau GitHub tidak terjangkau: coba lagi di pemeriksaan berikutnya
        }
        return Result.success();
    }
}
