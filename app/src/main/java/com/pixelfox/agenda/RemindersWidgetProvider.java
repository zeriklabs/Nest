package com.pixelfox.agenda;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

import java.util.List;

public class RemindersWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_COMPLETE = "com.pixelfox.agenda.ACTION_COMPLETE";
    public static final String ACTION_ADD = "com.pixelfox.agenda.ACTION_ADD";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
        super.onUpdate(context, appWidgetManager, appWidgetIds);
    }

    static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_reminders);
        views.setViewVisibility(R.id.widget_preview_container, View.GONE);

        // Set up the intent that starts the RemindersWidgetService, which will
        // provide the views for this collection.
        Intent intent = new Intent(context, RemindersWidgetService.class);
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        intent.setData(Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME)));
        views.setRemoteAdapter(R.id.widget_list, intent);
        views.setEmptyView(R.id.widget_list, R.id.widget_empty_view);

        // Click template for list items
        Intent clickIntent = new Intent(context, RemindersWidgetProvider.class);
        clickIntent.setAction(ACTION_COMPLETE);
        clickIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        PendingIntent clickPendingIntent = PendingIntent.getBroadcast(context, 0, clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        views.setPendingIntentTemplate(R.id.widget_list, clickPendingIntent);

        // Click for the Add button
        Intent addIntent = new Intent(context, MainMenu.class);
        addIntent.putExtra("open_add_reminder", true);
        PendingIntent addPendingIntent = PendingIntent.getActivity(context, 1, addIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_add_button, addPendingIntent);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_COMPLETE.equals(intent.getAction())) {
            String action = intent.getStringExtra("action");
            String reminderId = intent.getStringExtra("reminder_id");

            if ("complete".equals(action) && reminderId != null) {
                completeReminder(context, reminderId);
            } else if ("open".equals(action) && reminderId != null) {
                Intent detailIntent = new Intent(context, ReminderDetailActivity.class);
                detailIntent.putExtra("REMINDER_ID", reminderId);
                detailIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(detailIntent);
            }
        }
        super.onReceive(context, intent);
    }

    private void completeReminder(Context context, String reminderId) {
        List<Reminder> reminders = StorageHelper.loadTasks(context);
        boolean updated = false;
        for (Reminder r : reminders) {
            if (r.getId().equals(reminderId)) {
                if (Reminder.CATEGORY_EVENT.equals(r.getCategory())) {
                    // Los eventos no se pueden marcar como completados manualmente
                    break;
                }
                // En repetidos solo se completa la ocurrencia de hoy (o la actual si no es hoy)
                String occurrenceDate = com.pixelfox.agenda.utils.RecurringReminderHelper
                        .resolveOccurrenceDate(r, java.util.Calendar.getInstance());
                com.pixelfox.agenda.utils.RecurringReminderHelper.Result result =
                        com.pixelfox.agenda.utils.RecurringReminderHelper.markOccurrenceDone(reminders, reminderId, occurrenceDate);
                if (result != null) {
                    com.pixelfox.agenda.utils.RecurringReminderHelper.updateAlarms(new AlarmHelper(context), result);
                    updated = true;
                }
                break;
            }
        }
        if (updated) {
            StorageHelper.saveTasks(context, reminders);
            // Refresh all widgets of this type
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
            int[] appWidgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, RemindersWidgetProvider.class));
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list);
        }
    }

    public static void refresh(Context context) {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        int[] appWidgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, RemindersWidgetProvider.class));
        appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list);
    }
}
