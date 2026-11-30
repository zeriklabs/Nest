package com.pixelfox.agenda;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class CalendarSyncHelper {

    private static final String TAG = "CalendarSyncHelper";
    private static final String PREFS_NAME = "AgendaPrefs";
    private static final String GOOGLE_CALENDAR_SYNC_KEY = "google_calendar_sync";
    public static final String SELECTED_CALENDAR_ID_KEY = "selected_calendar_id";

    public static class CalendarInfo {
        public long id;
        public String name;
        public String accountName;
        public int color;

        public CalendarInfo(long id, String name, String accountName, int color) {
            this.id = id;
            this.name = name;
            this.accountName = accountName;
            this.color = color;
        }
    }

    public static long syncReminderToCalendar(Context context, Reminder reminder) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(GOOGLE_CALENDAR_SYNC_KEY, false)) {
            return -1;
        }

        if (reminder.isCompleted()) {
            deleteReminderFromCalendar(context, reminder);
            return -1;
        }

        try {
            ContentResolver cr = context.getContentResolver();
            ContentValues values = new ContentValues();

            long startMillis;
            long endMillis;

            if (reminder.isAllDay()) {
                startMillis = parseDateOnly(reminder.getDate());
                if (reminder.getEndDate() != null) {
                    // Para eventos de todo el día, DTEND es exclusivo (el día siguiente)
                    endMillis = parseDateOnly(reminder.getEndDate()) + (24 * 60 * 60 * 1000);
                } else {
                    endMillis = startMillis + (24 * 60 * 60 * 1000);
                }
                values.put(CalendarContract.Events.ALL_DAY, 1);
            } else {
                startMillis = parseDateTime(reminder.getDate(), reminder.getStartTime() != null ? reminder.getStartTime() : reminder.getTime());
                if (reminder.getEndTime() != null) {
                    endMillis = parseDateTime(reminder.getEndDate() != null ? reminder.getEndDate() : reminder.getDate(), reminder.getEndTime());
                } else {
                    endMillis = startMillis + (60 * 60 * 1000); // 1 hora por defecto
                }
                values.put(CalendarContract.Events.ALL_DAY, 0);
            }

            if (startMillis == -1) return -1;

            values.put(CalendarContract.Events.DTSTART, startMillis);
            values.put(CalendarContract.Events.DTEND, endMillis);
            values.put(CalendarContract.Events.TITLE, reminder.getTitle());
            values.put(CalendarContract.Events.DESCRIPTION, reminder.getDescription());
            values.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
            
            // Usar el calendario seleccionado o el predeterminado
            long calendarId = prefs.getLong(SELECTED_CALENDAR_ID_KEY, -1);
            if (calendarId == -1) {
                calendarId = getDefaultCalendarId(context);
            }
            
            if (calendarId == -1) return -1;
            
            values.put(CalendarContract.Events.CALENDAR_ID, calendarId);

            if (reminder.getGoogleCalendarEventId() != null) {
                Uri updateUri = Uri.withAppendedPath(CalendarContract.Events.CONTENT_URI, String.valueOf(reminder.getGoogleCalendarEventId()));
                int rows = cr.update(updateUri, values, null, null);
                if (rows > 0) return reminder.getGoogleCalendarEventId();
            }

            Uri uri = cr.insert(CalendarContract.Events.CONTENT_URI, values);
            if (uri != null) {
                return Long.parseLong(uri.getLastPathSegment());
            }
        } catch (SecurityException e) {
            Log.e(TAG, "No calendar permissions", e);
        } catch (Exception e) {
            Log.e(TAG, "Error syncing reminder", e);
        }
        return -1;
    }

    public static void deleteReminderFromCalendar(Context context, Reminder reminder) {
        if (reminder.getGoogleCalendarEventId() == null) return;
        try {
            ContentResolver cr = context.getContentResolver();
            Uri deleteUri = Uri.withAppendedPath(CalendarContract.Events.CONTENT_URI, String.valueOf(reminder.getGoogleCalendarEventId()));
            cr.delete(deleteUri, null, null);
        } catch (Exception e) {
            Log.e(TAG, "Error deleting event", e);
        }
    }

    private static long getDefaultCalendarId(Context context) {
        String[] projection = new String[]{CalendarContract.Calendars._ID};
        try (Cursor cursor = context.getContentResolver().query(
                CalendarContract.Calendars.CONTENT_URI, projection,
                CalendarContract.Calendars.VISIBLE + " = 1", null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        } catch (SecurityException ignored) {}
        return -1;
    }

    public static List<CalendarInfo> getAvailableCalendars(Context context) {
        List<CalendarInfo> calendars = new ArrayList<>();
        String[] projection = new String[]{
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.CALENDAR_COLOR
        };

        try (Cursor cursor = context.getContentResolver().query(
                CalendarContract.Calendars.CONTENT_URI, projection,
                CalendarContract.Calendars.VISIBLE + " = 1", null, null)) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    long id = cursor.getLong(0);
                    String name = cursor.getString(1);
                    String account = cursor.getString(2);
                    int color = cursor.getInt(3);
                    calendars.add(new CalendarInfo(id, name, account, color));
                }
            }
        } catch (SecurityException ignored) {}
        return calendars;
    }

    public static String getCalendarName(Context context, long calendarId) {
        String[] projection = new String[]{CalendarContract.Calendars.CALENDAR_DISPLAY_NAME};
        try (Cursor cursor = context.getContentResolver().query(
                CalendarContract.Calendars.CONTENT_URI, projection,
                CalendarContract.Calendars._ID + " = ?", new String[]{String.valueOf(calendarId)}, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (SecurityException ignored) {}
        return null;
    }

    private static long parseDateTime(String dateStr, String timeStr) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
            String fullStr = dateStr + " " + (timeStr != null && !timeStr.isEmpty() ? timeStr : "08:00");
            Date date = sdf.parse(fullStr);
            return date != null ? date.getTime() : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static long parseDateOnly(String dateStr) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date date = sdf.parse(dateStr);
            return date != null ? date.getTime() : -1;
        } catch (Exception e) {
            return -1;
        }
    }
}
