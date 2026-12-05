package in.mpstme.raiden;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Home-screen widget: the next class with a live countdown.
 * Small  (down to 1x1): room number, subject short form, "in 12:34".
 * Medium (wide strip):  room + floor, the subject in full, time, type and teacher / class.
 * Large  (tall):        the medium block plus the rest of today.
 * The app writes the coming week into SharedPreferences (WidgetBridgePlugin); an alarm refreshes the widget
 * when a class starts or ends, and the countdown itself ticks on its own (Chronometer).
 */
public class RaidenWidget extends AppWidgetProvider {
    static final String PREFS = "raiden_widget";
    static final String ACTION_TICK = "in.mpstme.raiden.WIDGET_TICK";

    static class Cls {
        String course = "", shortName = "", room = "", roomShort = "", floor = "", kind = "", who = "", status = "normal";
        long start, end;
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) render(ctx, mgr, id);
        scheduleNext(ctx);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle opts) {
        render(ctx, mgr, id);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (ACTION_TICK.equals(intent.getAction())) updateAll(ctx);
    }

    @Override
    public void onDisabled(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(tickIntent(ctx));
    }

    static void updateAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, RaidenWidget.class));
        for (int id : ids) render(ctx, mgr, id);
        scheduleNext(ctx);
    }

    // ------------------------------------------------------------------ data
    static String role(Context ctx) {
        try {
            String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", "{}");
            return new JSONObject(raw).optString("role", "");
        } catch (Exception e) {
            return "";
        }
    }

    static List<Cls> load(Context ctx) {
        List<Cls> out = new ArrayList<>();
        try {
            String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", "{}");
            JSONArray arr = new JSONObject(raw).optJSONArray("items");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Cls c = new Cls();
                c.course = o.optString("c");
                c.shortName = o.optString("s");
                c.room = o.optString("r");
                c.roomShort = o.optString("rs");
                c.floor = o.optString("f");
                c.kind = o.optString("k");
                c.who = o.optString("w");
                c.status = o.optString("x", "normal");
                c.start = o.optLong("st");
                c.end = o.optLong("en");
                if (!"cancelled".equals(c.status) && c.end > c.start) out.add(c);
            }
        } catch (Exception ignored) {
        }
        Collections.sort(out, (a, b) -> Long.compare(a.start, b.start));
        return out;
    }

    static String hm(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    static boolean sameDay(long a, long b) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance();
        x.setTimeInMillis(a);
        y.setTimeInMillis(b);
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
    }

    static String dayWord(long t, long now) {
        if (sameDay(t, now)) return "";
        if (sameDay(t, now + 86400000L)) return "Tomorrow ";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.US) + " ";
    }

    // ------------------------------------------------------------------ drawing
    static int size(AppWidgetManager mgr, int id) {
        Bundle o = mgr.getAppWidgetOptions(id);
        int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110);
        int h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 60);
        if (h >= 150 && w >= 170) return 2;
        if (w >= 170) return 1;
        return 0;
    }

    static void render(Context ctx, AppWidgetManager mgr, int id) {
        int size = size(mgr, id);
        int layout = size == 2 ? R.layout.widget_large : size == 1 ? R.layout.widget_medium : R.layout.widget_small;
        RemoteViews v = new RemoteViews(ctx.getPackageName(), layout);
        v.setOnClickPendingIntent(R.id.w_root, openApp(ctx));

        long now = System.currentTimeMillis();
        List<Cls> all = load(ctx);
        Cls cur = null, next = null;
        for (Cls c : all) {
            if (cur == null && c.start <= now && now < c.end) cur = c;
            else if (next == null && c.start > now) next = c;
        }
        Cls show = cur != null ? cur : next;

        if (show == null) {
            String r = role(ctx);
            String msg = all.isEmpty() && ("dean".equals(r) || "admin".equals(r)) ? "The widget shows a student's or teacher's next class"
                    : all.isEmpty() ? "Open Raiden to load your timetable" : "No classes in the coming week";
            v.setViewVisibility(R.id.w_body, View.GONE);
            v.setViewVisibility(R.id.w_empty, View.VISIBLE);
            v.setTextViewText(R.id.w_empty, msg);
            if (size == 2) {
                v.setViewVisibility(R.id.w_later, View.GONE);
                v.removeAllViews(R.id.w_list);
            }
            mgr.updateAppWidget(id, v);
            return;
        }
        v.setViewVisibility(R.id.w_body, View.VISIBLE);
        v.setViewVisibility(R.id.w_empty, View.GONE);

        boolean live = show == cur;
        String tag = "extra".equals(show.status) ? " · EXTRA" : "room".equals(show.status) ? " · NEW ROOM" : "";
        v.setTextViewText(R.id.w_label, (live ? "NOW" : (dayWord(show.start, now) + "NEXT").toUpperCase(Locale.US)) + tag);
        long target = live ? show.end : show.start;
        if (Build.VERSION.SDK_INT >= 24) {
            v.setViewVisibility(R.id.w_chrono, View.VISIBLE);
            v.setViewVisibility(R.id.w_mins, View.GONE);
            v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime() + (target - now), live ? "ends %s" : "in %s", true);
            v.setChronometerCountDown(R.id.w_chrono, true);
        } else {
            long mins = Math.max(1, (target - now) / 60000);
            v.setViewVisibility(R.id.w_chrono, View.GONE);
            v.setViewVisibility(R.id.w_mins, View.VISIBLE);
            v.setTextViewText(R.id.w_mins, (live ? "ends in " : "in ") + mins + " min");
        }
        v.setTextViewText(R.id.w_room, show.roomShort.isEmpty() ? "TBA" : show.roomShort);

        if (size == 0) {
            v.setTextViewText(R.id.w_title, show.shortName);
        } else {
            v.setTextViewText(R.id.w_title, show.course);
            v.setTextViewText(R.id.w_floor, show.floor.isEmpty() ? show.room : show.floor);
            StringBuilder sub = new StringBuilder(hm(show.start)).append("–").append(hm(show.end));
            if (!show.kind.isEmpty()) sub.append(" · ").append(show.kind);
            if (!show.who.isEmpty()) sub.append(" · ").append(show.who);
            v.setTextViewText(R.id.w_sub, sub.toString());
        }

        if (size == 2) {
            v.removeAllViews(R.id.w_list);
            int n = 0;
            for (Cls c : all) {
                if (c == show || c.start <= show.start || !sameDay(c.start, show.start)) continue;
                if (n == 4) break;
                RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.widget_row);
                row.setTextViewText(R.id.r_time, hm(c.start));
                row.setTextViewText(R.id.r_title, c.course);
                row.setTextViewText(R.id.r_room, c.roomShort.isEmpty() ? "TBA" : c.roomShort);
                v.addView(R.id.w_list, row);
                n++;
            }
            v.setViewVisibility(R.id.w_later, n > 0 ? View.VISIBLE : View.GONE);
            v.setTextViewText(R.id.w_later, sameDay(show.start, now) ? "LATER TODAY" : "LATER THAT DAY");
        }
        mgr.updateAppWidget(id, v);
    }

    // ------------------------------------------------------------------ refresh when a class starts or ends
    static void scheduleNext(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = tickIntent(ctx);
        long now = System.currentTimeMillis(), when = Long.MAX_VALUE;
        for (Cls c : load(ctx)) {
            if (c.start > now) when = Math.min(when, c.start);
            if (c.end > now) when = Math.min(when, c.end);
        }
        if (when == Long.MAX_VALUE) {
            am.cancel(pi);
            return;
        }
        am.setWindow(AlarmManager.RTC, when + 1000, 60000, pi);
    }

    static int flags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    static PendingIntent tickIntent(Context ctx) {
        Intent i = new Intent(ctx, RaidenWidget.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(ctx, 7, i, flags());
    }

    static PendingIntent openApp(Context ctx) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 0, i, flags());
    }
}
