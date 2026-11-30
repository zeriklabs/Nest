package com.pixelfox.agenda;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.List;

public class TaskWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_REFRESH = "com.pixelfox.agenda.ACTION_REFRESH";
    private static final int[] DAY_IDS = {R.id.day1, R.id.day2, R.id.day3, R.id.day4, R.id.day5, R.id.day6};

    private static class SessionEntry {
        ClassItem subject;
        ClassItem.ScheduleSession session;
        SessionEntry(ClassItem subject, ClassItem.ScheduleSession session) {
            this.subject = subject;
            this.session = session;
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_layout);
            views.removeAllViews(R.id.widget_table_container);

            List<ClassItem> subjects = StorageHelper.loadClasses(context);
            List<SessionEntry> allSessions = new ArrayList<>();
            if (subjects != null) {
                for (ClassItem s : subjects) {
                    for (ClassItem.ScheduleSession sess : s.getSchedules()) {
                        allSessions.add(new SessionEntry(s, sess));
                    }
                }
            }

            if (allSessions.isEmpty()) {
                views.setViewVisibility(R.id.widget_table_container, View.GONE);
                views.setViewVisibility(R.id.widget_empty_view, View.VISIBLE);
            } else {
                views.setViewVisibility(R.id.widget_table_container, View.VISIBLE);
                views.setViewVisibility(R.id.widget_empty_view, View.GONE);
                
                int minHour = 24;
                int maxHour = 0;

                for (SessionEntry entry : allSessions) {
                    int start = timeToMin(entry.session.getStartTime()) / 60;
                    int end = (timeToMin(entry.session.getEndTime()) + 59) / 60; 
                    if (start < minHour) minHour = start;
                    if (end > maxHour) maxHour = end;
                }

                if (minHour > maxHour) {
                    minHour = 7;
                    maxHour = 22;
                }

                for (int hour = minHour; hour < maxHour; hour++) {
                    addTimeRow(context, views, hour, 0, allSessions);
                    addTimeRow(context, views, hour, 30, allSessions);
                }
            }

            Intent intent = new Intent(context, MainMenu.class);
            intent.putExtra("shortcut_action", "open_schedule");
            views.setOnClickPendingIntent(R.id.widget_main_background, 
                PendingIntent.getActivity(context, appWidgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            
            appWidgetManager.updateAppWidget(appWidgetId, views);
        }
    }

    private void addTimeRow(Context context, RemoteViews container, int hour, int minutes, List<SessionEntry> entries) {
        RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_schedule_row);
        
        if (minutes == 0) {
            row.setTextViewText(R.id.row_time_label, hour + ":00");
        } else {
            row.setTextViewText(R.id.row_time_label, "");
        }

        int currentTotalMin = hour * 60 + minutes;

        for (int i = 0; i < DAY_IDS.length; i++) {
            SessionEntry activeEntry = null;
            
            for (SessionEntry entry : entries) {
                if (StorageHelper.getDayIndexRobust(entry.session.getDay()) == i) {
                    int start = timeToMin(entry.session.getStartTime());
                    int end = timeToMin(entry.session.getEndTime());
                    if (currentTotalMin >= start && currentTotalMin < end) {
                        activeEntry = entry;
                        break;
                    }
                }
            }

            if (activeEntry != null) {
                int start = timeToMin(activeEntry.session.getStartTime());
                int end = timeToMin(activeEntry.session.getEndTime());
                int totalBlocks = (end - start) / 30;
                int currentBlockIndex = (currentTotalMin - start) / 30;
                
                if (currentBlockIndex == totalBlocks / 2) {
                    row.setTextViewText(DAY_IDS[i], getAbbreviation(activeEntry.subject.getSubject()));
                } else {
                    row.setTextViewText(DAY_IDS[i], "");
                }
                
                row.setTextColor(DAY_IDS[i], Color.WHITE);
                
                String colorHex = activeEntry.subject.getColor() != null ? activeEntry.subject.getColor() : "#1A237E";
                row.setInt(DAY_IDS[i], "setBackgroundColor", Color.parseColor(colorHex));
            } else {
                row.setTextViewText(DAY_IDS[i], "");
                row.setInt(DAY_IDS[i], "setBackgroundColor", 0x00000000);
            }
        }
        container.addView(R.id.widget_table_container, row);
    }

    private String getAbbreviation(String subject) {
        if (subject == null || subject.isEmpty()) return "";
        if (subject.length() <= 6) return subject;
        String[] words = subject.split(" ");
        if (words.length > 1) {
            StringBuilder sb = new StringBuilder();
            for (String word : words) if (!word.isEmpty()) sb.append(word.charAt(0));
            return sb.toString().toUpperCase();
        }
        return subject.substring(0, Math.min(subject.length(), 4)).toUpperCase();
    }

    private int timeToMin(String time) {
        if (time == null || time.isEmpty()) return -1;
        try {
            String[] p = time.split(":");
            int h = Integer.parseInt(p[0].trim());
            int m = Integer.parseInt(p[1].replaceAll("[^0-9]", "").trim());
            return h * 60 + m;
        } catch (Exception e) { return -1; }
    }


    public static void sendRefreshBroadcast(Context context) {
        Intent intent = new Intent(context, TaskWidgetProvider.class);
        intent.setAction(ACTION_REFRESH);
        ComponentName cn = new ComponentName(context, TaskWidgetProvider.class);
        int[] ids = AppWidgetManager.getInstance(context).getAppWidgetIds(cn);
        if (ids != null && ids.length > 0) {
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            context.sendBroadcast(intent);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            AppWidgetManager awm = AppWidgetManager.getInstance(context);
            int[] ids = awm.getAppWidgetIds(new ComponentName(context, getClass()));
            if (ids != null && ids.length > 0) {
                onUpdate(context, awm, ids);
            }
        }
        super.onReceive(context, intent);
    }
}
