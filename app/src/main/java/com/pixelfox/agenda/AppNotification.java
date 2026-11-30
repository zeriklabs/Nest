package com.pixelfox.agenda;

import java.io.Serializable;
import java.util.UUID;

public class AppNotification implements Serializable {
    public enum Type { GROUP_POST, BAN_STATUS, APP_UPDATE, SYSTEM }

    private String id;
    private String title;
    private String message;
    private long timestamp;
    private Type type;
    private boolean isRead;
    private String extraData; // Por ejemplo, el groupId

    public AppNotification() {
        this.id = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
        this.isRead = false;
    }

    public AppNotification(String title, String message, Type type) {
        this();
        this.title = title;
        this.message = message;
        this.type = type;
    }

    // Getters y Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
    public Type getType() { 
        return type != null ? type : Type.SYSTEM; 
    }
    public void setType(Type type) { this.type = type; }
    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { isRead = read; }
    public String getExtraData() { return extraData; }
    public void setExtraData(String extraData) { this.extraData = extraData; }
}
