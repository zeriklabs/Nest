package com.pixelfox.agenda;

import com.google.firebase.firestore.PropertyName;
import com.google.gson.annotations.SerializedName;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@com.google.firebase.firestore.IgnoreExtraProperties
public class ClassItem implements Serializable {
    private String id;
    
    @PropertyName("name")
    @SerializedName("name")
    private String subject;

    @PropertyName("group")
    @SerializedName("group")
    private String groupName;

    @PropertyName("color")
    @SerializedName("color")
    private String color;

    @PropertyName("teacher")
    @SerializedName("teacher")
    private String teacher;

    @PropertyName("building")
    @SerializedName("building")
    private String building;

    @PropertyName("schedules")
    @SerializedName("schedules")
    private List<ScheduleSession> schedules = new ArrayList<>();

    // Campos legacy para migración automática
    private String day;
    private String startTime;
    private String endTime;
    @PropertyName("room")
    @SerializedName("room")
    private String classroom;

    public static class ScheduleSession implements Serializable {
        @PropertyName("id")
        @SerializedName("id")
        private String id;

        @PropertyName("day")
        @SerializedName("day")
        private String day;

        @PropertyName("startTime")
        @SerializedName("startTime")
        private String startTime;

        @PropertyName("endTime")
        @SerializedName("endTime")
        private String endTime;

        @PropertyName("classroom")
        @SerializedName("classroom")
        private String classroom;

        @PropertyName("overrides")
        @SerializedName("overrides")
        private Map<String, DateOverride> overrides = new HashMap<>();

        public ScheduleSession() {}

        public ScheduleSession(String id, String day, String startTime, String endTime, String classroom) {
            this.id = id;
            this.day = day;
            this.startTime = startTime;
            this.endTime = endTime;
            this.classroom = classroom;
        }

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getDay() { return day; }
        public void setDay(String day) { this.day = day; }
        public String getStartTime() { return startTime; }
        public void setStartTime(String startTime) { this.startTime = startTime; }
        public String getEndTime() { return endTime; }
        public void setEndTime(String endTime) { this.endTime = endTime; }
        public String getClassroom() { return classroom; }
        public void setClassroom(String classroom) { this.classroom = classroom; }
        public Map<String, DateOverride> getOverrides() {
            if (overrides == null) overrides = new HashMap<>();
            return overrides;
        }
        public void setOverrides(Map<String, DateOverride> overrides) { this.overrides = overrides; }

        public void addDiscardedDate(String date) {
            if (overrides == null) overrides = new HashMap<>();
            DateOverride ov = overrides.getOrDefault(date, new DateOverride());
            ov.discarded = true;
            overrides.put(date, ov);
        }

        public void removeDiscardedDate(String date) {
            if (overrides != null && overrides.containsKey(date)) {
                DateOverride ov = overrides.get(date);
                ov.discarded = false;
                if (ov.startTime == null && ov.endTime == null) overrides.remove(date);
            }
        }

        public boolean isDiscarded(String date) {
            if (overrides == null) return false;
            DateOverride ov = overrides.get(date);
            return ov != null && ov.discarded;
        }

        public void addShift(String date, String s, String e) {
            if (overrides == null) overrides = new HashMap<>();
            DateOverride ov = overrides.getOrDefault(date, new DateOverride());
            ov.startTime = s;
            ov.endTime = e;
            ov.discarded = false;
            overrides.put(date, ov);
        }

        public void removeShift(String date) {
            if (overrides != null && overrides.containsKey(date)) {
                DateOverride ov = overrides.get(date);
                ov.startTime = null;
                ov.endTime = null;
                if (!ov.discarded) overrides.remove(date);
            }
        }

        public String getStartTimeForDate(String date) {
            if (overrides != null) {
                DateOverride ov = overrides.get(date);
                if (ov != null && ov.startTime != null) return ov.startTime;
            }
            return startTime;
        }

        public String getEndTimeForDate(String date) {
            if (overrides != null) {
                DateOverride ov = overrides.get(date);
                if (ov != null && ov.endTime != null) return ov.endTime;
            }
            return endTime;
        }
    }

    public static class DateOverride implements Serializable {
        @PropertyName("startTime")
        @SerializedName("startTime")
        public String startTime;

        @PropertyName("endTime")
        @SerializedName("endTime")
        public String endTime;

        @PropertyName("discarded")
        @SerializedName("discarded")
        public boolean discarded;
        public DateOverride() {}
        public DateOverride(String s, String e) {
            this.startTime = s;
            this.endTime = e;
            this.discarded = false;
        }
        public DateOverride(boolean discarded) {
            this.discarded = discarded;
        }
    }

    public ClassItem() {}

    public ClassItem(String id, String subject, String groupName, String color) {
        this.id = id;
        this.subject = subject;
        this.groupName = groupName;
        this.color = color;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    @PropertyName("name")
    public String getSubject() { return subject; }
    @PropertyName("name")
    public void setSubject(String subject) { this.subject = subject; }

    @PropertyName("group")
    public String getGroupName() { return groupName; }
    @PropertyName("group")
    public void setGroupName(String groupName) { this.groupName = groupName; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public String getTeacher() { return teacher; }
    public void setTeacher(String teacher) { this.teacher = teacher; }

    public String getBuilding() { return building; }
    public void setBuilding(String building) { this.building = building; }

    public List<ScheduleSession> getSchedules() {
        if (schedules == null) schedules = new ArrayList<>();
        return schedules;
    }
    public void setSchedules(List<ScheduleSession> schedules) { this.schedules = schedules; }

    public boolean hasLegacyData() {
        return (day != null && !day.isEmpty()) || (startTime != null && !startTime.isEmpty());
    }

    public void migrateToSessions() {
        if (hasLegacyData()) {
            ScheduleSession session = new ScheduleSession(id + "_migrated", day, startTime, endTime, classroom);
            getSchedules().add(session);
            // Limpiar legacy
            day = null;
            startTime = null;
            endTime = null;
            classroom = null;
        }
    }

    public static class SessionInfo implements Serializable {
        public ClassItem subject;
        public ScheduleSession session;

        public SessionInfo(ClassItem subject, ScheduleSession session) {
            this.subject = subject;
            this.session = session;
        }
    }
}
