package com.pixelfox.agenda.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.pixelfox.agenda.CalendarDay;
import com.pixelfox.agenda.CalendarPrecalculator;
import com.pixelfox.agenda.Reminder;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class RecurringReminderHelperTest {

    private Reminder createRecurring(String id, String date, String repetition, int count) {
        Reminder r = new Reminder("Estudiar", date, "09:00", "", Reminder.CATEGORY_REMINDER, repetition);
        r.setId(id);
        r.setRepetitionCount(count);
        return r;
    }

    @Test
    public void dailyInfinite_completingOnceOnlyCompletesThatDayAndAdvancesMaster() {
        Reminder r = createRecurring("r1", "10/03/2026", Reminder.REPEAT_DAILY, -1);
        List<Reminder> list = new ArrayList<>();
        list.add(r);

        RecurringReminderHelper.Result res =
                RecurringReminderHelper.toggleCompletion(list, "r1", "10/03/2026");

        assertNotNull(res);
        assertTrue(res.nowDone);
        assertFalse(r.isDone());
        assertEquals("11/03/2026", r.getDate());
        assertEquals(2, list.size());

        Reminder snapshot = list.get(1);
        assertTrue(RecurringReminderHelper.isSnapshot(snapshot));
        assertTrue(snapshot.isDone());
        assertEquals("10/03/2026", snapshot.getDate());
        assertEquals("r1", RecurringReminderHelper.getOriginalId(snapshot));
    }

    @Test
    public void weeklyWithDaysOfWeek_advancesToNextSelectedDay() {
        // 02/03/2026 es lunes; lunes y miércoles -> siguiente debe ser miércoles 04/03/2026
        Reminder r = createRecurring("r2", "02/03/2026", Reminder.REPEAT_WEEKLY, -1);
        r.setDaysOfWeek(new ArrayList<>(Arrays.asList(Calendar.MONDAY, Calendar.WEDNESDAY)));
        List<Reminder> list = new ArrayList<>();
        list.add(r);

        RecurringReminderHelper.toggleCompletion(list, "r2", "02/03/2026");
        assertFalse(r.isDone());
        assertEquals("04/03/2026", r.getDate());

        // Completar miércoles avanza al lunes siguiente 09/03/2026
        RecurringReminderHelper.toggleCompletion(list, "r2", "04/03/2026");
        assertFalse(r.isDone());
        assertEquals("09/03/2026", r.getDate());
    }

    @Test
    public void completingFutureOccurrence_createsSnapshotWithoutAdvancingMaster_andMasterSkipsItLater() {
        Reminder r = createRecurring("r3", "10/03/2026", Reminder.REPEAT_DAILY, -1);
        List<Reminder> list = new ArrayList<>();
        list.add(r);

        // Completar el día 11 desde el calendario antes de completar el día 10
        RecurringReminderHelper.toggleCompletion(list, "r3", "11/03/2026");
        assertFalse(r.isDone());
        assertEquals("10/03/2026", r.getDate());
        assertEquals(2, list.size());

        // Ahora completar el día 10: el original debe saltar el 11 (ya completado) e ir al 12
        RecurringReminderHelper.toggleCompletion(list, "r3", "10/03/2026");
        assertFalse(r.isDone());
        assertEquals("12/03/2026", r.getDate());
        assertEquals(3, list.size());
    }

    @Test
    public void uncompletingSnapshot_removesSnapshotAndRestoresMasterDate() {
        Reminder r = createRecurring("r4", "10/03/2026", Reminder.REPEAT_DAILY, -1);
        List<Reminder> list = new ArrayList<>();
        list.add(r);

        RecurringReminderHelper.toggleCompletion(list, "r4", "10/03/2026");
        assertEquals("11/03/2026", r.getDate());
        Reminder snapshot = list.get(1);

        RecurringReminderHelper.Result undo =
                RecurringReminderHelper.toggleCompletion(list, snapshot.getId(), "10/03/2026");

        assertNotNull(undo);
        assertFalse(undo.nowDone);
        assertEquals(1, list.size());
        assertFalse(r.isDone());
        assertEquals("10/03/2026", r.getDate());
    }

    @Test
    public void finiteRepetitionCount_marksMasterDoneOnlyOnFinalOccurrence() {
        // repetitionCount = 2 -> 3 ocurrencias en total: 10, 11 y 12
        Reminder r = createRecurring("r5", "10/03/2026", Reminder.REPEAT_DAILY, 2);
        List<Reminder> list = new ArrayList<>();
        list.add(r);

        RecurringReminderHelper.toggleCompletion(list, "r5", "10/03/2026");
        assertFalse(r.isDone());
        assertEquals("11/03/2026", r.getDate());

        RecurringReminderHelper.toggleCompletion(list, "r5", "11/03/2026");
        assertFalse(r.isDone());
        assertEquals("12/03/2026", r.getDate());

        RecurringReminderHelper.toggleCompletion(list, "r5", "12/03/2026");
        assertTrue(r.isDone());
        assertEquals("12/03/2026", r.getDate());
    }

    @Test
    public void nonRecurring_togglesNormally() {
        Reminder r = new Reminder("Comprar pan", "10/03/2026", "18:00", "", Reminder.CATEGORY_TASK, Reminder.REPEAT_NEVER);
        r.setId("single");
        List<Reminder> list = new ArrayList<>();
        list.add(r);

        RecurringReminderHelper.toggleCompletion(list, "single", "10/03/2026");
        assertTrue(r.isDone());
        assertEquals(1, list.size());

        RecurringReminderHelper.toggleCompletion(list, "single", "10/03/2026");
        assertFalse(r.isDone());
    }

    @Test
    public void calendarPrecalculator_treatsSnapshotDayAsCompletedWithoutDuplicatingMaster() {
        Reminder r = createRecurring("r6", "10/03/2026", Reminder.REPEAT_DAILY, -1);
        List<Reminder> list = new ArrayList<>();
        list.add(r);

        // Completar una ocurrencia futura (12/03/2026)
        RecurringReminderHelper.toggleCompletion(list, "r6", "12/03/2026");

        Calendar march = Calendar.getInstance();
        march.set(2026, Calendar.MARCH, 1, 0, 0, 0);
        march.set(Calendar.MILLISECOND, 0);

        List<CalendarDay> days = CalendarPrecalculator.generateDaysForMonth(march, list);
        CalendarDay day10 = findDayInMarch2026(days, 10);
        CalendarDay day12 = findDayInMarch2026(days, 12);
        CalendarDay day13 = findDayInMarch2026(days, 13);

        assertNotNull(day10);
        assertNotNull(day12);
        assertNotNull(day13);

        assertTrue(day10.hasReminders());
        assertFalse(day10.areAllTasksCompleted());

        assertTrue(day12.hasReminders());
        assertTrue(day12.areAllTasksCompleted());
        assertEquals(0, day12.getExtraCount());

        assertTrue(day13.hasReminders());
        assertFalse(day13.areAllTasksCompleted());
    }

    private CalendarDay findDayInMarch2026(List<CalendarDay> days, int dayOfMonth) {
        for (CalendarDay d : days) {
            Calendar c = d.getDate();
            if (c.get(Calendar.YEAR) == 2026
                    && c.get(Calendar.MONTH) == Calendar.MARCH
                    && c.get(Calendar.DAY_OF_MONTH) == dayOfMonth) {
                return d;
            }
        }
        return null;
    }
}
