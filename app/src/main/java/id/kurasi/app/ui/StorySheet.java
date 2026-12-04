package id.kurasi.app.ui;

import android.app.Activity;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;

/** Rekam cerita singkat di balik barang: asal-usulnya, dari siapa, kenapa berarti. */
final class StorySheet {
    static final int MAX_MS = 120_000;

    private final Activity a;
    private final Item item;
    private final Runnable after;
    private final NeoSheet sheet;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextView clock, hint;
    private final TextView record, play, save;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private File take;
    private long startedAt, length;
    private boolean saved;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (recorder == null) return;
            long ms = System.currentTimeMillis() - startedAt;
            clock.setText(time(ms) + " / " + time(MAX_MS));
            main.postDelayed(this, 250);
        }
    };

    static void show(Activity a, Item item, Runnable after) {
        new StorySheet(a, item, after).sheet.show();
    }

    private StorySheet(Activity a, Item item, Runnable after) {
        this.a = a;
        this.item = item;
        this.after = after;
        sheet = new NeoSheet(a, "Cerita barang");
        LinearLayout body = sheet.body();
        hint = new TextView(a, null, 0, R.style.Neo_Body);
        hint.setText("Ceritakan asal-usul " + item.name + ": kapan didapat, dari siapa, dan kenapa berarti. "
                + "Paling lama 2 menit. Rekamannya tersimpan di HP dan ikut cadangan.");
        hint.setTextSize(14);
        body.addView(hint);

        clock = new TextView(a, null, 0, R.style.Neo_Display);
        clock.setTextSize(44);
        clock.setGravity(Gravity.CENTER);
        clock.setText("0:00 / " + time(MAX_MS));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cl.topMargin = Neo.dp(a, 16);
        body.addView(clock, cl);

        record = Ui.button(a, "Mulai rekam", 0, v -> toggleRecord());
        body.addView(record, Ui.fullWidth(a, 56, 14));
        LinearLayout row = new LinearLayout(a);
        row.setBaselineAligned(false);
        play = Ui.oneLine(Ui.button(a, "Putar hasil", 1, v -> togglePlay()));
        save = Ui.oneLine(Ui.button(a, "Simpan cerita", 0, v -> keep()));
        row.addView(play, new LinearLayout.LayoutParams(0, Neo.dp(a, 54), 1));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, Neo.dp(a, 54), 1);
        sl.setMarginStart(Neo.dp(a, 10));
        row.addView(save, sl);
        body.addView(row, Ui.fullWidth(a, 54, 10));
        if (item.storyAudio != null && !item.storyAudio.isEmpty()) {
            body.addView(Ui.button(a, "Hapus cerita yang tersimpan", 2, v -> {
                Repo.get(a).setStory(item.id, "");
                toast("Cerita dihapus");
                sheet.dismiss();
            }), Ui.fullWidth(a, 54, 10));
        }
        enable(false);
        sheet.onDismiss(() -> {
            stopRecording(false);
            stopPlaying();
            // rekaman yang tidak disimpan langsung dibuang
            if (!saved && take != null) {
                //noinspection ResultOfMethodCallIgnored
                take.delete();
            }
            if (after != null) after.run();
        });
    }

    private void enable(boolean hasTake) {
        for (TextView b : new TextView[]{play, save}) {
            b.setEnabled(hasTake);
            b.setAlpha(hasTake ? 1f : 0.4f);
        }
    }

    private void toggleRecord() {
        if (recorder != null) {
            stopRecording(true);
            return;
        }
        stopPlaying();
        if (take != null) {
            //noinspection ResultOfMethodCallIgnored
            take.delete();
        }
        take = ImageStore.newFile(a, "m4a");
        MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(a) : newLegacyRecorder();
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setAudioEncodingBitRate(96_000);
            r.setAudioSamplingRate(44_100);
            r.setMaxDuration(MAX_MS);
            r.setOutputFile(take.getAbsolutePath());
            r.setOnInfoListener((mr, what, extra) -> {
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stopRecording(true);
            });
            r.prepare();
            r.start();
        } catch (Exception e) {
            r.release();
            toast("Mikrofon tidak bisa dipakai");
            return;
        }
        recorder = r;
        startedAt = System.currentTimeMillis();
        record.setText("BERHENTI");
        enable(false);
        main.post(tick);
    }

    @SuppressWarnings("deprecation")
    private static MediaRecorder newLegacyRecorder() {
        return new MediaRecorder();
    }

    private void stopRecording(boolean keepTake) {
        if (recorder == null) return;
        main.removeCallbacks(tick);
        boolean ok = true;
        try {
            recorder.stop();
        } catch (RuntimeException e) {
            // berhenti terlalu cepat: belum ada suara yang terekam
            ok = false;
        }
        recorder.release();
        recorder = null;
        length = System.currentTimeMillis() - startedAt;
        record.setText("REKAM ULANG");
        if (!ok || !keepTake || length < 1000) {
            if (keepTake) toast("Rekamannya terlalu pendek");
            if (take != null) {
                //noinspection ResultOfMethodCallIgnored
                take.delete();
            }
            take = null;
            clock.setText("0:00 / " + time(MAX_MS));
            enable(false);
            return;
        }
        clock.setText(time(length));
        enable(true);
    }

    private void togglePlay() {
        if (player != null) {
            stopPlaying();
            return;
        }
        if (take == null) return;
        try {
            MediaPlayer p = new MediaPlayer();
            p.setDataSource(take.getAbsolutePath());
            p.setOnCompletionListener(mp -> stopPlaying());
            p.prepare();
            p.start();
            player = p;
            play.setText("BERHENTI");
        } catch (Exception e) {
            toast("Rekaman tidak bisa diputar");
        }
    }

    private void stopPlaying() {
        if (player == null) return;
        player.release();
        player = null;
        play.setText("PUTAR HASIL");
    }

    private void keep() {
        if (take == null || recorder != null) return;
        stopPlaying();
        saved = true;
        Repo.get(a).setStory(item.id, take.getAbsolutePath());
        toast("Cerita disimpan");
        sheet.dismiss();
    }

    private void toast(String msg) {
        Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
    }

    static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }
}
