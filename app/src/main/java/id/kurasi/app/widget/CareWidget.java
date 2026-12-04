package id.kurasi.app.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Care;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.CareActivity;
import id.kurasi.app.util.CareDue;

/** Widget layar utama: jadwal perawatan yang sudah waktunya, paling lama terlambat dulu. */
public class CareWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, views(c));
    }

    public static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, CareWidget.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews v = views(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    private static RemoteViews views(Context c) {
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        List<Care> due = new ArrayList<>();
        for (Care t : CareDue.byDue(Repo.get(c).allCare())) if (CareDue.isDue(t, now, tz)) due.add(t);

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_care);
        v.setTextViewText(R.id.cCount, String.valueOf(due.size()));
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < Math.min(3, due.size()); i++) {
            Care t = due.get(i);
            if (lines.length() > 0) lines.append('\n');
            lines.append(t.name).append(' ').append(t.itemName);
            int left = CareDue.daysLeft(CareDue.dueAt(t), now, tz);
            if (left < 0) lines.append(" (").append(CareDue.when(left)).append(')');
        }
        if (due.size() > 3) lines.append("\n+").append(due.size() - 3).append(" lainnya");
        v.setTextViewText(R.id.cLines, due.isEmpty() ? "Semua sudah dirawat" : lines.toString());
        Intent i = new Intent(c, CareActivity.class);
        PendingIntent pi = PendingIntent.getActivity(c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.cRoot, pi);
        return v;
    }
}
