package com.pixelfox.agenda;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class CurrentClassWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_REFRESH_CURRENT_CLASS = "com.pixelfox.agenda.ACTION_REFRESH_CURRENT_CLASS";

    private static class ClassMatch {
        ClassItem subject;
        ClassItem.ScheduleSession session;
        int dayOffset;
        int startMin;
        int endMin;

        ClassMatch(ClassItem subject, ClassItem.ScheduleSession session, int dayOffset, int startMin, int endMin) {
            this.subject = subject;
            this.session = session;
            this.dayOffset = dayOffset;
            this.startMin = startMin;
            this.endMin = endMin;
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_REFRESH_CURRENT_CLASS.equals(intent.getAction())
                || TaskWidgetProvider.ACTION_REFRESH.equals(intent.getAction())) {
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
            ComponentName thisAppWidget = new ComponentName(context, CurrentClassWidgetProvider.class);
            int[] appWidgetIds = appWidgetManager.getAppWidgetIds(thisAppWidget);
            onUpdate(context, appWidgetManager, appWidgetIds);
        }
    }

    public static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_current_class);

        Calendar now = Calendar.getInstance();
        int currentHour = now.get(Calendar.HOUR_OF_DAY);
        int currentMinute = now.get(Calendar.MINUTE);
        int nowTotalMin = currentHour * 60 + currentMinute;

        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        List<ClassItem> classList = StorageHelper.loadClasses(context);

        ClassMatch activeMatch = null;
        List<ClassMatch> allUpcoming = new ArrayList<>();

        if (classList != null) {
            for (int offset = 0; offset < 7; offset++) {
                Calendar checkCal = (Calendar) now.clone();
                checkCal.add(Calendar.DAY_OF_YEAR, offset);
                String checkDateStr = sdfDate.format(checkCal.getTime());
                String checkDayName = StorageHelper.getDayName(checkCal);
                int checkDayIdx = StorageHelper.getDayIndexRobust(checkDayName);

                for (ClassItem subject : classList) {
                    if (subject.getSchedules() == null) continue;
                    for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                        if (session.getDay() == null) continue;
                        if (StorageHelper.getDayIndexRobust(session.getDay()) == checkDayIdx) {
                            if (session.isDiscarded(checkDateStr)) continue;

                            int startMin = parseTimeToMin(session.getStartTime());
                            int endMin = parseTimeToMin(session.getEndTime());

                            if (offset == 0 && startMin <= nowTotalMin && nowTotalMin < endMin) {
                                if (activeMatch == null) {
                                    activeMatch = new ClassMatch(subject, session, 0, startMin, endMin);
                                }
                            } else if (offset > 0 || startMin > nowTotalMin) {
                                allUpcoming.add(new ClassMatch(subject, session, offset, startMin, endMin));
                            }
                        }
                    }
                }
            }
        }

        // Ordenar todas las próximas clases cronológicamente por día y hora de inicio
        Collections.sort(allUpcoming, (a, b) -> {
            if (a.dayOffset != b.dayOffset) {
                return Integer.compare(a.dayOffset, b.dayOffset);
            }
            return Integer.compare(a.startMin, b.startMin);
        });

        // --- 1. SECCIÓN CLASE ACTUAL / TIEMPO LIBRE ---
        if (activeMatch != null) {
            views.setTextViewText(R.id.widget_current_label, context.getString(R.string.current_class_label));
            views.setTextViewText(R.id.widget_current_name, activeMatch.subject.getSubject());

            String timeRange = activeMatch.session.getStartTime() + " - " + activeMatch.session.getEndTime();
            views.setTextViewText(R.id.widget_current_time, timeRange);

            String currentLoc = formatLocationDetails(context, activeMatch.session, activeMatch.subject);
            if (!currentLoc.isEmpty()) {
                views.setTextViewText(R.id.widget_current_details, currentLoc);
                views.setViewVisibility(R.id.widget_current_details, View.VISIBLE);
            } else {
                views.setViewVisibility(R.id.widget_current_details, View.GONE);
            }
        } else {
            views.setTextViewText(R.id.widget_current_label, context.getString(R.string.current_class_label));
            views.setTextViewText(R.id.widget_current_name, context.getString(R.string.free_time));
            views.setTextViewText(R.id.widget_current_time, context.getString(R.string.enjoy_day));
            views.setViewVisibility(R.id.widget_current_details, View.GONE);
        }

        // --- 2. SECCIÓN SIGUIENTE CLASE ---
        ClassMatch selectedNext = !allUpcoming.isEmpty() ? allUpcoming.get(0) : null;

        if (selectedNext != null) {
            views.setTextViewText(R.id.widget_next_label, context.getString(R.string.next_class_label));
            views.setTextViewText(R.id.widget_next_name, selectedNext.subject.getSubject());

            String timeStr = selectedNext.session.getStartTime();
            if (selectedNext.dayOffset == 0) {
                views.setTextViewText(R.id.widget_next_time, selectedNext.session.getStartTime() + " - " + selectedNext.session.getEndTime());
            } else if (selectedNext.dayOffset == 1) {
                views.setTextViewText(R.id.widget_next_time, context.getString(R.string.tomorrow_time_prefix, timeStr));
            } else {
                String dayNameLocalized = StorageHelper.getLocalizedDayName(context, selectedNext.session.getDay());
                views.setTextViewText(R.id.widget_next_time, context.getString(R.string.day_at_format, dayNameLocalized, timeStr));
            }

            String nextLoc = formatLocationDetails(context, selectedNext.session, selectedNext.subject);
            if (!nextLoc.isEmpty()) {
                views.setTextViewText(R.id.widget_next_details, nextLoc);
                views.setViewVisibility(R.id.widget_next_details, View.VISIBLE);
            } else {
                views.setViewVisibility(R.id.widget_next_details, View.GONE);
            }
        } else {
            views.setTextViewText(R.id.widget_next_label, context.getString(R.string.next_class_label));
            views.setTextViewText(R.id.widget_next_name, context.getString(R.string.widget_no_classes_desc));
            views.setTextViewText(R.id.widget_next_time, "");
            views.setViewVisibility(R.id.widget_next_details, View.GONE);
        }

        // Intent para abrir el horario al hacer clic en el widget
        Intent openAppIntent = new Intent(context, MainMenu.class);
        openAppIntent.putExtra("shortcut_action", "open_schedule");
        PendingIntent pendingOpenApp = PendingIntent.getActivity(context, appWidgetId, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pendingOpenApp);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    public static void sendRefreshBroadcast(Context context) {
        Intent intent = new Intent(context, CurrentClassWidgetProvider.class);
        intent.setAction(ACTION_REFRESH_CURRENT_CLASS);
        context.sendBroadcast(intent);
    }

    private static String formatLocationDetails(Context context, ClassItem.ScheduleSession session, ClassItem subject) {
        if (session == null) return "";
        StringBuilder sb = new StringBuilder();
        String classroom = session.getClassroom();
        if (classroom != null && !classroom.isEmpty()) {
            sb.append(context.getString(R.string.classroom_prefix, classroom));
        }
        if (subject != null && subject.getBuilding() != null && !subject.getBuilding().isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(context.getString(R.string.building_prefix, subject.getBuilding()));
        }
        return sb.toString();
    }

    private static int parseTimeToMin(String time) {
        if (time == null || time.isEmpty()) return 0;
        try {
            String[] parts = time.split(":");
            int hours = Integer.parseInt(parts[0].trim());
            int mins = Integer.parseInt(parts[1].replaceAll("[^0-9]", "").trim());
            return hours * 60 + mins;
        } catch (Exception e) {
            return 0;
        }
    }
}
