package com.pixelfox.agenda;

import android.content.Context;
import java.util.Calendar;
import java.util.Locale;
import java.util.Random;

import com.pixelfox.agenda.utils.LocaleHelper;

public class GreetingManager {

    public static String getRandomGreeting(Context context, String userName, int taskCount, boolean hasExam, boolean examJustFinished) {
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        Locale appLocale = LocaleHelper.getAppLocale(context);
        
        String[] greetings;
        Random random = new Random();

        // Prioridad 0: Examen recién terminado (Recompensa inmediata)
        if (examJustFinished) {
            greetings = context.getResources().getStringArray(R.array.post_exam_greetings);
            String formatString = greetings[random.nextInt(greetings.length)];
            return formatGreeting(formatString, userName, appLocale);
        }

        // Prioridad 1: Exámenes pendientes (Solo si es mañana o tarde y hay examen hoy)
        if (hasExam && hour >= 5 && hour < 19) {
            greetings = context.getResources().getStringArray(R.array.exam_greetings);
            String formatString = greetings[random.nextInt(greetings.length)];
            return formatGreeting(formatString, userName, appLocale);
        }

        // Prioridad 2: Contexto de tareas (solo si es mañana o tarde)
        if (hour >= 5 && hour < 19) {
            if (taskCount == 0) {
                greetings = context.getResources().getStringArray(R.array.no_tasks_greetings);
                if (random.nextInt(3) == 0) { // 33% de probabilidad de mostrar mensaje de "sin tareas"
                    String formatString = greetings[random.nextInt(greetings.length)];
                    return formatGreeting(formatString, userName, appLocale);
                }
            } else if (taskCount >= 5) {
                greetings = context.getResources().getStringArray(R.array.busy_day_greetings);
                if (random.nextInt(3) == 0) { // 33% de probabilidad de mostrar mensaje de "día movido"
                    String formatString = greetings[random.nextInt(greetings.length)];
                    return formatGreeting(formatString, userName, appLocale);
                }
            }
        }

        // Prioridad 3: Saludos por franja horaria
        if (hour >= 5 && hour < 12) {
            greetings = context.getResources().getStringArray(R.array.morning_greetings);
        } else if (hour >= 12 && hour < 19) {
            greetings = context.getResources().getStringArray(R.array.afternoon_greetings);
        } else {
            greetings = context.getResources().getStringArray(R.array.evening_greetings);
        }

        String formatString = greetings[random.nextInt(greetings.length)];
        return formatGreeting(formatString, userName, appLocale);
    }

    private static String formatGreeting(String formatString, String userName, Locale locale) {
        // Manejar tanto strings con formato (%1$s o %s) como sin él
        if (formatString.contains("%1$s") || formatString.contains("%s")) {
            return String.format(locale, formatString, userName);
        } else {
            return formatString;
        }
    }

    public static String getRandomGreeting(Context context, String userName, int taskCount, boolean hasExam) {
        return getRandomGreeting(context, userName, taskCount, hasExam, false);
    }

    public static String getRandomGreeting(Context context, String userName, int taskCount) {
        return getRandomGreeting(context, userName, taskCount, false, false);
    }

    public static String getWidgetQuote(Context context, int taskCount, boolean hasExam) {
        String[] quotes;
        Random random = new Random();

        if (hasExam) {
            quotes = context.getResources().getStringArray(R.array.widget_exam_quotes);
        } else if (taskCount >= 5) {
            quotes = context.getResources().getStringArray(R.array.widget_busy_quotes);
        } else if (taskCount == 0) {
            quotes = context.getResources().getStringArray(R.array.widget_no_tasks_quotes);
        } else {
            quotes = context.getResources().getStringArray(R.array.widget_motivational_quotes);
        }

        return quotes[random.nextInt(quotes.length)];
    }
}
