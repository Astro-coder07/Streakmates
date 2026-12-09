package com.streakmates.app;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.graphics.Color;
import android.widget.RemoteViews;

import com.streakmates.app.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class CalendarWidgetProvider extends AppWidgetProvider {
    private static final String[] WEEKDAYS = {"M", "T", "W", "T", "F", "S", "S"};

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            manager.updateAppWidget(appWidgetId, createViews(context));
        }
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (int id : WidgetViews.widgetIds(context, CalendarWidgetProvider.class)) {
            manager.updateAppWidget(id, createViews(context));
        }
    }

    private static RemoteViews createViews(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_calendar);
        WidgetViews.setTapIntent(context, views, R.id.calendar_widget_root, 101);
        for (int i = 0; i < WEEKDAYS.length; i++) {
            int id = context.getResources().getIdentifier(
                    "calendar_weekday_" + (i + 1), "id", context.getPackageName());
            views.setTextViewText(id, WEEKDAYS[i]);
        }

        JSONObject snapshot = WidgetSnapshot.read(context);
        boolean loggedIn = snapshot != null && snapshot.optBoolean("loggedIn", false);
        if (!loggedIn) {
            views.setTextViewText(R.id.calendar_group, "Streakmates");
            views.setTextViewText(R.id.calendar_month, "Open app to sync calendar");
            clearCells(context, views);
            return views;
        }

        views.setTextViewText(R.id.calendar_group, snapshot.optString("groupName", ""));
        Calendar firstDay = parseMonth(new SimpleDateFormat("yyyy-MM", Locale.US)
                .format(new java.util.Date()));
        if (firstDay == null) {
            views.setTextViewText(R.id.calendar_month, "Calendar");
            clearCells(context, views);
            return views;
        }

        views.setTextViewText(R.id.calendar_month,
                new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(firstDay.getTime()));
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
        Map<String, Boolean> events = getEventStatus(snapshot.optJSONArray("calendar"));
        int startOffset = (firstDay.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        Calendar cellDate = (Calendar) firstDay.clone();
        cellDate.add(Calendar.DAY_OF_MONTH, -startOffset);
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        for (int i = 0; i < 42; i++) {
            int id = cellId(context, i);
            String date = dateFormat.format(cellDate.getTime());
            boolean inMonth = cellDate.get(Calendar.MONTH) == firstDay.get(Calendar.MONTH);
            Boolean complete = events.get(date);
            String mark = complete == null ? "" : (complete ? "✓" : "•");
            views.setTextViewText(id, cellDate.get(Calendar.DAY_OF_MONTH) + mark);
            views.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, 10);
            int textColor = date.equals(today) ? R.color.calendar_today_text
                    : inMonth ? R.color.text_primary : R.color.calendar_muted;
            views.setTextColor(id, context.getColor(textColor));
            int background = Color.TRANSPARENT;
            if (date.equals(today)) {
                background = context.getColor(R.color.calendar_today);
            } else if (complete != null) {
                background = context.getColor(complete
                        ? R.color.calendar_complete : R.color.calendar_incomplete);
            }
            views.setInt(id, "setBackgroundColor", background);
            cellDate.add(Calendar.DAY_OF_MONTH, 1);
        }
        return views;
    }

    private static void clearCells(Context context, RemoteViews views) {
        for (int i = 0; i < 42; i++) {
            int id = cellId(context, i);
            views.setTextViewText(id, "");
            views.setInt(id, "setBackgroundColor", Color.TRANSPARENT);
        }
    }

    private static int cellId(Context context, int index) {
        return context.getResources().getIdentifier(
                String.format(Locale.US, "calendar_day_%02d", index + 1),
                "id",
                context.getPackageName());
    }

    private static Calendar parseMonth(String value) {
        if (!value.matches("\\d{4}-\\d{2}")) {
            return null;
        }
        try {
            int year = Integer.parseInt(value.substring(0, 4));
            int month = Integer.parseInt(value.substring(5, 7));
            if (month < 1 || month > 12) {
                return null;
            }
            Calendar calendar = Calendar.getInstance();
            calendar.clear();
            calendar.set(year, month - 1, 1);
            return calendar;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static Map<String, Boolean> getEventStatus(JSONArray calendar) {
        Map<String, Boolean> events = new HashMap<>();
        if (calendar == null) {
            return events;
        }
        for (int i = 0; i < calendar.length(); i++) {
            JSONObject event = calendar.optJSONObject(i);
            if (event == null) {
                continue;
            }
            String date = event.optString("date", "");
            if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
                continue;
            }
            boolean complete = event.optBoolean("complete", false);
            Boolean previous = events.get(date);
            events.put(date, previous == null ? complete : previous && complete);
        }
        return events;
    }
}
