package com.pixelfox.agenda;

import com.pixelfox.agenda.utils.DateUtils;
import com.pixelfox.agenda.utils.RecurringReminderHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class CalendarPrecalculator {

    private static final int TOTAL_CELLS = 42;
    private static final int DAYS_PER_WEEK = 7;
    private static final int MAX_VISIBLE_EVENT_LANES = 2;

    static class ParsedMultiDay {
        final Reminder reminder;
        final long startMidnight;
        final long endMidnight;
        final int totalDurationDays;

        ParsedMultiDay(Reminder r) {
            this.reminder = r;
            Date sDate = DateUtils.parseFlexibleDate(r.getDate());
            Date eDate = DateUtils.parseFlexibleDate(r.getEndDate());
            long s = sDate != null ? toMidnightMillis(sDate) : -1;
            long e = eDate != null ? toMidnightMillis(eDate) : s;
            if (s != -1 && e != -1 && e < s) {
                e = s;
            }
            this.startMidnight = s;
            this.endMidnight = e;
            this.totalDurationDays = (s != -1 && e != -1) ? daysBetween(s, e) + 1 : 1;
        }

        boolean contains(long dayMidnight) {
            return startMidnight != -1 && endMidnight != -1
                    && dayMidnight >= startMidnight && dayMidnight <= endMidnight;
        }

        boolean overlaps(long weekStartMidnight, long weekEndMidnight) {
            return startMidnight != -1 && endMidnight != -1
                    && startMidnight <= weekEndMidnight && endMidnight >= weekStartMidnight;
        }
    }

    private static class WeekSegment {
        final Reminder reminder;
        final int startCol;
        final int endCol;
        final boolean continuesLeft;
        final boolean continuesRight;
        final boolean multiDay;
        final boolean allDay;
        final boolean pastOrDone;
        final boolean urgent;
        final long globalStartMillis;
        final int totalDurationDays;

        WeekSegment(
                Reminder reminder,
                int startCol,
                int endCol,
                boolean continuesLeft,
                boolean continuesRight,
                boolean multiDay,
                boolean allDay,
                boolean pastOrDone,
                boolean urgent,
                long globalStartMillis,
                int totalDurationDays
        ) {
            this.reminder = reminder;
            this.startCol = startCol;
            this.endCol = endCol;
            this.continuesLeft = continuesLeft;
            this.continuesRight = continuesRight;
            this.multiDay = multiDay;
            this.allDay = allDay;
            this.pastOrDone = pastOrDone;
            this.urgent = urgent;
            this.globalStartMillis = globalStartMillis;
            this.totalDurationDays = totalDurationDays;
        }
    }

    public static List<CalendarDay> generateDaysForMonth(Calendar monthCalendar, List<Reminder> allReminders) {
        // 1. Construir las 42 fechas del mes (6 filas x 7 columnas) normalizadas a medianoche
        Calendar[] cellCals = new Calendar[TOTAL_CELLS];
        long[] cellMidnights = new long[TOTAL_CELLS];
        String[] cellDateStrs = new String[TOTAL_CELLS];
        boolean[] cellInMonth = new boolean[TOTAL_CELLS];

        Calendar firstOfMonth = (Calendar) monthCalendar.clone();
        firstOfMonth.set(Calendar.DAY_OF_MONTH, 1);
        normalizeToMidnight(firstOfMonth);

        int firstDayOfWeek = firstOfMonth.get(Calendar.DAY_OF_WEEK);
        int leadingEmptyDays = firstDayOfWeek - 1;

        Calendar cursor = (Calendar) firstOfMonth.clone();
        cursor.add(Calendar.DAY_OF_YEAR, -leadingEmptyDays);

        int targetMonth = firstOfMonth.get(Calendar.MONTH);
        int targetYear = firstOfMonth.get(Calendar.YEAR);

        for (int i = 0; i < TOTAL_CELLS; i++) {
            Calendar dayCal = (Calendar) cursor.clone();
            cellCals[i] = dayCal;
            cellMidnights[i] = dayCal.getTimeInMillis();
            cellDateStrs[i] = Objects.requireNonNull(DateUtils.sdfStd.get()).format(dayCal.getTime());
            cellInMonth[i] = (dayCal.get(Calendar.MONTH) == targetMonth
                    && dayCal.get(Calendar.YEAR) == targetYear);
            cursor.add(Calendar.DAY_OF_YEAR, 1);
        }

        // 2. Clasificar recordatorios por tipo
        Map<String, List<Reminder>> singleDayMap = new HashMap<>();
        List<ParsedMultiDay> parsedMultiDayEvents = new ArrayList<>();
        List<Reminder> recurringList = new ArrayList<>();
        Set<String> completedOccurrences = RecurringReminderHelper.buildCompletedOccurrenceKeys(allReminders);

        if (allReminders != null) {
            for (Reminder r : allReminders) {
                boolean isRecurring = RecurringReminderHelper.isRecurring(r);
                boolean isMultiDay = isMultiDayReminder(r);

                if (isRecurring) {
                    recurringList.add(r);
                } else if (isMultiDay) {
                    parsedMultiDayEvents.add(new ParsedMultiDay(r));
                } else {
                    String date = RecurringReminderHelper.normalizeDate(r.getDate());
                    if (date != null) {
                        singleDayMap.computeIfAbsent(date, k -> new ArrayList<>()).add(r);
                    }
                }
            }
        }

        // 3. Asignar carriles de barras de eventos semana por semana (soporta hasta 2 carriles + desborde)
        @SuppressWarnings("unchecked")
        List<CalendarDay.EventBar>[] startingBarsByDay = new List[TOTAL_CELLS];
        int[] overflowEventsByDay = new int[TOTAL_CELLS];
        boolean[] hasAnyEventByDay = new boolean[TOTAL_CELLS];
        for (int i = 0; i < TOTAL_CELLS; i++) {
            startingBarsByDay[i] = new ArrayList<>();
        }

        long todayMidnight = toMidnightMillis(new Date());
        Date now = new Date();

        for (int week = 0; week < 6; week++) {
            int weekBase = week * DAYS_PER_WEEK;
            long weekStartMs = cellMidnights[weekBase];
            long weekEndMs = cellMidnights[weekBase + DAYS_PER_WEEK - 1];

            List<WeekSegment> segments = new ArrayList<>();

            // 3a. Multi-día no recurrentes que cruzan esta semana
            for (ParsedMultiDay p : parsedMultiDayEvents) {
                if (!isBannerItem(p.reminder) || !p.overlaps(weekStartMs, weekEndMs)) continue;

                int startCol = Math.max(0, daysBetween(weekStartMs, p.startMidnight));
                int endCol = Math.min(DAYS_PER_WEEK - 1, daysBetween(weekStartMs, p.endMidnight));
                if (startCol > endCol) continue;

                boolean continuesLeft = p.startMidnight < weekStartMs;
                boolean continuesRight = p.endMidnight > weekEndMs;
                boolean pastOrDone = p.reminder.isDone() || DateUtils.isEventPast(p.reminder);

                segments.add(new WeekSegment(
                        p.reminder,
                        startCol,
                        endCol,
                        continuesLeft,
                        continuesRight,
                        true,
                        p.reminder.isAllDay(),
                        pastOrDone,
                        p.reminder.isUrgent(),
                        p.startMidnight,
                        p.totalDurationDays
                ));
            }

            // 3b. Eventos de un solo día (todo el día o con hora) y eventos recurrentes en cada columna
            for (int col = 0; col < DAYS_PER_WEEK; col++) {
                int idx = weekBase + col;
                String dayStr = cellDateStrs[idx];
                Calendar dayCal = cellCals[idx];
                long dayMs = cellMidnights[idx];

                List<Reminder> singles = singleDayMap.get(dayStr);
                if (singles != null) {
                    for (Reminder r : singles) {
                        if (!isBannerItem(r)) continue;
                        boolean pastOrDone = r.isDone() || DateUtils.isEventPast(r);
                        segments.add(new WeekSegment(
                                r,
                                col,
                                col,
                                false,
                                false,
                                false,
                                r.isAllDay(),
                                pastOrDone,
                                r.isUrgent(),
                                dayMs,
                                1
                        ));
                    }
                }

                for (Reminder r : recurringList) {
                    if (!isBannerItem(r)) continue;
                    if (DateUtils.isReminderOnDay(r, dayCal)
                            && !RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, dayCal)) {
                        boolean pastOrDone = r.isDone() || isProjectedEventPast(r, dayStr, dayMs, todayMidnight, now);
                        segments.add(new WeekSegment(
                                r,
                                col,
                                col,
                                false,
                                false,
                                false,
                                r.isAllDay(),
                                pastOrDone,
                                r.isUrgent(),
                                dayMs,
                                1
                        ));
                    }
                }
            }

            // Orden determinista para que un evento que cruza varias semanas conserve el mismo carril
            segments.sort((a, b) -> {
                if (a.multiDay != b.multiDay) return a.multiDay ? -1 : 1;
                if (a.totalDurationDays != b.totalDurationDays) {
                    return Integer.compare(b.totalDurationDays, a.totalDurationDays);
                }
                if (a.globalStartMillis != b.globalStartMillis) {
                    return Long.compare(a.globalStartMillis, b.globalStartMillis);
                }
                if (a.allDay != b.allDay) return a.allDay ? -1 : 1;
                if (a.pastOrDone != b.pastOrDone) return a.pastOrDone ? 1 : -1;
                if (a.startCol != b.startCol) return Integer.compare(a.startCol, b.startCol);
                String tA = a.reminder.getTitle() != null ? a.reminder.getTitle() : "";
                String tB = b.reminder.getTitle() != null ? b.reminder.getTitle() : "";
                int titleCmp = tA.compareToIgnoreCase(tB);
                if (titleCmp != 0) return titleCmp;
                String idA = a.reminder.getId() != null ? a.reminder.getId() : "";
                String idB = b.reminder.getId() != null ? b.reminder.getId() : "";
                return idA.compareTo(idB);
            });

            boolean[][] occupied = new boolean[MAX_VISIBLE_EVENT_LANES][DAYS_PER_WEEK];
            for (WeekSegment seg : segments) {
                for (int c = seg.startCol; c <= seg.endCol; c++) {
                    hasAnyEventByDay[weekBase + c] = true;
                }

                int assignedLane = -1;
                for (int lane = 0; lane < MAX_VISIBLE_EVENT_LANES; lane++) {
                    boolean free = true;
                    for (int c = seg.startCol; c <= seg.endCol; c++) {
                        if (occupied[lane][c]) {
                            free = false;
                            break;
                        }
                    }
                    if (free) {
                        assignedLane = lane;
                        break;
                    }
                }

                if (assignedLane != -1) {
                    boolean allOutOfMonth = true;
                    for (int c = seg.startCol; c <= seg.endCol; c++) {
                        occupied[assignedLane][c] = true;
                        if (cellInMonth[weekBase + c]) {
                            allOutOfMonth = false;
                        }
                    }
                    startingBarsByDay[weekBase + seg.startCol].add(new CalendarDay.EventBar(
                            seg.reminder.getTitle(),
                            assignedLane,
                            seg.endCol - seg.startCol + 1,
                            seg.continuesLeft,
                            seg.continuesRight,
                            seg.multiDay,
                            seg.allDay,
                            seg.pastOrDone,
                            seg.urgent,
                            allOutOfMonth
                    ));
                } else {
                    for (int c = seg.startCol; c <= seg.endCol; c++) {
                        overflowEventsByDay[weekBase + c]++;
                    }
                }
            }
        }

        // 4. Construir la lista final de CalendarDay (combinando eventos y tareas/exámenes/recordatorios)
        List<CalendarDay> days = new ArrayList<>(TOTAL_CELLS);
        for (int i = 0; i < TOTAL_CELLS; i++) {
            days.add(createCalendarDay(
                    cellCals[i],
                    cellMidnights[i],
                    cellDateStrs[i],
                    cellInMonth[i],
                    singleDayMap,
                    parsedMultiDayEvents,
                    recurringList,
                    completedOccurrences,
                    startingBarsByDay[i],
                    overflowEventsByDay[i],
                    hasAnyEventByDay[i],
                    todayMidnight,
                    now
            ));
        }

        return days;
    }

    private static CalendarDay createCalendarDay(
            Calendar dayCalendar,
            long dayMidnight,
            String dayStr,
            boolean isCurrentMonth,
            Map<String, List<Reminder>> singleDayMap,
            List<ParsedMultiDay> parsedMultiDayEvents,
            List<Reminder> recurringList,
            Set<String> completedOccurrences,
            List<CalendarDay.EventBar> startingBars,
            int overflowEventsCount,
            boolean hasAnyEventInWeek,
            long todayMidnight,
            Date now
    ) {
        List<Reminder> itemsForThisDay = new ArrayList<>();

        List<Reminder> singles = singleDayMap.get(dayStr);
        if (singles != null) itemsForThisDay.addAll(singles);

        for (ParsedMultiDay p : parsedMultiDayEvents) {
            if (p.contains(dayMidnight)) itemsForThisDay.add(p.reminder);
        }

        for (Reminder r : recurringList) {
            if (DateUtils.isReminderOnDay(r, dayCalendar)
                    && !RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, dayCalendar)) {
                itemsForThisDay.add(r);
            }
        }

        boolean hasReminders = !itemsForThisDay.isEmpty();
        boolean allTasksCompleted = hasReminders;
        boolean hasEvent = hasAnyEventInWeek;
        boolean isUrgent = false;
        String topCategory = null;
        String eventTitle = null;
        int bestRank = 10;
        boolean isMultiDayPrimary = false;
        CalendarDay.EventPosition eventPos = CalendarDay.EventPosition.NONE;
        int daysSinceStartInRow = 0;
        int eventDurationInRow = 1;

        int nonEventCount = 0;
        boolean hasPendingTasks = false;
        boolean hasUrgentOrExamTask = false;
        boolean allNonEventsDone = true;

        for (Reminder r : itemsForThisDay) {
            boolean isBanner = isBannerItem(r);
            boolean itemFinished = r.isDone() || (isBanner && (RecurringReminderHelper.isRecurring(r)
                    ? isProjectedEventPast(r, dayStr, dayMidnight, todayMidnight, now)
                    : DateUtils.isEventPast(r)));
            if (!itemFinished) allTasksCompleted = false;

            if (!isBanner) {
                nonEventCount++;
                if (!r.isDone()) {
                    allNonEventsDone = false;
                    hasPendingTasks = true;
                    if (r.isUrgent() || r.isExam()) {
                        hasUrgentOrExamTask = true;
                    }
                }
            }

            int rank = getPriorityRank(r);
            boolean isCurrentMultiDay = isBanner && isMultiDayReminder(r);

            boolean shouldUpdatePrimary = (eventTitle == null)
                    || (isCurrentMultiDay && !isMultiDayPrimary)
                    || (isCurrentMultiDay == isMultiDayPrimary && rank < bestRank);

            if (shouldUpdatePrimary) {
                bestRank = rank;
                topCategory = r.getCategory();
                isUrgent = r.isUrgent() || Reminder.CATEGORY_EXAM.equalsIgnoreCase(r.getCategory());
                eventTitle = r.getTitle();
                isMultiDayPrimary = isCurrentMultiDay;

                if (isBanner) {
                    hasEvent = true;
                    if (isCurrentMultiDay) {
                        String normStart = RecurringReminderHelper.normalizeDate(r.getDate());
                        String normEnd = RecurringReminderHelper.normalizeDate(r.getEndDate());
                        if (dayStr.equals(normStart)) {
                            eventPos = CalendarDay.EventPosition.START;
                        } else if (dayStr.equals(normEnd)) {
                            eventPos = CalendarDay.EventPosition.END;
                        } else {
                            eventPos = CalendarDay.EventPosition.MIDDLE;
                        }

                        Date startDate = DateUtils.parseFlexibleDate(r.getDate());
                        Date endDate = DateUtils.parseFlexibleDate(r.getEndDate());
                        if (startDate != null && endDate != null) {
                            long startMs = toMidnightMillis(startDate);
                            long endMs = toMidnightMillis(endDate);
                            int colInWeek = dayCalendar.get(Calendar.DAY_OF_WEEK) - 1;
                            int diffFromStart = daysBetween(startMs, dayMidnight);
                            daysSinceStartInRow = Math.min(colInWeek, Math.max(0, diffFromStart));
                            int daysLeftInWeek = DAYS_PER_WEEK - colInWeek;
                            int daysToEventEnd = daysBetween(dayMidnight, endMs) + 1;
                            eventDurationInRow = Math.max(1, Math.min(daysLeftInWeek, daysToEventEnd));
                        }
                    } else {
                        eventPos = CalendarDay.EventPosition.SINGLE;
                        daysSinceStartInRow = 0;
                        eventDurationInRow = 1;
                    }
                } else {
                    eventPos = CalendarDay.EventPosition.NONE;
                    daysSinceStartInRow = 0;
                    eventDurationInRow = 1;
                }
            }
        }

        if (!hasReminders) allTasksCompleted = false;
        boolean hasCompletedTasksOnly = nonEventCount > 0 && allNonEventsDone;
        int extraCount = itemsForThisDay.size() > 1 ? (itemsForThisDay.size() - 1) : 0;

        return new CalendarDay(
                dayCalendar,
                hasReminders,
                allTasksCompleted,
                hasEvent,
                eventPos,
                topCategory,
                isUrgent,
                eventTitle,
                extraCount,
                daysSinceStartInRow,
                eventDurationInRow,
                isCurrentMonth,
                startingBars != null ? startingBars : Collections.emptyList(),
                overflowEventsCount,
                hasPendingTasks,
                hasUrgentOrExamTask,
                hasCompletedTasksOnly,
                nonEventCount
        );
    }

    private static boolean isBannerItem(Reminder r) {
        if (r == null) return false;
        return Reminder.CATEGORY_EVENT.equalsIgnoreCase(r.getCategory())
                || r.isAllDay()
                || isMultiDayReminder(r);
    }

    private static boolean isMultiDayReminder(Reminder r) {
        if (r == null || r.getEndDate() == null || r.getEndDate().isEmpty()) return false;
        String normStart = RecurringReminderHelper.normalizeDate(r.getDate());
        String normEnd = RecurringReminderHelper.normalizeDate(r.getEndDate());
        return normStart != null && normEnd != null && !normStart.equals(normEnd);
    }

    private static boolean isProjectedEventPast(Reminder r, String dayStr, long dayMidnight, long todayMidnight, Date now) {
        if (dayMidnight < todayMidnight) return true;
        if (dayMidnight > todayMidnight) return false;
        if (r.isAllDay()) return false;
        String time = (r.getEndTime() != null && !r.getEndTime().isEmpty())
                ? r.getEndTime()
                : (r.getTime() != null ? r.getTime() : "23:59");
        Date fullEndDate = DateUtils.parseFullDateTime(dayStr, time);
        return fullEndDate != null && fullEndDate.before(now);
    }

    private static void normalizeToMidnight(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    private static long toMidnightMillis(Date date) {
        Calendar c = Calendar.getInstance();
        c.setTime(date);
        normalizeToMidnight(c);
        return c.getTimeInMillis();
    }

    private static int daysBetween(long startMidnight, long endMidnight) {
        return (int) Math.round((endMidnight - startMidnight) / 86_400_000.0);
    }

    private static int getPriorityRank(Reminder r) {
        String cat = r.getCategory() != null ? r.getCategory() : "";
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_EVENT)) return 0;
        if (r.isUrgent()) return 1;
        if (r.isExam()) return 2;
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_PROJECT)) return 3;
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_TASK)) return 4;
        return 5;
    }
}
