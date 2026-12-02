package id.kurasi.app.ui;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.provider.Settings;

/** Kemiringan HP relatif terhadap posisi saat dipegang, dalam rentang -1 sampai 1. Untuk kilau kartu. */
final class TiltSensor implements SensorEventListener {
    interface Listener {
        void onTilt(float x, float y);
    }

    /** Selisih gravitasi (m/s2) yang dianggap miring penuh. */
    private static final float FULL = 3.5f;

    private final Context context;
    private final Listener listener;
    private SensorManager manager;
    private final float[] now = new float[2], rest = new float[2];
    private boolean started;

    TiltSensor(Context c, Listener l) {
        context = c.getApplicationContext();
        listener = l;
    }

    void start() {
        // animasi dimatikan di pengaturan aksesibilitas: kilaunya ikut diam
        if (Settings.Global.getFloat(context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return;
        manager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (manager == null) return;
        Sensor sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (sensor == null) sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (sensor == null) return;
        started = false;
        manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
    }

    void stop() {
        if (manager != null) manager.unregisterListener(this);
        listener.onTilt(0, 0);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        for (int i = 0; i < 2; i++) {
            if (!started) now[i] = rest[i] = event.values[i];
            // halus: getaran tangan diredam
            now[i] += 0.2f * (event.values[i] - now[i]);
            // titik diam mengikuti pelan, jadi kilaunya hilang saat HP ditahan di posisi baru
            rest[i] += 0.01f * (now[i] - rest[i]);
        }
        started = true;
        listener.onTilt(clamp((now[0] - rest[0]) / FULL), clamp((now[1] - rest[1]) / FULL));
    }

    private static float clamp(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
