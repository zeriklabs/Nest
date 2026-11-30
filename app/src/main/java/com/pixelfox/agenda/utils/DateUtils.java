package com.pixelfox.agenda.utils;

import com.pixelfox.agenda.Reminder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class DateUtils {

    public static final ThreadLocal<SimpleDateFormat> sdfStd = ThreadLocal.withInitial(() -> new SimpleDateFormat("dd/MM/yyyy", Locale.US));
    private static final ThreadLocal<SimpleDateFormat> sdfISO = ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd", Locale.US));
    private static final ThreadLocal<SimpleDateFormat> sdfFullStd = ThreadLocal.withInitial(() -> new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US));
    private static final ThreadLocal<SimpleDateFormat> sdfFullISO = ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US));

    public static Date parseFlexibleDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) return null;
        try {
            return sdfStd.get().parse(dateStr);
        } catch (ParseException e) {
            try {
                return sdfISO.get().parse(dateStr);
            } catch (ParseException e2) {
                return null;
            }
        }
    }

    public static Date parseFullDateTime(String dateStr, String timeStr) {
        if (dateStr == null || dateStr.isEmpty()) return null;
        String fullStr = dateStr + " " + (timeStr != null && !timeStr.isEmpty() ? timeStr : "00:00");
        try {
            return sdfFullStd.get().parse(fullStr);
        } catch (ParseException e) {
            try {
                return sdfFullISO.get().parse(fullStr);
            } catch (ParseException e2) {
                return null;
            }
        }
    }

    public static boolean isReminderOnDay(Reminder r, Calendar day) {
        String dayStr = sdfStd.get().format(day.getTime());
        
        // Normalize day to midnight for range comparisons
        Calendar dayMidnight = (Calendar) day.clone();
        dayMidnight.set(Calendar.HOUR_OF_DAY, 0);
        dayMidnight.set(Calendar.MINUTE, 0);
        dayMidnight.set(Calendar.SECOND, 0);
        dayMidnight.set(Calendar.MILLISECOND, 0);

        // Case 1: Exact start date match
        if (dayStr.equals(r.getDate())) return true;

        // Case 2: Multi-day range (using endDate)
        if (r.getEndDate() != null && !r.getEndDate().isEmpty()) {
            try {
                Date start = parseFlexibleDate(r.getDate());
                Date end = parseFlexibleDate(r.getEndDate());
                Date current = dayMidnight.getTime();
                
                if (start != null && end != null) {
                    Calendar startCal = Calendar.getInstance();
                    startCal.setTime(start);
                    startCal.set(Calendar.HOUR_OF_DAY, 0);
                    startCal.set(Calendar.MINUTE, 0);
                    startCal.set(Calendar.SECOND, 0);
                    startCal.set(Calendar.MILLISECOND, 0);
                    
                    Calendar endCal = Calendar.getInstance();
                    endCal.setTime(end);
                    endCal.set(Calendar.HOUR_OF_DAY, 0);
                    endCal.set(Calendar.MINUTE, 0);
                    endCal.set(Calendar.SECOND, 0);
                    endCal.set(Calendar.MILLISECOND, 0);

                    if (!current.before(startCal.getTime()) && !current.after(endCal.getTime())) {
                        return true;
                    }
                }
            } catch (Exception ignored) {}
        }

        // If it's done or doesn't repeat, we are done checking repetition
        if (r.isDone() || r.getRepetition() == null || r.getRepetition().equals("Nunca") || r.getRepetition().isEmpty()) {
            return false;
        }

        // Case 3: Recurring reminders
        try {
            Date reminderStartDate = parseFlexibleDate(r.getDate());
            if (reminderStartDate == null) return false;
            
            Calendar startCal = Calendar.getInstance();
            startCal.setTime(reminderStartDate);
            startCal.set(Calendar.HOUR_OF_DAY, 0);
            startCal.set(Calendar.MINUTE, 0);
            startCal.set(Calendar.SECOND, 0);
            startCal.set(Calendar.MILLISECOND, 0);

            if (dayMidnight.before(startCal)) return false;

            if (r.getRepetitionEndDate() != null && !r.getRepetitionEndDate().isEmpty()) {
                Date endDate = parseFlexibleDate(r.getRepetitionEndDate());
                if (endDate != null) {
                    Calendar endRepCal = Calendar.getInstance();
                    endRepCal.setTime(endDate);
                    endRepCal.set(Calendar.HOUR_OF_DAY, 0);
                    endRepCal.set(Calendar.MINUTE, 0);
                    endRepCal.set(Calendar.SECOND, 0);
                    endRepCal.set(Calendar.MILLISECOND, 0);
                    if (dayMidnight.after(endRepCal)) return false;
                }
            }

            boolean matchesPattern = false;
            int occurrencesBetween = 0;

            switch (r.getRepetition()) {
                case "Diariamente":
                    long diffInMs = dayMidnight.getTimeInMillis() - startCal.getTimeInMillis();
                    occurrencesBetween = (int) TimeUnit.MILLISECONDS.toDays(diffInMs);
                    matchesPattern = true;
                    break;
                case "Semanalmente":
                    if (r.getDaysOfWeek() != null && !r.getDaysOfWeek().isEmpty()) {
                        matchesPattern = r.getDaysOfWeek().contains(dayMidnight.get(Calendar.DAY_OF_WEEK));
                    } else {
                        matchesPattern = startCal.get(Calendar.DAY_OF_WEEK) == dayMidnight.get(Calendar.DAY_OF_WEEK);
                    }
                    if (matchesPattern) {
                        long diffInMsWeek = dayMidnight.getTimeInMillis() - startCal.getTimeInMillis();
                        occurrencesBetween = (int) (diffInMsWeek / (7L * 24 * 60 * 60 * 1000));
                    }
                    break;
                case "Mensualmente":
                    matchesPattern = startCal.get(Calendar.DAY_OF_MONTH) == dayMidnight.get(Calendar.DAY_OF_MONTH);
                    if (matchesPattern) {
                        int diffYear = dayMidnight.get(Calendar.YEAR) - startCal.get(Calendar.YEAR);
                        occurrencesBetween = (dayMidnight.get(Calendar.MONTH) - startCal.get(Calendar.MONTH)) + (diffYear * 12);
                    }
                    break;
                case "Anualmente":
                    matchesPattern = startCal.get(Calendar.DAY_OF_MONTH) == dayMidnight.get(Calendar.DAY_OF_MONTH) &&
                                     startCal.get(Calendar.MONTH) == dayMidnight.get(Calendar.MONTH);
                    if (matchesPattern) {
                        occurrencesBetween = dayMidnight.get(Calendar.YEAR) - startCal.get(Calendar.YEAR);
                    }
                    break;
            }

            if (matchesPattern) {
                if (r.getRepetitionCount() > 0) return occurrencesBetween <= r.getRepetitionCount();
                return r.getRepetitionCount() == -1 || occurrencesBetween == 0;
            }
        } catch (Exception ignored) {}

        return false;
    }

    /**
     * Verifica si un evento ya ha terminado basado en la fecha y hora actual.
     */
    public static boolean isEventPast(Reminder r) {
        if (r == null || !Reminder.CATEGORY_EVENT.equals(r.getCategory())) return false;
        
        Date now = new Date();
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);

        String dateToCheck = (r.getEndDate() != null && !r.getEndDate().isEmpty()) ? r.getEndDate() : r.getDate();
        if (r.isAllDay()) {
            Date eventEndDate = parseFlexibleDate(dateToCheck);
            return eventEndDate != null && eventEndDate.before(today.getTime());
        } else {
            String time = (r.getEndTime() != null && !r.getEndTime().isEmpty()) ? r.getEndTime() : (r.getTime() != null ? r.getTime() : "23:59");
            Date fullEndDate = parseFullDateTime(dateToCheck, time);
            return fullEndDate != null && fullEndDate.before(now);
        }
    }

    public static int timeStringToMinutes(String time) {
        if (time == null || time.isEmpty()) return 0;
        String[] parts = time.split(":");
        if (parts.length < 2) return 0;
        try {
            int hours = Integer.parseInt(parts[0].trim());
            int minutes = Integer.parseInt(parts[1].trim().replaceAll("[^0-9]", ""));
            return (hours * 60) + minutes;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String minutesToTimeString(int minutes) {
        int h = minutes / 60;
        int m = minutes % 60;
        return String.format(Locale.US, "%02d:%02d", h, m);
    }
}
