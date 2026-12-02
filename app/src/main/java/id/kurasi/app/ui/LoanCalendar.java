package id.kurasi.app.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.CalendarContract;
import android.widget.Toast;

import java.util.Calendar;

import id.kurasi.app.data.Models.Loan;

/** Menawarkan jatuh tempo pinjaman ke aplikasi kalender HP. Tidak butuh izin: pengguna yang menyimpannya. */
final class LoanCalendar {
    private LoanCalendar() {}

    static void add(Activity a, Loan loan, String itemName) {
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(loan.dueAt);
        start.set(Calendar.HOUR_OF_DAY, 9);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        Intent insert = new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, itemName + " kembali dari " + loan.borrower)
                .putExtra(CalendarContract.Events.DESCRIPTION, "Jatuh tempo pinjaman dari Kurasi.")
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.getTimeInMillis())
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.getTimeInMillis() + 3600_000);
        try {
            a.startActivity(insert);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "Tidak ada aplikasi kalender di HP ini", Toast.LENGTH_SHORT).show();
        }
    }
}
