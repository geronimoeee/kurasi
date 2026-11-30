package id.kurasi.app.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import id.kurasi.app.util.Prefs;

/** Dipanggil sistem setelah pengguna memilih tujuan di menu bagikan cadangan. Batal memilih tidak memanggil ini. */
public class BackupSharedReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Prefs.setLastBackup(context, System.currentTimeMillis());
    }
}
