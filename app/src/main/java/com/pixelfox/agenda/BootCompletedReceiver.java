package com.pixelfox.agenda;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.List;

public class BootCompletedReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            AlarmHelper alarmHelper = new AlarmHelper(context);
            List<Reminder> reminders = StorageHelper.loadTasks(context);

            for (Reminder reminder : reminders) {
                if (!reminder.isDone()) { // Solo reprogramar alarmas para tareas no completadas
                    alarmHelper.setAlarm(reminder);
                }
            }

            // También reprogramar alarmas de clases
            new ScheduleAlarmHelper(context).scheduleAllClassAlarms();
        }
    }
}
