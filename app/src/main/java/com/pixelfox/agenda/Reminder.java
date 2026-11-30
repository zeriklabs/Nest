package com.pixelfox.agenda;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@com.google.firebase.firestore.IgnoreExtraProperties
public class Reminder implements Serializable {

    public static final String CATEGORY_REMINDER = "Recordatorio";
    public static final String CATEGORY_TASK = "Tarea";
    public static final String CATEGORY_PROJECT = "Proyecto";
    public static final String CATEGORY_EXAM = "Examen";
    public static final String CATEGORY_EVENT = "Evento";

    public static final String REPEAT_NEVER = "Nunca";
    public static final String REPEAT_DAILY = "Diariamente";
    public static final String REPEAT_WEEKLY = "Semanalmente";
    public static final String REPEAT_MONTHLY = "Mensualmente";
    public static final String REPEAT_YEARLY = "Anualmente";

    private String id;
    private String title;
    private String date;
    private String endDate;
    private String time;
    private String startTime;
    private String endTime;
    private boolean allDay;
    private String description;
    private String location;
    private String subject;
    private boolean completed;
    private String category;
    private String repetition; 
    private int repetitionCount; 
    private String repetitionEndDate; 
    private String repetitionGroupId; 
    private List<Integer> daysOfWeek; 
    private boolean urgent;
    private List<Integer> alerts;
    private Long googleCalendarEventId;

    // Campos para compatibilidad total con la base de datos (limpieza de logcat)
    private String dateTime;
    private String completedAt;
    private String author;
    private String subjectId;
    private String programId;
    private List<Object> attachments;
    private List<String> sharedWith;

    public Reminder() {
        this.alerts = new ArrayList<>();
        this.daysOfWeek = new ArrayList<>();
    }

    public Reminder(String title, String date, String time, String description, String category, String repetition) {
        this.id = UUID.randomUUID().toString();
        this.title = title;
        this.date = date;
        this.time = time;
        this.description = description;
        this.completed = false;
        this.category = category;
        this.repetition = repetition;
        this.urgent = false;
        this.alerts = new ArrayList<>();
        this.daysOfWeek = new ArrayList<>();
        this.repetitionCount = 0;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getEndDate() { return endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }
    
    public String getStartTime() { return startTime; }
    public void setStartTime(String startTime) { this.startTime = startTime; }
    public String getEndTime() { return endTime; }
    public void setEndTime(String endTime) { this.endTime = endTime; }

    @com.google.firebase.firestore.PropertyName("isAllDay")
    public boolean isAllDay() { return allDay; }
    @com.google.firebase.firestore.PropertyName("isAllDay")
    public void setAllDay(boolean allDay) { this.allDay = allDay; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    @com.google.firebase.firestore.PropertyName("isCompleted")
    public boolean isDone() { return completed; }
    @com.google.firebase.firestore.PropertyName("isCompleted")
    public void setDone(boolean done) { this.completed = done; }

    @com.google.firebase.firestore.Exclude
    public boolean isCompleted() { return completed; }
    @com.google.firebase.firestore.Exclude
    public void setCompleted(boolean completed) { this.completed = completed; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getRepetition() { return repetition; }
    public void setRepetition(String repetition) { this.repetition = repetition; }

    public int getRepetitionCount() { return repetitionCount; }
    public void setRepetitionCount(int repetitionCount) { this.repetitionCount = repetitionCount; }
    public String getRepetitionEndDate() { return repetitionEndDate; }
    public void setRepetitionEndDate(String repetitionEndDate) { this.repetitionEndDate = repetitionEndDate; }
    public String getRepetitionGroupId() { return repetitionGroupId; }
    public void setRepetitionGroupId(String repetitionGroupId) { this.repetitionGroupId = repetitionGroupId; }

    public List<Integer> getDaysOfWeek() { return daysOfWeek; }
    public void setDaysOfWeek(List<Integer> daysOfWeek) { this.daysOfWeek = daysOfWeek; }

    @com.google.firebase.firestore.PropertyName("isUrgent")
    public boolean isUrgent() { return urgent; }
    @com.google.firebase.firestore.PropertyName("isUrgent")
    public void setUrgent(boolean urgent) { this.urgent = urgent; }

    public List<Integer> getAlerts() { return alerts; }
    public void setAlerts(List<Integer> alerts) { this.alerts = alerts; }

    public Long getGoogleCalendarEventId() { return googleCalendarEventId; }
    public void setGoogleCalendarEventId(Long googleCalendarEventId) { this.googleCalendarEventId = googleCalendarEventId; }

    public String getDateTime() { return dateTime; }
    public void setDateTime(String dateTime) { this.dateTime = dateTime; }

    public String getCompletedAt() { return completedAt; }
    public void setCompletedAt(String completedAt) { this.completedAt = completedAt; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public String getSubjectId() { return subjectId; }
    public void setSubjectId(String subjectId) { this.subjectId = subjectId; }

    public String getProgramId() { return programId; }
    public void setProgramId(String programId) { this.programId = programId; }

    public List<Object> getAttachments() { return attachments; }
    public void setAttachments(List<Object> attachments) { this.attachments = attachments; }

    public List<String> getSharedWith() { return sharedWith; }
    public void setSharedWith(List<String> sharedWith) { this.sharedWith = sharedWith; }

    public boolean isExam() {
        return (category != null && category.equalsIgnoreCase("Examen")) ||
               (title != null && title.toLowerCase().contains("examen"));
    }
}
