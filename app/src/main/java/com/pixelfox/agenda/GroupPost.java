package com.pixelfox.agenda;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@com.google.firebase.firestore.IgnoreExtraProperties
public class GroupPost implements Serializable {
    public enum Type { ANNOUNCEMENT, NOTE, TASK, POLL }

    private String id;
    private String authorName;
    private String authorId;
    private String authorPhotoUrl;
    private String content;
    private long timestamp;
    private Type type;
    private String title;
    
    // Para encuestas
    private List<String> pollOptions = new ArrayList<>();
    private Map<String, List<String>> pollVotes = new HashMap<>(); 
    private long expiryTimestamp;

    // Para Tareas/Eventos
    private String taskDate;
    private String taskEndDate; // Añadido para eventos de varios días
    private String taskTime;
    private String taskStartTime;
    private String taskEndTime;
    private boolean taskAllDay;
    private String taskCategory;
    private String taskLocation;
    private String taskRepeat;
    private int taskRepeatCount;
    private String taskRepeatEndDate;
    private List<Integer> taskDaysOfWeek = new ArrayList<>();
    private List<Integer> taskAlerts = new ArrayList<>();
    private boolean urgent;

    // Mapa de reacciones: "like" -> lista de UIDs de usuarios
    private Map<String, List<String>> reactions = new HashMap<>();

    public GroupPost() {}

    public GroupPost(String authorName, String authorId, String authorPhotoUrl, String content, Type type) {
        this.id = UUID.randomUUID().toString();
        this.authorName = authorName;
        this.authorId = authorId;
        this.authorPhotoUrl = authorPhotoUrl;
        this.content = content;
        this.type = type;
        this.timestamp = System.currentTimeMillis();
        this.reactions = new HashMap<>();
        this.pollOptions = new ArrayList<>();
        this.pollVotes = new HashMap<>();
        this.taskAlerts = new ArrayList<>();
        this.taskDaysOfWeek = new ArrayList<>();
    }

    // Getters and Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public String getAuthorId() { return authorId; }
    public void setAuthorId(String authorId) { this.authorId = authorId; }
    public String getAuthorPhotoUrl() { return authorPhotoUrl; }
    public void setAuthorPhotoUrl(String authorPhotoUrl) { this.authorPhotoUrl = authorPhotoUrl; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public long getTimestamp() { 
        return timestamp == 0 ? System.currentTimeMillis() : timestamp; 
    }
    public void setTimestamp(Object obj) { 
        this.timestamp = convertToMillis(obj); 
    }
    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    
    public List<String> getPollOptions() { return pollOptions; }
    public void setPollOptions(List<String> pollOptions) { this.pollOptions = pollOptions; }
    public Map<String, List<String>> getPollVotes() { 
        if (pollVotes == null) pollVotes = new HashMap<>();
        return pollVotes; 
    }
    public void setPollVotes(Map<String, List<String>> pollVotes) { this.pollVotes = pollVotes; }
    public long getExpiryTimestamp() { return expiryTimestamp; }
    public void setExpiryTimestamp(Object obj) { this.expiryTimestamp = convertToMillis(obj); }

    public String getTaskDate() { return taskDate; }
    public void setTaskDate(String taskDate) { this.taskDate = taskDate; }
    public String getTaskEndDate() { return taskEndDate; }
    public void setTaskEndDate(String taskEndDate) { this.taskEndDate = taskEndDate; }
    public String getTaskTime() { return taskTime; }
    public void setTaskTime(String taskTime) { this.taskTime = taskTime; }
    
    public String getTaskStartTime() { return taskStartTime; }
    public void setTaskStartTime(String taskStartTime) { this.taskStartTime = taskStartTime; }
    public String getTaskEndTime() { return taskEndTime; }
    public void setTaskEndTime(String taskEndTime) { this.taskEndTime = taskEndTime; }
    public boolean isTaskAllDay() { return taskAllDay; }
    public void setTaskAllDay(boolean taskAllDay) { this.taskAllDay = taskAllDay; }

    public String getTaskCategory() { return taskCategory; }
    public void setTaskCategory(String taskCategory) { this.taskCategory = taskCategory; }
    public String getTaskLocation() { return taskLocation; }
    public void setTaskLocation(String taskLocation) { this.taskLocation = taskLocation; }
    public String getTaskRepeat() { return taskRepeat; }
    public void setTaskRepeat(String taskRepeat) { this.taskRepeat = taskRepeat; }
    
    public int getTaskRepeatCount() { return taskRepeatCount; }
    public void setTaskRepeatCount(int taskRepeatCount) { this.taskRepeatCount = taskRepeatCount; }
    public String getTaskRepeatEndDate() { return taskRepeatEndDate; }
    public void setTaskRepeatEndDate(String taskRepeatEndDate) { this.taskRepeatEndDate = taskRepeatEndDate; }
    
    public List<Integer> getTaskDaysOfWeek() { return taskDaysOfWeek; }
    public void setTaskDaysOfWeek(List<?> days) { 
        this.taskDaysOfWeek = new ArrayList<>();
        if (days == null) return;
        for (Object o : days) {
            if (o instanceof Number) this.taskDaysOfWeek.add(((Number) o).intValue());
            else if (o instanceof String) {
                try { this.taskDaysOfWeek.add(Integer.parseInt((String)o)); } catch (Exception ignored) {}
            }
        }
    }

    public List<Integer> getTaskAlerts() { return taskAlerts; }
    public void setTaskAlerts(List<?> alerts) { 
        this.taskAlerts = new ArrayList<>();
        if (alerts == null) return;
        for (Object o : alerts) {
            if (o instanceof Number) {
                this.taskAlerts.add(((Number) o).intValue());
            } else if (o instanceof String) {
                String s = (String) o;
                try {
                    if (s.contains(" ")) this.taskAlerts.add(Integer.parseInt(s.split(" ")[0]));
                    else this.taskAlerts.add(Integer.parseInt(s));
                } catch (Exception ignored) {}
            }
        }
    }
    
    public boolean isUrgent() { return urgent; }
    public void setUrgent(boolean urgent) { this.urgent = urgent; }

    public Map<String, List<String>> getReactions() { 
        if (reactions == null) reactions = new HashMap<>();
        return reactions; 
    }
    public void setReactions(Map<String, List<String>> reactions) { this.reactions = reactions; }

    private long convertToMillis(Object obj) {
        if (obj == null) return 0;
        if (obj instanceof Number) return ((Number) obj).longValue();
        if (obj instanceof com.google.firebase.Timestamp) return ((com.google.firebase.Timestamp) obj).toDate().getTime();
        if (obj instanceof java.util.Date) return ((java.util.Date) obj).getTime();
        if (obj instanceof String) {
            String s = (String) obj;
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException e) {
                String clean = s.replace("Z", "").replace("T", " ");
                if (clean.contains(".")) clean = clean.split("\\.")[0];
                clean = clean.trim();
                String[] patterns = {"yyyy-MM-dd HH:mm:ss", "dd/MM/yyyy HH:mm:ss", "yyyy-MM-dd", "dd/MM/yyyy"};
                for (String pattern : patterns) {
                    try {
                        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(pattern, java.util.Locale.US);
                        java.util.Date d = sdf.parse(clean);
                        if (d != null) return d.getTime();
                    } catch (Exception ignored) {}
                }
            }
        }
        return 0;
    }
}
