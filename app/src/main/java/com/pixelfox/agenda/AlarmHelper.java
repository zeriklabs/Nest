package com.pixelfox.agenda;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class AlarmHelper {

    private Context context;
    private AlarmManager alarmManager;

    public AlarmHelper(Context context) {
        this.context = context;
        this.alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    public void setAlarms(Reminder reminder) {
        // Primero cancelamos cualquier alarma previa de este recordatorio
        cancelAlarm(reminder);

        // Alarma principal (a la hora del evento)
        setSingleAlarm(reminder, 0, "MAIN");

        // Alarmas secundarias (del sistema de alerta temprana)
        if (reminder.getAlerts() != null) {
            for (int minutesBefore : reminder.getAlerts()) {
                if (minutesBefore > 0) {
                    setSingleAlarm(reminder, minutesBefore, "ALERT_" + minutesBefore);
                }
            }
        }
    }

    private void setSingleAlarm(Reminder reminder, int minutesBefore, String tag) {
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.putExtra("REMINDER_TITLE", reminder.getTitle());
        intent.putExtra("NOTIFICATION_ID", (reminder.getId() + tag).hashCode());
        intent.putExtra(AlarmReceiver.EXTRA_REMINDER_ID, reminder.getId());
        intent.putExtra("IS_URGENT", reminder.isUrgent());
        
        String prefix = minutesBefore == 0 ? "" : "Recordatorio: ";
        intent.putExtra("REMINDER_MSG", prefix + reminder.getTitle());

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, 
                (reminder.getId() + tag).hashCode(), 
                intent, 
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        try {
            String time = reminder.getTime();
            if (time == null || time.equals("null") || time.isEmpty()) {
                // Si no hay hora, no podemos programar una alarma exacta con recordatorio previo
                return;
            }

            String dateTimeString = reminder.getDate() + " " + time;
            // Cambiado a HH:mm para soportar formato de 24 horas que se guarda en la app
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
            
            Date parsedDate = sdf.parse(dateTimeString);
            if (parsedDate == null) return;

            Calendar calendar = Calendar.getInstance();
            calendar.setTime(parsedDate);
            calendar.add(Calendar.MINUTE, -minutesBefore);
            calendar.set(Calendar.SECOND, 0);

            long triggerTime = calendar.getTimeInMillis();

            // Damos un margen de gracia de 60 segundos (1 minuto) hacia atrás
            // para garantizar que si creamos una alarma para el minuto actual, suene inmediatamente.
            long currentTime = System.currentTimeMillis();
            if (triggerTime > (currentTime - 60000) && alarmManager != null) {
                
                // Si ya se nos pasó la hora exacta (por estar en el mismo minuto pero segundos después),
                // programamos el trigger para AHORA MISMO.
                if (triggerTime < currentTime) {
                    triggerTime = currentTime + 1000; // En un segundo
                }

                if (reminder.isUrgent()) {
                    Intent appIntent = new Intent(context, MainMenu.class);
                    PendingIntent showIntent = PendingIntent.getActivity(context, (reminder.getId() + "show").hashCode(), appIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager.AlarmClockInfo info = new AlarmManager.AlarmClockInfo(triggerTime, showIntent);
                    alarmManager.setAlarmClock(info, pendingIntent);
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent);
                }
            }

        } catch (ParseException e) {
            Log.e("AlarmHelper", "Error parsing date/time: " + reminder.getTitle(), e);
        }
    }

    public void cancelAlarm(Reminder reminder) {
        // Cancelamos la principal
        cancelSingleAlarm(reminder, "MAIN");
        
        // Cancelamos posibles alertas secundarias (limpieza general de IDs basados en el ID del recordatorio)
        // Nota: En una implementación real, podrías querer guardar qué alertas específicas se programaron,
        // pero por simplicidad cancelamos las comunes y las que estén en la lista actual.
        if (reminder.getAlerts() != null) {
            for (int minutesBefore : reminder.getAlerts()) {
                cancelSingleAlarm(reminder, "ALERT_" + minutesBefore);
            }
        }
    }

    private void cancelSingleAlarm(Reminder reminder, String tag) {
        Intent intent = new Intent(context, AlarmReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, 
                (reminder.getId() + tag).hashCode(), 
                intent, 
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }
    }

    // Mantener compatibilidad con llamadas antiguas si las hay
    public void setAlarm(Reminder reminder) {
        setAlarms(reminder);
    }
}
