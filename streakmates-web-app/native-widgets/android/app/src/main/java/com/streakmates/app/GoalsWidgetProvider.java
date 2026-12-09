package com.streakmates.app;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.view.View;
import android.widget.RemoteViews;

import com.streakmates.app.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class GoalsWidgetProvider extends AppWidgetProvider {
    private static final int MAX_VISIBLE_GOALS = 4;
    private static final int[] ROW_IDS = {
            R.id.goal_row_1, R.id.goal_row_2, R.id.goal_row_3, R.id.goal_row_4
    };
    private static final int[] TITLE_IDS = {
            R.id.goal_title_1, R.id.goal_title_2, R.id.goal_title_3, R.id.goal_title_4
    };
    private static final int[] PROGRESS_IDS = {
            R.id.goal_progress_1, R.id.goal_progress_2, R.id.goal_progress_3, R.id.goal_progress_4
    };
    private static final int[] COUNT_IDS = {
            R.id.goal_count_1, R.id.goal_count_2, R.id.goal_count_3, R.id.goal_count_4
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            manager.updateAppWidget(appWidgetId, createViews(context));
        }
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (int id : WidgetViews.widgetIds(context, GoalsWidgetProvider.class)) {
            manager.updateAppWidget(id, createViews(context));
        }
    }

    private static RemoteViews createViews(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_goals);
        WidgetViews.setTapIntent(context, views, R.id.goals_widget_root, 102);

        JSONObject snapshot = WidgetSnapshot.read(context);
        boolean loggedIn = snapshot != null && snapshot.optBoolean("loggedIn", false);
        JSONArray allGoals = loggedIn ? snapshot.optJSONArray("goals") : null;
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(new java.util.Date());
        List<JSONObject> todaysGoals = new ArrayList<>();
        if (allGoals != null) {
            for (int i = 0; i < allGoals.length(); i++) {
                JSONObject goal = allGoals.optJSONObject(i);
                if (goal != null && today.equals(goal.optString("date", ""))) {
                    todaysGoals.add(goal);
                }
            }
        }

        views.setTextViewText(R.id.goals_group,
                loggedIn ? snapshot.optString("groupName", "Streakmates") : "Streakmates");
        views.setTextViewText(R.id.goals_date, loggedIn ? "Today's goals" : "Open app to sync today's goals");
        views.setViewVisibility(R.id.goals_empty,
                todaysGoals.isEmpty() ? View.VISIBLE : View.GONE);

        for (int i = 0; i < MAX_VISIBLE_GOALS; i++) {
            if (i >= todaysGoals.size()) {
                views.setViewVisibility(ROW_IDS[i], View.GONE);
                continue;
            }
            JSONObject goal = todaysGoals.get(i);
            int total = Math.max(0, goal.optInt("total", 0));
            int done = Math.max(0, goal.optInt("done", 0));
            int max = Math.max(1, total);
            views.setViewVisibility(ROW_IDS[i], View.VISIBLE);
            views.setTextViewText(TITLE_IDS[i], goal.optString("title", "Goal"));
            views.setProgressBar(PROGRESS_IDS[i], max, Math.min(done, max), false);
            String type = goal.optString("type", "");
            String count = Math.min(done, max) + "/" + total;
            if (!type.isEmpty()) {
                count += " · " + type;
            }
            views.setTextViewText(COUNT_IDS[i], count);
        }
        return views;
    }
}
