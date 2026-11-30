package com.pixelfox.agenda.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.pixelfox.agenda.AlarmHelper;
import com.pixelfox.agenda.Reminder;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Lógica centralizada para completar recordatorios, en especial los que se repiten.
 * <p>
 * Un recordatorio repetido es un único objeto "original" que se proyecta en varios días. Para no
 * completar toda la serie al marcar una sola ocurrencia:
 * <ul>
 *   <li>Se crea un "snapshot" completado (repetitionGroupId = SNAPSHOT_ + idOriginal) en la fecha de
 *       la ocurrencia.</li>
 *   <li>Si la ocurrencia es la actual (fecha del original o la de hoy), el original avanza a su
 *       siguiente ocurrencia pendiente. Si es la última, el original se marca como completado.</li>
 *   <li>Desmarcar un snapshot lo elimina y, si hace falta, regresa el original a esa fecha.</li>
 * </ul>
 */
public final class RecurringReminderHelper {

    public static final String SNAPSHOT_PREFIX = "SNAPSHOT_";
    private static final int MAX_SEARCH_DAYS = 1500; // Cubre repeticiones anuales en 29/02

    private RecurringReminderHelper() {}

    /** Resultado de un cambio de estado de completado. */
    public static final class Result {
        /** Recordatorio original afectado (puede ser null si ya no existe). */
        @Nullable public final Reminder master;
        /** true si la ocurrencia quedó completada, false si quedó pendiente. */
        public final boolean nowDone;
        /** true si el elemento afectado es un examen. */
        public final boolean isExam;

        Result(@Nullable Reminder master, boolean nowDone, boolean isExam) {
            this.master = master;
            this.nowDone = nowDone;
            this.isExam = isExam;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Consultas
    // ---------------------------------------------------------------------------------------------

    public static boolean isSnapshot(@Nullable Reminder r) {
        return r != null && r.getRepetitionGroupId() != null
                && r.getRepetitionGroupId().startsWith(SNAPSHOT_PREFIX);
    }

    @Nullable
    public static String getOriginalId(@Nullable Reminder snapshot) {
        if (!isSnapshot(snapshot)) return null;
        return snapshot.getRepetitionGroupId().substring(SNAPSHOT_PREFIX.length());
    }

    public static boolean isRecurring(@Nullable Reminder r) {
        if (r == null || isSnapshot(r)) return false;
        String rep = r.getRepetition();
        return Reminder.REPEAT_DAILY.equals(rep)
                || Reminder.REPEAT_WEEKLY.equals(rep)
                || Reminder.REPEAT_MONTHLY.equals(rep)
                || Reminder.REPEAT_YEARLY.equals(rep);
    }

    /** Normaliza una fecha (dd/MM/yyyy o yyyy-MM-dd) a dd/MM/yyyy. */
    @Nullable
    public static String normalizeDate(@Nullable String date) {
        Date d = DateUtils.parseFlexibleDate(date);
        return d != null ? Objects.requireNonNull(DateUtils.sdfStd.get()).format(d) : date;
    }

    /** Conjunto de claves "idOriginal|fecha" de todas las ocurrencias completadas mediante snapshot. */
    @NonNull
    public static Set<String> buildCompletedOccurrenceKeys(@Nullable List<Reminder> list) {
        Set<String> keys = new HashSet<>();
        if (list == null) return keys;
        for (Reminder r : list) {
            if (isSnapshot(r)) keys.add(key(getOriginalId(r), normalizeDate(r.getDate())));
        }
        return keys;
    }

    /** Indica si la ocurrencia de {@code r} en {@code day} ya fue completada con un snapshot. */
    public static boolean isOccurrenceCompleted(@NonNull Set<String> keys, @NonNull Reminder r, @NonNull Calendar day) {
        if (!isRecurring(r)) return false;
        return keys.contains(key(r.getId(), DateUtils.sdfStd.get().format(day.getTime())));
    }

    /**
     * Devuelve la fecha (dd/MM/yyyy) del primer día candidato en el que aparece el recordatorio,
     * o su propia fecha si no aparece en ninguno.
     */
    @Nullable
    public static String resolveOccurrenceDate(@NonNull Reminder r, Calendar... candidateDays) {
        if (isRecurring(r) && candidateDays != null) {
            for (Calendar day : candidateDays) {
                if (day != null && DateUtils.isReminderOnDay(r, day)) {
                    return DateUtils.sdfStd.get().format(day.getTime());
                }
            }
        }
        return r.getDate();
    }

    // ---------------------------------------------------------------------------------------------
    // Acciones
    // ---------------------------------------------------------------------------------------------

    /**
     * Alterna el estado de completado de un recordatorio. Para recordatorios repetidos solo afecta a
     * la ocurrencia de {@code occurrenceDate} (o a la ocurrencia actual si es null).
     *
     * @return el resultado, o null si no se encontró el recordatorio.
     */
    @Nullable
    public static Result toggleCompletion(@NonNull List<Reminder> list, @Nullable String reminderId,
                                          @Nullable String occurrenceDate) {
        Reminder r = findById(list, reminderId);
        if (r == null) return null;

        if (isSnapshot(r)) {
            return uncompleteSnapshot(list, r);
        }

        if (!isRecurring(r)) {
            r.setDone(!r.isDone());
            return new Result(r, r.isDone(), r.isExam());
        }

        // Serie ya finalizada: se reabre la última ocurrencia
        if (r.isDone()) {
            r.setDone(false);
            return new Result(r, false, r.isExam());
        }

        String date = normalizeDate(occurrenceDate != null ? occurrenceDate : r.getDate());
        Reminder existing = findSnapshot(list, r.getId(), date);
        if (existing != null) {
            return uncompleteSnapshot(list, existing);
        }

        completeOccurrence(list, r, date);
        return new Result(r, true, r.isExam());
    }

    /**
     * Marca como completada una ocurrencia (sin alternar). No hace nada si ya estaba completada.
     *
     * @return el resultado, o null si no hubo cambios.
     */
    @Nullable
    public static Result markOccurrenceDone(@NonNull List<Reminder> list, @Nullable String reminderId,
                                            @Nullable String occurrenceDate) {
        Reminder r = findById(list, reminderId);
        if (r == null || isSnapshot(r) || r.isDone()) return null;
        if (isRecurring(r)) {
            String date = normalizeDate(occurrenceDate != null ? occurrenceDate : r.getDate());
            if (findSnapshot(list, r.getId(), date) != null) return null;
        }
        return toggleCompletion(list, reminderId, occurrenceDate);
    }

    /** Reprograma o cancela las alarmas del recordatorio original afectado. */
    public static void updateAlarms(@NonNull AlarmHelper alarmHelper, @Nullable Result result) {
        if (result == null || result.master == null) return;
        if (result.master.isDone()) {
            alarmHelper.cancelAlarm(result.master);
        } else {
            alarmHelper.setAlarms(result.master);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Implementación
    // ---------------------------------------------------------------------------------------------

    private static void completeOccurrence(List<Reminder> list, Reminder r, String date) {
        Date occurrence = DateUtils.parseFlexibleDate(date);
        Date start = DateUtils.parseFlexibleDate(r.getDate());
        if (occurrence == null || start == null) {
            r.setDone(true);
            return;
        }

        boolean isCurrentOccurrence = isSameDay(occurrence, start)
                || (occurrence.after(start) && isSameDay(occurrence, new Date()));

        if (!isCurrentOccurrence) {
            // Ocurrencia futura/pasada distinta de la actual: solo se registra esa excepción
            list.add(createSnapshot(r, date));
            return;
        }

        convertCountToEndDate(r);
        String next = findNextOccurrence(list, r, occurrence);
        if (next == null) {
            // Era la última ocurrencia: el original queda como registro completado
            shiftTo(r, date);
            r.setDone(true);
            return;
        }

        list.add(createSnapshot(r, date));
        shiftTo(r, next);
        r.setDone(false);
    }

    private static Result uncompleteSnapshot(List<Reminder> list, Reminder snapshot) {
        list.remove(snapshot);
        Reminder original = findById(list, getOriginalId(snapshot));
        if (original == null) {
            return new Result(null, false, snapshot.isExam());
        }

        if (isRecurring(original)) {
            Date snapDate = DateUtils.parseFlexibleDate(snapshot.getDate());
            Date origDate = DateUtils.parseFlexibleDate(original.getDate());
            if (snapDate != null && origDate != null && snapDate.before(origDate)) {
                // El original ya había avanzado: regresa a la ocurrencia que vuelve a estar pendiente
                shiftTo(original, normalizeDate(snapshot.getDate()));
                original.setDone(false);
            }
        }
        return new Result(original, false, original.isExam());
    }

    /** Busca la siguiente ocurrencia posterior a {@code after} que no esté ya completada. */
    @Nullable
    private static String findNextOccurrence(List<Reminder> list, Reminder r, Date after) {
        Set<String> completedDates = new HashSet<>();
        for (Reminder item : list) {
            if (isSnapshot(item) && Objects.equals(getOriginalId(item), r.getId())) {
                completedDates.add(normalizeDate(item.getDate()));
            }
        }

        Reminder probe = new Reminder();
        probe.setDate(r.getDate());
        probe.setRepetition(r.getRepetition());
        probe.setRepetitionCount(r.getRepetitionCount());
        probe.setRepetitionEndDate(r.getRepetitionEndDate());
        probe.setDaysOfWeek(r.getDaysOfWeek() != null ? new ArrayList<>(r.getDaysOfWeek()) : new ArrayList<>());
        probe.setDone(false);

        Date repEnd = DateUtils.parseFlexibleDate(r.getRepetitionEndDate());
        Calendar cal = midnight(after);
        for (int i = 0; i < MAX_SEARCH_DAYS; i++) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
            if (repEnd != null && cal.getTime().after(repEnd)) return null;
            if (DateUtils.isReminderOnDay(probe, cal)) {
                String candidate = DateUtils.sdfStd.get().format(cal.getTime());
                if (!completedDates.contains(candidate)) return candidate;
            }
        }
        return null;
    }

    /**
     * Convierte "repetir N veces" (repetitionCount) en una fecha de fin equivalente, para que la serie
     * conserve exactamente las mismas ocurrencias aunque cambie la fecha de inicio.
     */
    private static void convertCountToEndDate(Reminder r) {
        int count = r.getRepetitionCount();
        if (count < 0) return;
        Date start = DateUtils.parseFlexibleDate(r.getDate());
        if (start == null) return;

        Calendar c = midnight(start);
        switch (r.getRepetition()) {
            case Reminder.REPEAT_DAILY:
                c.add(Calendar.DAY_OF_YEAR, count);
                break;
            case Reminder.REPEAT_WEEKLY:
                if (r.getDaysOfWeek() != null && !r.getDaysOfWeek().isEmpty()) {
                    c.add(Calendar.DAY_OF_YEAR, (count + 1) * 7 - 1);
                } else {
                    c.add(Calendar.WEEK_OF_YEAR, count);
                }
                break;
            case Reminder.REPEAT_MONTHLY:
                c.add(Calendar.MONTH, count);
                break;
            case Reminder.REPEAT_YEARLY:
                c.add(Calendar.YEAR, count);
                break;
            default:
                return;
        }

        Date existingEnd = DateUtils.parseFlexibleDate(r.getRepetitionEndDate());
        if (existingEnd == null || c.getTime().before(existingEnd)) {
            r.setRepetitionEndDate(DateUtils.sdfStd.get().format(c.getTime()));
        }
        r.setRepetitionCount(-1);
    }

    private static Reminder createSnapshot(Reminder r, String date) {
        Reminder s = new Reminder();
        s.setId(UUID.randomUUID().toString());
        s.setTitle(r.getTitle());
        s.setDescription(r.getDescription());
        s.setDate(r.getDate());
        s.setEndDate(r.getEndDate());
        s.setTime(r.getTime());
        s.setStartTime(r.getStartTime());
        s.setEndTime(r.getEndTime());
        s.setAllDay(r.isAllDay());
        s.setCategory(r.getCategory());
        s.setLocation(r.getLocation());
        s.setSubject(r.getSubject());
        s.setSubjectId(r.getSubjectId());
        s.setUrgent(r.isUrgent());
        s.setRepetition(Reminder.REPEAT_NEVER);
        s.setRepetitionCount(0);
        s.setRepetitionGroupId(SNAPSHOT_PREFIX + r.getId());
        s.setDone(true);
        shiftTo(s, date);
        return s;
    }

    /** Mueve la fecha del recordatorio conservando la duración de los eventos de varios días. */
    private static void shiftTo(Reminder r, String newDate) {
        Date oldStart = DateUtils.parseFlexibleDate(r.getDate());
        Date newStart = DateUtils.parseFlexibleDate(newDate);
        Date oldEnd = DateUtils.parseFlexibleDate(r.getEndDate());
        if (oldStart != null && newStart != null && oldEnd != null) {
            long deltaDays = Math.round((newStart.getTime() - oldStart.getTime()) / 86_400_000.0);
            Calendar end = midnight(oldEnd);
            end.add(Calendar.DAY_OF_YEAR, (int) deltaDays);
            r.setEndDate(DateUtils.sdfStd.get().format(end.getTime()));
        }
        r.setDate(newStart != null ? DateUtils.sdfStd.get().format(newStart) : newDate);
    }

    @Nullable
    private static Reminder findById(List<Reminder> list, @Nullable String id) {
        if (id == null) return null;
        for (Reminder r : list) {
            if (id.equals(r.getId())) return r;
        }
        return null;
    }

    @Nullable
    private static Reminder findSnapshot(List<Reminder> list, String originalId, String date) {
        String target = SNAPSHOT_PREFIX + originalId;
        for (Reminder r : list) {
            if (target.equals(r.getRepetitionGroupId()) && Objects.equals(normalizeDate(r.getDate()), date)) {
                return r;
            }
        }
        return null;
    }

    private static String key(String originalId, String date) {
        return originalId + "|" + date;
    }

    private static Calendar midnight(Date date) {
        Calendar c = Calendar.getInstance();
        c.setTime(date);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private static boolean isSameDay(Date a, Date b) {
        return midnight(a).getTimeInMillis() == midnight(b).getTimeInMillis();
    }
}
