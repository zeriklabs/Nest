package com.pixelfox.agenda;

import android.graphics.Color;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.Exclude;
import com.google.firebase.firestore.IgnoreExtraProperties;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

@IgnoreExtraProperties
public class Note implements Serializable {
    private String id;
    private String text;
    private String title = "";
    private String author = "Anonymous";
    private String content;
    private String notebookId;
    private int pageType = 0;
    private String color; 
    private long timestamp;
    private Object createdAt;
    private Object updatedAt;

    public Note() {}

    public Note(String text, int color) {
        this.id = UUID.randomUUID().toString();
        this.text = text;
        this.color = String.valueOf(color);
        this.timestamp = System.currentTimeMillis();
        String iso = formatIsoDate(this.timestamp);
        this.updatedAt = iso;
        this.createdAt = iso;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getNotebookId() { return notebookId; }
    public void setNotebookId(String notebookId) { this.notebookId = notebookId; }

    public int getPageType() { return pageType; }
    public void setPageType(int pageType) { this.pageType = pageType; }

    @Exclude
    public int getColorInt() {
        if (color == null || color.isEmpty()) return 0;
        try {
            if (color.startsWith("#")) return Color.parseColor(color);
            return (int) Long.parseLong(color);
        } catch (Exception e) { return 0; }
    }

    @Exclude
    public void setColorInt(int color) { this.color = String.valueOf(color); }

    public String getColor() { return color; }

    public void setColor(String color) { this.color = color; }

    public long getTimestamp() {
        if (timestamp != 0) return timestamp;
        long ts = convertToMillis(updatedAt);
        if (ts != 0) return ts;
        return convertToMillis(createdAt);
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
        // Al establecer el timestamp (desde Android), sincronizamos updatedAt si es necesario
        if (this.updatedAt == null) {
            this.updatedAt = formatIsoDate(timestamp);
        }
    }

    public Object getCreatedAt() { return createdAt; }
    public void setCreatedAt(Object createdAt) { this.createdAt = createdAt; }

    public Object getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Object updatedAt) { 
        this.updatedAt = updatedAt;
        // Al recibir updatedAt de la nube, actualizamos el timestamp local para sorting
        long ts = convertToMillis(updatedAt);
        if (ts != 0) this.timestamp = ts;
    }

    private String formatIsoDate(long ts) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(new Date(ts));
        } catch (Exception e) { return null; }
    }

    private long convertToMillis(Object dateObj) {
        if (dateObj == null) return 0;
        if (dateObj instanceof Long) return (Long) dateObj;
        if (dateObj instanceof Timestamp) return ((Timestamp) dateObj).toDate().getTime();
        if (dateObj instanceof Date) return ((Date) dateObj).getTime();
        if (dateObj instanceof String) {
            String isoDate = (String) dateObj;
            String clean = isoDate.replace("Z", "").replace("T", " ");
            if (clean.contains(".")) clean = clean.split("\\.")[0];
            clean = clean.trim();
            String[] patterns = {"yyyy-MM-dd HH:mm:ss", "dd/MM/yyyy HH:mm:ss", "yyyy-MM-dd", "dd/MM/yyyy"};
            for (String pattern : patterns) {
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.US);
                    Date d = sdf.parse(clean);
                    if (d != null) return d.getTime();
                } catch (Exception ignored) {}
            }
        }
        return 0;
    }
}
