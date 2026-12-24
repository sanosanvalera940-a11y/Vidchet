package ru.school.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.graphics.*;
import android.os.Build;
import android.text.*;
import android.text.style.*;
import android.widget.RemoteViews;
import java.util.*;

public class ScheduleWidget extends AppWidgetProvider {
    static final String TICK = "ru.school.widget.TICK";
    static final String[] DAYS = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
    static final int PINK = 0xFFFF3B5C;

    static final String DEFAULT =
            "[Звонки]\n08:00-08:40\n08:50-09:30\n09:45-10:25\n10:40-11:20\n"
            + "11:30-12:10\n12:20-13:00\n13:10-13:50\n\n"
            + "[Пн]\nРус.яз;4\nМатем.;25\n\n[Вт]\n\n[Ср]\n\n[Чт]\n\n"
            + "[Пт]\nРус.яз;4\nМатем.;25\nИн.яз;26\nЛит-ра;4\nИстор.;8\nГориз.;4\nИЗО (м);6\n\n"
            + "[Сб]\n";

    static String load(Context c) {
        return c.getSharedPreferences("data", Context.MODE_PRIVATE).getString("text", DEFAULT);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        updateAll(c);
    }

    @Override
    public void onDisabled(Context c) {
        c.getSystemService(AlarmManager.class).cancel(tick(c));
    }

    static PendingIntent tick(Context c) {
        Intent i = new Intent(c, ScheduleWidget.class).setAction(TICK);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, ScheduleWidget.class));
        if (ids.length == 0) return;
        m.updateAppWidget(ids, build(c));

        AlarmManager am = c.getSystemService(AlarmManager.class);
        long next = (System.currentTimeMillis() / 60000 + 1) * 60000;
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExact(AlarmManager.RTC, next, tick(c));
        else
            am.set(AlarmManager.RTC, next, tick(c));
    }

    static RemoteViews build(Context c) {
        List<int[]> bells = new ArrayList<>();
        List<List<String[]>> week = new ArrayList<>();
        for (int i = 0; i < 7; i++) week.add(new ArrayList<>());

        int section = -2; // -1 звонки, 0..6 дни
        for (String raw : load(c).split("\n")) {
            String s = raw.trim();
            if (s.isEmpty()) continue;
            if (s.startsWith("[")) {
                String name = s.replace("[", "").replace("]", "").trim();
                section = name.equalsIgnoreCase("Звонки") ? -1 : -2;
                for (int d = 0; d < 7; d++)
                    if (DAYS[d].equalsIgnoreCase(name)) section = d;
            } else if (section == -1) {
                try {
                    String[] p = s.split("-");
                    int start = minutes(p[0]), end = minutes(p[1]);
                    if (end > start) bells.add(new int[]{start, end});
                } catch (RuntimeException ignored) { }
            } else if (section >= 0) {
                String[] p = s.split(";", 2);
                week.get(section).add(new String[]{p[0].trim(), p.length > 1 ? p[1].trim() : ""});
            }
        }

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));

        Calendar now = Calendar.getInstance();
        int day = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int min = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);

        int count = Math.min(week.get(day).size(), bells.size());
        int cur = 0;
        while (cur < count && min >= bells.get(cur)[1]) cur++;

        int offset = 0;
        if (cur == count) {
            cur = 0;
            count = 0;
            for (int d = 1; d <= 7 && count == 0; d++) {
                offset = d;
                count = Math.min(week.get((day + d) % 7).size(), bells.size());
            }
        }

        if (count == 0) {
            v.setTextViewText(R.id.top, "");
            v.setTextViewText(R.id.name, "Нет уроков");
            v.setTextViewText(R.id.next, "Открой приложение");
            v.setTextViewText(R.id.list, "");
            v.setImageViewBitmap(R.id.ring, ring(0, "—"));
            return v;
        }

        List<String[]> lessons = week.get((day + offset) % 7);
        String[] lesson = lessons.get(cur);
        int start = bells.get(cur)[0], end = bells.get(cur)[1];
        String time = String.format(Locale.US, "%d:%02d", start / 60, start % 60);

        String status;
        float part = 1;
        String center = time;
        if (offset > 0) {
            status = offset == 1 ? "ЗАВТРА" : DAYS[(day + offset) % 7].toUpperCase();
        } else if (min >= start) {
            status = "УРОК " + (cur + 1);
            part = (end - min) / (float) (end - start);
            center = String.valueOf(end - min);
        } else {
            status = cur == 0 ? "СКОРО" : "ПЕРЕМЕНА";
            if (cur > 0) part = (start - min) / (float) (start - bells.get(cur - 1)[1]);
            if (start - min < 100) center = String.valueOf(start - min);
        }

        SpannableStringBuilder top = new SpannableStringBuilder();
        if (!lesson[1].isEmpty()) top.append("каб. " + lesson[1] + " ");
        add(top, status, PINK, true);

        SpannableStringBuilder list = new SpannableStringBuilder();
        for (int i = 0; i < count; i++) {
            String[] l = lessons.get(i);
            String line = (i + 1) + ". " + l[0] + (l[1].isEmpty() ? "" : " (" + l[1] + ")");
            if (i > 0) list.append("\n");
            boolean active = offset == 0 && i == cur;
            int color = active ? PINK : (offset == 0 && i < cur ? 0xFF777777 : 0xFFFFFFFF);
            add(list, line, color, active);
        }

        v.setTextViewText(R.id.top, top);
        v.setTextViewText(R.id.name, icon(lesson[0]) + " " + lesson[0]);
        v.setTextViewText(R.id.next, cur + 1 < count
                ? "Далее:\n" + lessons.get(cur + 1)[0] : "Далее:\nДомой 🎉");
        v.setTextViewText(R.id.list, list);
        v.setImageViewBitmap(R.id.ring, ring(part, center));
        return v;
    }

    static int minutes(String s) {
        String[] p = s.trim().split(":");
        return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
    }

    static void add(SpannableStringBuilder b, String text, int color, boolean bold) {
        int from = b.length();
        b.append(text);
        b.setSpan(new ForegroundColorSpan(color), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (bold)
            b.setSpan(new StyleSpan(Typeface.BOLD), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    static String icon(String name) {
        String n = name.toLowerCase();
        if (n.startsWith("мат") || n.startsWith("алг") || n.startsWith("геом")) return "📐";
        if (n.startsWith("ист")) return "🏛";
        if (n.startsWith("изо")) return "🎨";
        if (n.startsWith("физ-") || n.startsWith("физра") || n.startsWith("физк")) return "⚽";
        return "📖";
    }

    static Bitmap ring(float part, String text) {
        Bitmap b = Bitmap.createBitmap(150, 150, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(14);
        p.setStrokeCap(Paint.Cap.ROUND);
        RectF r = new RectF(10, 10, 140, 140);
        p.setColor(0xFF333333);
        cv.drawArc(r, 0, 360, false, p);
        p.setColor(PINK);
        cv.drawArc(r, -90, 360 * part, false, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        p.setTextSize(text.length() > 3 ? 34 : 46);
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        cv.drawText(text, 75, 75 - (p.ascent() + p.descent()) / 2, p);
        return b;
    }
}
