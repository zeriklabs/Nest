package com.pixelfox.agenda;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;

import android.util.Log;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class AlarmReceiver extends BroadcastReceiver {

    public static final String ACTION_MARK_AS_DONE = "com.com.pixelfox.agenda.ACTION_MARK_AS_DONE";
    public static final String ACTION_CLASS_REMINDER = "com.pixelfox.agenda.ACTION_CLASS_REMINDER";
    public static final String ACTION_DISCARD_CLASS = "com.pixelfox.agenda.ACTION_DISCARD_CLASS";
    public static final String EXTRA_REMINDER_ID = "EXTRA_REMINDER_ID";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_CLASS_REMINDER.equals(intent.getAction())) {
            showClassNotification(context, intent);
            return;
        }

        if (ACTION_DISCARD_CLASS.equals(intent.getAction())) {
            String sessionId = intent.getStringExtra("SESSION_ID");
            String classDate = intent.getStringExtra("CLASS_DATE");
            String className = intent.getStringExtra("CLASS_NAME");
            int notificationId = intent.getIntExtra("NOTIFICATION_ID", 0);

            if (sessionId != null && classDate != null) {
                StorageHelper.discardClassForDate(context, sessionId, classDate);
                if (className != null && !className.isEmpty()) {
                    Toast.makeText(context, context.getString(R.string.msg_class_discarded_format, className), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(context, R.string.msg_class_discarded_today, Toast.LENGTH_SHORT).show();
                }
            }

            NotificationManagerCompat notificationManager = NotificationManagerCompat.from(context);
            notificationManager.cancel(notificationId);
            return;
        }
        
        if (ACTION_MARK_AS_DONE.equals(intent.getAction())) {
            String reminderId = intent.getStringExtra(EXTRA_REMINDER_ID);
            int notificationId = intent.getIntExtra("NOTIFICATION_ID", 0);
            
            if (reminderId != null) {
                markTaskAsDone(context, reminderId);
            }
            
            NotificationManagerCompat notificationManager = NotificationManagerCompat.from(context);
            notificationManager.cancel(notificationId);
            return;
        }

        String reminderTitle = intent.getStringExtra("REMINDER_TITLE");
        String reminderId = intent.getStringExtra(EXTRA_REMINDER_ID);
        int notificationId = intent.getIntExtra("NOTIFICATION_ID", 0);
        boolean isUrgent = intent.getBooleanExtra("IS_URGENT", false);

        // Buscar el recordatorio completo para pasarlo al detalle
        List<Reminder> reminders = StorageHelper.loadTasks(context);
        Reminder targetReminder = null;
        for (Reminder r : reminders) {
            if (r.getId() != null && r.getId().equals(reminderId)) {
                targetReminder = r;
                break;
            }
        }

        if (targetReminder != null && targetReminder.isUrgent()) {
            isUrgent = true;
        }

        NotificationHelper notificationHelper = new NotificationHelper(context);
        NotificationCompat.Builder nb;

        if (isUrgent) {
            nb = notificationHelper.getUrgentChannelNotification("Recordatorio Urgente", reminderTitle);
            nb.setCategory(NotificationCompat.CATEGORY_ALARM);
            nb.setPriority(NotificationCompat.PRIORITY_MAX); // Forzar que aparezca de inmediato como Head-Up Notification
            
            // Usar Full Screen Intent solo si el sistema/usuario concede el permiso (Android 14+)
            if (targetReminder != null && NotificationHelper.canUseFullScreenIntent(context)) {
                Intent fullScreenIntent = new Intent(context, UrgentAlarmActivity.class);
                fullScreenIntent.putExtra("EXTRA_REMINDER", targetReminder);
                fullScreenIntent.putExtra("NOTIFICATION_ID", notificationId);
                
                // Limpiar pila de intents para garantizar apertura
                fullScreenIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                
                PendingIntent fullScreenPendingIntent = PendingIntent.getActivity(
                        context,
                        notificationId + 2,
                        fullScreenIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                nb.setFullScreenIntent(fullScreenPendingIntent, true);
            }
        } else {
            nb = notificationHelper.getChannelNotification("Recordatorio de Tarea", reminderTitle);
        }

        if (targetReminder != null) {
            // Intent para abrir el detalle al presionar la notificación
            Intent detailIntent = new Intent(context, ReminderDetailActivity.class);
            detailIntent.putExtra(ReminderDetailActivity.EXTRA_REMINDER, targetReminder);
            detailIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            
            PendingIntent contentIntent = PendingIntent.getActivity(
                    context,
                    notificationId,
                    detailIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            nb.setContentIntent(contentIntent);
        }

        // Intent para la acción de "Marcar como completado"
        Intent doneIntent = new Intent(context, AlarmReceiver.class);
        doneIntent.setAction(ACTION_MARK_AS_DONE);
        doneIntent.putExtra(EXTRA_REMINDER_ID, reminderId);
        doneIntent.putExtra("NOTIFICATION_ID", notificationId);
        
        PendingIntent donePendingIntent = PendingIntent.getBroadcast(
                context, 
                notificationId + 1, 
                doneIntent, 
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        nb.addAction(android.R.drawable.ic_menu_save, context.getString(R.string.status_completed), donePendingIntent);

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat notificationManager = NotificationManagerCompat.from(context);
            notificationManager.notify(notificationId, nb.build());
        }
    }

    private void showClassNotification(Context context, Intent intent) {
        String className = intent.getStringExtra("CLASS_NAME");
        String classId = intent.getStringExtra("CLASS_ID");
        String sessionId = intent.getStringExtra("SESSION_ID");
        String classDate = intent.getStringExtra("CLASS_DATE");
        String classStartTime = intent.getStringExtra("CLASS_START_TIME");
        int minutesBefore = intent.getIntExtra("MINUTES_BEFORE", 15);
        int notificationId = intent.getIntExtra("NOTIFICATION_ID", 999);

        // Reprogramar la siguiente alarma para las semanas/días futuros
        rescheduleClassAlarm(context, classId, sessionId, minutesBefore);

        if (classDate == null || classDate.isEmpty()) {
            Calendar classDateCal = Calendar.getInstance();
            classDateCal.add(Calendar.MINUTE, minutesBefore);
            classDate = new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(classDateCal.getTime());
        }

        // Verificar si la clase/sesión fue descartada para esa fecha específica
        if (classId != null && sessionId != null) {
            List<ClassItem> classes = StorageHelper.loadClasses(context);
            ClassItem.ScheduleSession targetSession = null;

            for (ClassItem classItem : classes) {
                if (classId.equals(classItem.getId())) {
                    if (classItem.getSchedules() == null) continue;
                    for (ClassItem.ScheduleSession session : classItem.getSchedules()) {
                        if (sessionId.equals(session.getId())) {
                            targetSession = session;
                            break;
                        }
                    }
                }
            }

            if (targetSession != null) {
                if (targetSession.isDiscarded(classDate)) {
                    Log.d("AlarmReceiver", "La clase " + className + " fue descartada para " + classDate + ". Omitiendo notificación.");
                    return;
                }
                if (classStartTime == null) {
                    classStartTime = targetSession.getStartTimeForDate(classDate);
                }
            }
        }

        NotificationHelper notificationHelper = new NotificationHelper(context);
        String title = context.getString(R.string.notification_upcoming_class);
        String timeDisplay = (classStartTime != null && !classStartTime.isEmpty()) ? " (" + classStartTime + ")" : "";
        String message = context.getString(R.string.class_starts_in_format, className, minutesBefore) + timeDisplay;

        NotificationCompat.Builder nb = notificationHelper.getScheduleNotification(title, message);
        
        Intent scheduleIntent = new Intent(context, MainMenu.class);
        scheduleIntent.putExtra("shortcut_action", "open_schedule");
        scheduleIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                notificationId,
                scheduleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        nb.setContentIntent(contentIntent);

        if (sessionId != null) {
            Intent discardIntent = new Intent(context, AlarmReceiver.class);
            discardIntent.setAction(ACTION_DISCARD_CLASS);
            discardIntent.putExtra("CLASS_ID", classId);
            discardIntent.putExtra("SESSION_ID", sessionId);
            discardIntent.putExtra("CLASS_DATE", classDate);
            discardIntent.putExtra("CLASS_NAME", className);
            discardIntent.putExtra("NOTIFICATION_ID", notificationId);

            PendingIntent discardPendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId + 1,
                    discardIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            nb.addAction(
                    R.drawable.ic_close,
                    context.getString(R.string.action_discard_class),
                    discardPendingIntent
            );
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat notificationManager = NotificationManagerCompat.from(context);
            notificationManager.notify(notificationId, nb.build());
        }
    }

    private void markTaskAsDone(Context context, String reminderId) {
        List<Reminder> taskList = StorageHelper.loadTasks(context);
        // La alarma corresponde a la ocurrencia actual: en repetidos solo se completa esa
        com.pixelfox.agenda.utils.RecurringReminderHelper.Result result =
                com.pixelfox.agenda.utils.RecurringReminderHelper.markOccurrenceDone(taskList, reminderId, null);
        if (result != null) {
            com.pixelfox.agenda.utils.RecurringReminderHelper.updateAlarms(new AlarmHelper(context), result);
            StorageHelper.saveTasks(context, taskList);
        }
    }

    private void rescheduleClassAlarm(Context context, String classId, String sessionId, int minutesBefore) {
        if (classId == null || sessionId == null) return;
        List<ClassItem> classes = StorageHelper.loadClasses(context);
        for (ClassItem classItem : classes) {
            if (classId.equals(classItem.getId())) {
                for (ClassItem.ScheduleSession session : classItem.getSchedules()) {
                    if (sessionId.equals(session.getId())) {
                        // This will calculate the next week's occurrence automatically
                        new ScheduleAlarmHelper(context).scheduleSessionAlarm(classItem, session, minutesBefore);
                        return;
                    }
                }
            }
        }
    }
}
