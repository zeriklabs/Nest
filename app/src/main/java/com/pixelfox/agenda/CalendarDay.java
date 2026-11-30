package com.pixelfox.agenda;

import androidx.annotation.NonNull;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

public class CalendarDay implements Serializable {
    private static final long serialVersionUID = 2L;

    public enum EventPosition { NONE, START, MIDDLE, END, SINGLE }

    /**
     * Representa una barra visual de evento (todo el día, varios días o con hora) cuyo segmento
     * semanal comienza en la columna de este {@link CalendarDay}.
     */
    public static class EventBar implements Serializable {
        private static final long serialVersionUID = 1L;

        private final String title;
        private final int lane;
        private final int spanCols;
        private final boolean continuesLeft;
        private final boolean continuesRight;
        private final boolean multiDay;
        private final boolean allDay;
        private final boolean pastOrDone;
        private final boolean urgent;
        private final boolean allOutOfMonth;

        public EventBar(
                String title,
                int lane,
                int spanCols,
                boolean continuesLeft,
                boolean continuesRight,
                boolean multiDay,
                boolean allDay,
                boolean pastOrDone,
                boolean urgent,
                boolean allOutOfMonth
        ) {
            this.title = title != null ? title : "";
            this.lane = lane;
            this.spanCols = Math.max(1, spanCols);
            this.continuesLeft = continuesLeft;
            this.continuesRight = continuesRight;
            this.multiDay = multiDay;
            this.allDay = allDay;
            this.pastOrDone = pastOrDone;
            this.urgent = urgent;
            this.allOutOfMonth = allOutOfMonth;
        }

        @NonNull
        public String getTitle() { return title; }
        public int getLane() { return lane; }
        public int getSpanCols() { return spanCols; }
        public boolean continuesLeft() { return continuesLeft; }
        public boolean continuesRight() { return continuesRight; }
        public boolean isMultiDay() { return multiDay; }
        public boolean isAllDay() { return allDay; }
        public boolean isPastOrDone() { return pastOrDone; }
        public boolean isUrgent() { return urgent; }
        public boolean isAllOutOfMonth() { return allOutOfMonth; }
    }

    private final Calendar date;
    private final boolean hasReminders;
    private final boolean allTasksCompleted;
    private final boolean hasEvent;
    private final EventPosition eventPosition;
    private final String category;
    private final boolean urgent;
    private final String eventTitle;
    private final int extraCount;
    private final int daysSinceStartInRow;
    private final int eventDurationInRow;
    private final boolean isCurrentMonth;

    private final List<EventBar> startingBars;
    private final int overflowEventsCount;
    private final boolean hasPendingTasks;
    private final boolean hasUrgentOrExamTask;
    private final boolean hasCompletedTasksOnly;
    private final int nonEventCount;

    public CalendarDay(Calendar date, boolean hasReminders, boolean allTasksCompleted, boolean hasEvent) {
        this(date, hasReminders, allTasksCompleted, hasEvent, EventPosition.NONE, null, false, null, 0, 0, 0, true);
    }

    public CalendarDay(Calendar date, boolean hasReminders, boolean allTasksCompleted, boolean hasEvent, EventPosition eventPosition) {
        this(date, hasReminders, allTasksCompleted, hasEvent, eventPosition, null, false, null, 0, 0, 0, true);
    }

    public CalendarDay(Calendar date, boolean hasReminders, boolean allTasksCompleted, boolean hasEvent, EventPosition eventPosition, String category, boolean urgent, String eventTitle, int extraCount, int daysSinceStartInRow, int eventDurationInRow, boolean isCurrentMonth) {
        this(date, hasReminders, allTasksCompleted, hasEvent, eventPosition, category, urgent, eventTitle, extraCount, daysSinceStartInRow, eventDurationInRow, isCurrentMonth, Collections.emptyList(), 0, false, false, false, 0);
    }

    public CalendarDay(
            Calendar date,
            boolean hasReminders,
            boolean allTasksCompleted,
            boolean hasEvent,
            EventPosition eventPosition,
            String category,
            boolean urgent,
            String eventTitle,
            int extraCount,
            int daysSinceStartInRow,
            int eventDurationInRow,
            boolean isCurrentMonth,
            List<EventBar> startingBars,
            int overflowEventsCount,
            boolean hasPendingTasks,
            boolean hasUrgentOrExamTask,
            boolean hasCompletedTasksOnly,
            int nonEventCount
    ) {
        this.date = date;
        this.hasReminders = hasReminders;
        this.allTasksCompleted = allTasksCompleted;
        this.hasEvent = hasEvent;
        this.eventPosition = eventPosition;
        this.category = category;
        this.urgent = urgent;
        this.eventTitle = eventTitle;
        this.extraCount = extraCount;
        this.daysSinceStartInRow = daysSinceStartInRow;
        this.eventDurationInRow = eventDurationInRow;
        this.isCurrentMonth = isCurrentMonth;
        this.startingBars = startingBars != null ? new ArrayList<>(startingBars) : new ArrayList<>();
        this.overflowEventsCount = overflowEventsCount;
        this.hasPendingTasks = hasPendingTasks;
        this.hasUrgentOrExamTask = hasUrgentOrExamTask;
        this.hasCompletedTasksOnly = hasCompletedTasksOnly;
        this.nonEventCount = nonEventCount;
    }

    public Calendar getDate() { return date; }
    public boolean hasReminders() { return hasReminders; }
    public boolean areAllTasksCompleted() { return allTasksCompleted; }
    public boolean hasEvent() { return hasEvent; }
    public EventPosition getEventPosition() {
        return eventPosition != null ? eventPosition : EventPosition.NONE;
    }
    public String getCategory() { return category; }
    public boolean isUrgent() { return urgent; }
    public String getEventTitle() { return eventTitle; }
    public int getExtraCount() { return extraCount; }
    public int getDaysSinceStartInRow() { return daysSinceStartInRow; }
    public int getEventDurationInRow() { return eventDurationInRow; }
    public boolean isCurrentMonth() { return isCurrentMonth; }

    @NonNull
    public List<EventBar> getStartingBars() {
        return startingBars != null ? startingBars : Collections.emptyList();
    }

    public int getOverflowEventsCount() { return overflowEventsCount; }
    public boolean hasPendingTasks() { return hasPendingTasks; }
    public boolean hasUrgentOrExamTask() { return hasUrgentOrExamTask; }
    public boolean hasCompletedTasksOnly() { return hasCompletedTasksOnly; }
    public int getNonEventCount() { return nonEventCount; }
}
