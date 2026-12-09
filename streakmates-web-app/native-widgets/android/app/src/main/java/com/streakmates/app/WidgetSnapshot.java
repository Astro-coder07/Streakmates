package com.streakmates.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.regex.Pattern;

final class WidgetSnapshot {
    private static final String PREFERENCES = "streakmates_widget_snapshot";
    private static final String PAYLOAD_KEY = "payload";
    private static final int MAX_PAYLOAD_LENGTH = 262144;
    private static final int MAX_ITEMS = 500;
    private static final Pattern DATE_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern MONTH_PATTERN = Pattern.compile("\\d{4}-\\d{2}");

    private WidgetSnapshot() {
    }

    static synchronized boolean store(Context context, String payload) {
        if (payload == null || payload.length() > MAX_PAYLOAD_LENGTH) {
            return false;
        }
        try {
            JSONObject json = new JSONObject(payload);
            Object version = json.opt("version");
            Object loggedIn = json.opt("loggedIn");
            if (!(version instanceof Number)
                    || ((Number) version).intValue() != 1
                    || !(loggedIn instanceof Boolean)) {
                return false;
            }
            SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
            if (!((Boolean) loggedIn)) {
                preferences.edit().remove(PAYLOAD_KEY).apply();
                return true;
            }

            if (!(json.opt("username") instanceof String)
                    || !(json.opt("groupName") instanceof String)
                    || !(json.opt("today") instanceof String)
                    || !(json.opt("month") instanceof String)
                    || !(json.opt("goals") instanceof JSONArray)
                    || !(json.opt("calendar") instanceof JSONArray)) {
                return false;
            }
            String today = json.optString("today");
            String month = json.optString("month");
            JSONArray goals = json.optJSONArray("goals");
            JSONArray calendar = json.optJSONArray("calendar");
            if (!DATE_PATTERN.matcher(today).matches()
                    || !MONTH_PATTERN.matcher(month).matches()
                    || goals == null
                    || calendar == null
                    || goals.length() > MAX_ITEMS
                    || calendar.length() > MAX_ITEMS) {
                return false;
            }
            preferences.edit().putString(PAYLOAD_KEY, payload).apply();
            return true;
        } catch (JSONException exception) {
            return false;
        }
    }

    static JSONObject read(Context context) {
        String payload = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getString(PAYLOAD_KEY, null);
        if (payload == null) {
            return null;
        }
        try {
            return new JSONObject(payload);
        } catch (JSONException exception) {
            return null;
        }
    }

    static void updateAll(Context context) {
        CalendarWidgetProvider.updateAll(context);
        GoalsWidgetProvider.updateAll(context);
    }
}
