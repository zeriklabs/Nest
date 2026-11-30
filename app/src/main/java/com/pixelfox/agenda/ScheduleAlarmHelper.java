package com.pixelfox.agenda;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.pixelfox.agenda.utils.DateUtils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ScheduleAlarmHelper {

    private static final String TAG = "ScheduleAlarmHelper";
    private final Context context;
    private final AlarmManager alarmManager;

    public ScheduleAlarmHelper(Context context) {
        this.context = context;
        this.alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    public void scheduleAllClassAlarms() {
        // Cancelar todo lo anterior primero para evitar notificaciones desincronizadas
        cancelAllClassAlarms();

        SharedPreferences prefs = context.getSharedPreferences(StorageHelper.PREFS_NAME, Context.MODE_PRIVATE);
        boolean isEnabled = prefs.getBoolean(SettingsActivity.CLASS_REMINDER_KEY, true);
        
        if (!isEnabled) {
            return;
        }

        List<ClassItem> classes = StorageHelper.loadClasses(context);
        int minutesBefore = prefs.getInt(SettingsActivity.CLASS_REMINDER_TIME_KEY, 15);

        for (ClassItem classItem : classes) {
            if (classItem.getSchedules() == null) continue;
            for (ClassItem.ScheduleSession session : classItem.getSchedules()) {
                scheduleSessionAlarm(classItem, session, minutesBefore);
            }
        }
    }

    public void scheduleSessionAlarm(ClassItem classItem, ClassItem.ScheduleSession session, int minutesBefore) {
        if (session == null || session.getId() == null) return;

        long now = System.currentTimeMillis();
        Calendar cal = Calendar.getInstance();
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", Locale.US);

        long targetTriggerTime = -1;
        String targetDateStr = null;
        String targetStartTime = null;

        // Escanear los próximos 21 días para encontrar la PRÓXIMA ocurrencia real (no descartada)
        for (int i = 0; i < 21; i++) {
            String dateStr = sdfDate.format(cal.getTime());
            String dayName = StorageHelper.getDayName(cal);

            // 1. Si la clase está descartada para esta fecha específica, saltar
            if (session.isDiscarded(dateStr)) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
                continue;
            }

            // 2. Verificar si es su día habitual o si tiene un cambio/shift asignado a esta fecha
            boolean isNormalDay = (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName));
            ClassItem.DateOverride ov = session.getOverrides() != null ? session.getOverrides().get(dateStr) : null;
            boolean hasShiftOnDate = (ov != null && ov.startTime != null);

            if (isNormalDay || hasShiftOnDate) {
                String effectiveStartTime = session.getStartTimeForDate(dateStr);
                int startMin = DateUtils.timeStringToMinutes(effectiveStartTime);

                if (startMin > 0) {
                    Calendar triggerCal = (Calendar) cal.clone();
                    triggerCal.set(Calendar.HOUR_OF_DAY, startMin / 60);
                    triggerCal.set(Calendar.MINUTE, startMin % 60);
                    triggerCal.set(Calendar.SECOND, 0);
                    triggerCal.set(Calendar.MILLISECOND, 0);

                    // Restar tiempo de antelación
                    triggerCal.add(Calendar.MINUTE, -minutesBefore);

                    if (triggerCal.getTimeInMillis() > now) {
                        targetTriggerTime = triggerCal.getTimeInMillis();
                        targetDateStr = dateStr;
                        targetStartTime = effectiveStartTime;
                        break; // Encontramos la próxima notificación válida
                    }
                }
            }

            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        if (targetTriggerTime <= 0 || targetDateStr == null) {
            return;
        }

        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(AlarmReceiver.ACTION_CLASS_REMINDER);
        intent.putExtra("CLASS_NAME", classItem.getSubject());
        intent.putExtra("CLASS_ID", classItem.getId());
        intent.putExtra("SESSION_ID", session.getId());
        intent.putExtra("CLASS_DATE", targetDateStr);
        intent.putExtra("CLASS_START_TIME", targetStartTime);
        intent.putExtra("MINUTES_BEFORE", minutesBefore);
        intent.putExtra("NOTIFICATION_ID", session.getId().hashCode());

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                session.getId().hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        if (alarmManager != null) {
            alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    targetTriggerTime,
                    pendingIntent
            );
            Log.d(TAG, "Scheduled exact alarm for " + classItem.getSubject() + " on " + targetDateStr + " (" + targetStartTime + ") at " + new Date(targetTriggerTime));
        }
    }

    public void cancelAllClassAlarms() {
        List<ClassItem> classes = StorageHelper.loadClasses(context);
        for (ClassItem classItem : classes) {
            if (classItem.getSchedules() == null) continue;
            for (ClassItem.ScheduleSession session : classItem.getSchedules()) {
                cancelSessionAlarm(session);
            }
        }
    }

    private void cancelSessionAlarm(ClassItem.ScheduleSession session) {
        if (session == null || session.getId() == null) return;
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(AlarmReceiver.ACTION_CLASS_REMINDER);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                session.getId().hashCode(),
                intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
        );
        if (pendingIntent != null && alarmManager != null) {
            alarmManager.cancel(pendingIntent);
            pendingIntent.cancel();
        }
    }
}
