package com.pixelfox.agenda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

public class CalendarPrecalculatorTest {

    private Calendar monthOf(int year, int month) {
        Calendar c = Calendar.getInstance();
        c.set(year, month, 1, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private CalendarDay findDay(List<CalendarDay> days, int year, int month, int dayOfMonth) {
        for (CalendarDay d : days) {
            Calendar c = d.getDate();
            if (c.get(Calendar.YEAR) == year
                    && c.get(Calendar.MONTH) == month
                    && c.get(Calendar.DAY_OF_MONTH) == dayOfMonth) {
                return d;
            }
        }
        return null;
    }

    private Reminder createEvent(String id, String title, String startDate, String endDate, boolean allDay) {
        Reminder r = new Reminder(title, startDate, null, "", Reminder.CATEGORY_EVENT, Reminder.REPEAT_NEVER);
        r.setId(id);
        r.setEndDate(endDate);
        r.setAllDay(allDay);
        if (!allDay) {
            r.setStartTime("10:00");
            r.setEndTime("12:00");
        }
        return r;
    }

    @Test
    public void multiDayEventAcrossWeeks_createsContinuousSegmentsWithConsistentLane() {
        // Jueves 12/03/2026 a Martes 17/03/2026
        Reminder trip = createEvent("e1", "Viaje escolar", "12/03/2026", "17/03/2026", false);
        List<CalendarDay> days = CalendarPrecalculator.generateDaysForMonth(
                monthOf(2026, Calendar.MARCH),
                Collections.singletonList(trip)
        );

        CalendarDay thu12 = findDay(days, 2026, Calendar.MARCH, 12);
        CalendarDay fri13 = findDay(days, 2026, Calendar.MARCH, 13);
        CalendarDay sun15 = findDay(days, 2026, Calendar.MARCH, 15);
        CalendarDay tue17 = findDay(days, 2026, Calendar.MARCH, 17);

        assertNotNull(thu12);
        assertNotNull(fri13);
        assertNotNull(sun15);
        assertNotNull(tue17);

        // Segmento semana 1: Jue 12, Vie 13, Sáb 14 -> spanCols = 3, continúa a la derecha
        assertEquals(1, thu12.getStartingBars().size());
        CalendarDay.EventBar seg1 = thu12.getStartingBars().get(0);
        assertEquals("Viaje escolar", seg1.getTitle());
        assertEquals(0, seg1.getLane());
        assertEquals(3, seg1.getSpanCols());
        assertFalse(seg1.continuesLeft());
        assertTrue(seg1.continuesRight());
        assertTrue(seg1.isMultiDay());

        // El viernes 13 no inicia barra nueva, pero sabe que tiene evento
        assertTrue(fri13.getStartingBars().isEmpty());
        assertTrue(fri13.hasEvent());

        // Segmento semana 2: Dom 15, Lun 16, Mar 17 -> spanCols = 3, continúa desde la izquierda, mismo carril 0
        assertEquals(1, sun15.getStartingBars().size());
        CalendarDay.EventBar seg2 = sun15.getStartingBars().get(0);
        assertEquals(0, seg2.getLane());
        assertEquals(3, seg2.getSpanCols());
        assertTrue(seg2.continuesLeft());
        assertFalse(seg2.continuesRight());

        assertTrue(tue17.hasEvent());
    }

    @Test
    public void overlappingEvents_packIntoTwoLanesAndCountOverflow() {
        // Multi-día (Lun 09 - Mié 11) + Todo el día (Mar 10) + Con hora (Mar 10)
        Reminder multi = createEvent("m1", "Semana Cultural", "09/03/2026", "11/03/2026", true);
        Reminder allDay = createEvent("a1", "Cumpleaños", "10/03/2026", "10/03/2026", true);
        Reminder timed = createEvent("t1", "Reunión", "10/03/2026", "10/03/2026", false);

        List<CalendarDay> days = CalendarPrecalculator.generateDaysForMonth(
                monthOf(2026, Calendar.MARCH),
                Arrays.asList(timed, allDay, multi)
        );

        CalendarDay mon09 = findDay(days, 2026, Calendar.MARCH, 9);
        CalendarDay tue10 = findDay(days, 2026, Calendar.MARCH, 10);
        assertNotNull(mon09);
        assertNotNull(tue10);

        // Multi-día ocupa carril 0 desde el lunes
        assertEquals(1, mon09.getStartingBars().size());
        assertEquals("Semana Cultural", mon09.getStartingBars().get(0).getTitle());
        assertEquals(0, mon09.getStartingBars().get(0).getLane());

        // En martes, Todo el día entra en carril 1 y el 3er evento (con hora) pasa a overflow = 1
        assertEquals(1, tue10.getStartingBars().size());
        CalendarDay.EventBar lane1Bar = tue10.getStartingBars().get(0);
        assertEquals("Cumpleaños", lane1Bar.getTitle());
        assertEquals(1, lane1Bar.getLane());
        assertTrue(lane1Bar.isAllDay());
        assertFalse(lane1Bar.isMultiDay());
        assertEquals(1, tue10.getOverflowEventsCount());
    }

    @Test
    public void multiDayEventAcrossYearBoundary_andIsoDates_workCleanly() {
        // Miércoles 30/12/2026 a Sábado 02/01/2027 en formato ISO
        Reminder holiday = createEvent("y1", "Año Nuevo", "2026-12-30", "2027-01-02", true);
        List<CalendarDay> decDays = CalendarPrecalculator.generateDaysForMonth(
                monthOf(2026, Calendar.DECEMBER),
                Collections.singletonList(holiday)
        );

        CalendarDay dec30 = findDay(decDays, 2026, Calendar.DECEMBER, 30);
        CalendarDay jan02 = findDay(decDays, 2027, Calendar.JANUARY, 2);
        assertNotNull(dec30);
        assertNotNull(jan02);

        assertEquals(CalendarDay.EventPosition.START, dec30.getEventPosition());
        assertEquals(CalendarDay.EventPosition.END, jan02.getEventPosition());
        assertEquals(1, dec30.getStartingBars().size());
        assertEquals(4, dec30.getStartingBars().get(0).getSpanCols());
        assertFalse(dec30.getStartingBars().get(0).continuesLeft());
        assertFalse(dec30.getStartingBars().get(0).continuesRight());
    }

    @Test
    public void taskAndEventOnSameDay_preserveTaskDotMetadata() {
        Reminder event = createEvent("e2", "Feria", "15/03/2026", "15/03/2026", true);
        Reminder urgentTask = new Reminder("Entregar proyecto", "15/03/2026", "23:59", "", Reminder.CATEGORY_TASK, Reminder.REPEAT_NEVER);
        urgentTask.setId("u1");
        urgentTask.setUrgent(true);

        List<CalendarDay> days = CalendarPrecalculator.generateDaysForMonth(
                monthOf(2026, Calendar.MARCH),
                Arrays.asList(event, urgentTask)
        );

        CalendarDay day15 = findDay(days, 2026, Calendar.MARCH, 15);
        assertNotNull(day15);
        assertTrue(day15.hasEvent());
        assertEquals(1, day15.getStartingBars().size());
        assertTrue(day15.hasPendingTasks());
        assertTrue(day15.hasUrgentOrExamTask());
        assertEquals(1, day15.getNonEventCount());
    }
}
