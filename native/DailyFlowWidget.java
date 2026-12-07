package com.dailyflow.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Home screen widget: next prayer and today's habits. */
public class DailyFlowWidget extends AppWidgetProvider {
    public static final String PREFS = "dailyflow_widget";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) manager.updateAppWidget(id, build(context));
    }

    public static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, DailyFlowWidget.class));
        for (int id : ids) manager.updateAppWidget(id, build(context));
    }

    static RemoteViews build(Context context) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.dailyflow_widget);
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", "");
        String prayer = "Open DailyFlow";
        String time = "Tap to set up your day";
        String list = "";
        String level = "";
        long stepGoal = 0;
        int done = 0;
        int total = 0;
        try {
            if (raw != null && raw.length() > 0) {
                JSONObject o = new JSONObject(raw);
                long now = System.currentTimeMillis();
                JSONArray pr = o.optJSONArray("prayers");
                if (pr != null) {
                    for (int i = 0; i < pr.length(); i++) {
                        JSONObject p = pr.getJSONObject(i);
                        long t = p.getLong("t");
                        if (t > now) {
                            long mins = (t - now) / 60000;
                            prayer = p.optString("n", "");
                            time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(t))
                                + "  ·  in " + (mins >= 60 ? (mins / 60) + "h " + (mins % 60) + "m" : mins + "m");
                            break;
                        }
                    }
                }
                JSONArray hs = o.optJSONArray("habits");
                StringBuilder sb = new StringBuilder();
                if (hs != null) {
                    total = hs.length();
                    for (int i = 0; i < hs.length(); i++) {
                        JSONObject h = hs.getJSONObject(i);
                        boolean d = h.optBoolean("d", false);
                        if (d) done++;
                        if (i < 5) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(d ? "✓  " : "○  ").append(h.optString("n", ""));
                        }
                    }
                }
                list = sb.toString();
                level = o.optString("level", "");
                stepGoal = o.optLong("stepGoal", 0);
            }
        } catch (Exception e) {
            // keep defaults
        }
        v.setTextViewText(R.id.w_prayer, prayer);
        v.setTextViewText(R.id.w_time, time);
        long steps = -1;
        try { steps = HealthSteps.todaySteps(context); } catch (Exception e) { }
        v.setTextViewText(R.id.w_steps, steps >= 0
            ? "Steps today  " + String.format(Locale.US, "%,d", steps) + (stepGoal > 0 ? " / " + String.format(Locale.US, "%,d", stepGoal) : "")
            : "Steps today  open the app to start");
        v.setTextViewText(R.id.w_habits, "Today's habits  " + done + "/" + total);
        v.setTextViewText(R.id.w_list, list);
        v.setTextViewText(R.id.w_level, level);
        v.setProgressBar(R.id.w_bar, Math.max(total, 1), done, false);
        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.w_root, pi);
        return v;
    }
}
