package com.pixelfox.agenda.utils;

import com.pixelfox.agenda.ClassItem;
import com.pixelfox.agenda.StorageHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

public class SchedulePatternHelper {

    public static class PatternInfo {
        public final int minStartMin;           // Hora de inicio más temprana en minutos (ej. 420 para 07:00)
        public final int maxEndMin;             // Hora de fin más tardía real del alumno (ej. 870 para 14:30 / 2:30 PM)
        public final int dominantDurationMin;   // Duración más frecuente de clase en minutos (ej. 90 para 1h 30m)
        public final TreeSet<Integer> weeklyAnchors; // Puntos de inicio/fin recurrentes en la semana

        public PatternInfo(int minStartMin, int maxEndMin, int dominantDurationMin, TreeSet<Integer> weeklyAnchors) {
            this.minStartMin = minStartMin;
            this.maxEndMin = maxEndMin;
            this.dominantDurationMin = dominantDurationMin;
            this.weeklyAnchors = weeklyAnchors;
        }
    }

    public static class CandidateSlot {
        public final String startTime;
        public final String endTime;
        public final int startMin;
        public final int endMin;
        public final boolean isOriginal;
        public final boolean isPatternAligned;

        public CandidateSlot(String startTime, String endTime, int startMin, int endMin, boolean isOriginal, boolean isPatternAligned) {
            this.startTime = startTime;
            this.endTime = endTime;
            this.startMin = startMin;
            this.endMin = endMin;
            this.isOriginal = isOriginal;
            this.isPatternAligned = isPatternAligned;
        }
    }

    /**
     * Analiza el horario semanal completo del usuario para detectar sus patrones reales:
     * - Hora límite exacta de inicio y fin del día escolar del alumno (ej. 7:00 AM a 2:30 PM).
     * - Duración patrón/frecuente de las clases (ej. 90 minutos = 1h 30m).
     * - Horarios de inicio y fin recurrentes en la semana.
     */
    public static PatternInfo analyzeSchedulePattern(List<ClassItem> allItems) {
        int minFoundStart = Integer.MAX_VALUE;
        int maxFoundEnd = Integer.MIN_VALUE;

        Map<Integer, Integer> durationFrequency = new HashMap<>();
        TreeSet<Integer> weeklyAnchors = new TreeSet<>();

        if (allItems != null) {
            for (ClassItem subject : allItems) {
                if (subject.getSchedules() == null) continue;
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    int sMin = DateUtils.timeStringToMinutes(session.getStartTime());
                    int eMin = DateUtils.timeStringToMinutes(session.getEndTime());

                    if (eMin > sMin) {
                        int dur = eMin - sMin;
                        durationFrequency.put(dur, durationFrequency.getOrDefault(dur, 0) + 1);

                        weeklyAnchors.add(sMin);
                        weeklyAnchors.add(eMin);

                        if (sMin < minFoundStart) minFoundStart = sMin;
                        if (eMin > maxFoundEnd) maxFoundEnd = eMin;
                    }
                }
            }
        }

        // El límite de fin del día es estrictamente la hora de fin de la última clase registrada (ej. 14:30)
        int minStartMin = (minFoundStart != Integer.MAX_VALUE) ? minFoundStart : 7 * 60;  // 07:00 por defecto
        int maxEndMin = (maxFoundEnd != Integer.MIN_VALUE) ? maxFoundEnd : 21 * 60;       // 21:00 solo si no hay materias cargadas

        // Determinar la duración predominante de clase (moda)
        int dominantDurationMin = 60;
        int maxFreq = 0;
        for (Map.Entry<Integer, Integer> entry : durationFrequency.entrySet()) {
            if (entry.getValue() > maxFreq) {
                maxFreq = entry.getValue();
                dominantDurationMin = entry.getKey();
            }
        }

        return new PatternInfo(minStartMin, maxEndMin, dominantDurationMin, weeklyAnchors);
    }

    /**
     * Detecta los huecos libres naturales en la jornada del alumno y sugiere bloques limpios
     * alineados con la duración de su clase (ej. 8:30 a 10:00 y 11:30 a 1:00), sin amontonamiento
     * ni desplazamientos innecesarios cada 30 minutos.
     */
    public static List<CandidateSlot> findAvailableSlots(
            ClassItem.ScheduleSession targetSession,
            String targetDate,
            String dayName,
            List<ClassItem> allItems
    ) {
        PatternInfo pattern = analyzeSchedulePattern(allItems);

        // Duración de la clase a mover
        String origStartStr = targetSession.getStartTimeForDate(targetDate);
        String origEndStr = targetSession.getEndTimeForDate(targetDate);
        int origStartMin = DateUtils.timeStringToMinutes(origStartStr);
        int origEndMin = DateUtils.timeStringToMinutes(origEndStr);

        if (origEndMin <= origStartMin) {
            origStartStr = targetSession.getStartTime();
            origEndStr = targetSession.getEndTime();
            origStartMin = DateUtils.timeStringToMinutes(origStartStr);
            origEndMin = DateUtils.timeStringToMinutes(origEndStr);
        }

        int durationMin = origEndMin - origStartMin;
        if (durationMin <= 0) {
            durationMin = pattern.dominantDurationMin > 0 ? pattern.dominantDurationMin : 60;
        }

        // 1. Recopilar intervalos ocupados en targetDate (excluyendo la clase actual y descartadas)
        List<int[]> rawOccupied = new ArrayList<>();
        int dayStartMin = pattern.minStartMin;
        int dayEndMin = pattern.maxEndMin;

        if (allItems != null) {
            for (ClassItem subject : allItems) {
                if (subject.getSchedules() == null) continue;
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) {
                        if (session.isDiscarded(targetDate)) continue;
                        if (Objects.equals(session.getId(), targetSession.getId())) continue;

                        String sStr = session.getStartTimeForDate(targetDate);
                        String eStr = session.getEndTimeForDate(targetDate);
                        int sMin = DateUtils.timeStringToMinutes(sStr);
                        int eMin = DateUtils.timeStringToMinutes(eStr);

                        if (eMin > sMin) {
                            rawOccupied.add(new int[]{sMin, eMin});
                        }
                    }
                }
            }
        }

        // Ordenar y fusionar intervalos ocupados traslapados
        rawOccupied.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> occupiedIntervals = new ArrayList<>();
        for (int[] interval : rawOccupied) {
            if (occupiedIntervals.isEmpty()) {
                occupiedIntervals.add(new int[]{interval[0], interval[1]});
            } else {
                int[] last = occupiedIntervals.get(occupiedIntervals.size() - 1);
                if (interval[0] < last[1]) {
                    last[1] = Math.max(last[1], interval[1]);
                } else {
                    occupiedIntervals.add(new int[]{interval[0], interval[1]});
                }
            }
        }

        // 2. Calcular los huecos libres continuos reales en el día del alumno [dayStartMin, dayEndMin]
        List<int[]> freeGaps = new ArrayList<>();
        int currentMin = dayStartMin;

        for (int[] interval : occupiedIntervals) {
            int occStart = interval[0];
            int occEnd = interval[1];

            if (occStart > currentMin) {
                int gapEnd = Math.min(occStart, dayEndMin);
                if (gapEnd > currentMin) {
                    freeGaps.add(new int[]{currentMin, gapEnd});
                }
            }
            currentMin = Math.max(currentMin, occEnd);
        }

        if (currentMin < dayEndMin) {
            freeGaps.add(new int[]{currentMin, dayEndMin});
        }

        // 3. Dividir los huecos libres en bloques limpios de tamaño `durationMin`
        int sessionBaseStartMin = DateUtils.timeStringToMinutes(targetSession.getStartTime());
        int sessionBaseEndMin = DateUtils.timeStringToMinutes(targetSession.getEndTime());

        TreeSet<Integer> candidateStarts = new TreeSet<>();

        for (int[] gap : freeGaps) {
            int gapStart = gap[0];
            int gapEnd = gap[1];
            int gapLen = gapEnd - gapStart;

            if (gapLen < durationMin) continue;

            // Dividir bloque hacia adelante desde el inicio del hueco
            for (int m = gapStart; m + durationMin <= gapEnd; m += durationMin) {
                candidateStarts.add(m);
            }

            // Dividir bloque hacia atrás desde el final del hueco
            for (int m = gapEnd - durationMin; m >= gapStart; m -= durationMin) {
                candidateStarts.add(m);
            }

            // Si el horario base cae dentro del hueco, añadirlo como candidato
            if (sessionBaseStartMin >= gapStart && sessionBaseStartMin + durationMin <= gapEnd) {
                candidateStarts.add(sessionBaseStartMin);
            }
        }

        // 4. Crear la lista final de sugerencias de slots limpios
        List<CandidateSlot> availableSlots = new ArrayList<>();

        for (int cStartMin : candidateStarts) {
            int cEndMin = cStartMin + durationMin;
            if (cEndMin > dayEndMin) continue;

            String slotStartStr = DateUtils.minutesToTimeString(cStartMin);
            String slotEndStr = DateUtils.minutesToTimeString(cEndMin);
            boolean isOriginal = (cStartMin == sessionBaseStartMin && cEndMin == sessionBaseEndMin);
            boolean isPatternAligned = pattern.weeklyAnchors.contains(cStartMin);

            availableSlots.add(new CandidateSlot(slotStartStr, slotEndStr, cStartMin, cEndMin, isOriginal, isPatternAligned));
        }

        return availableSlots;
    }
}
