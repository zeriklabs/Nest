package com.pixelfox.agenda;

import java.io.Serializable;
import java.util.List;

public class BackupData implements Serializable {
    private List<Note> notes;
    private List<Reminder> reminders;
    private List<ClassItem> schedule;

    public BackupData(List<Note> notes, List<Reminder> reminders, List<ClassItem> schedule) {
        this.notes = notes;
        this.reminders = reminders;
        this.schedule = schedule;
    }

    public List<Note> getNotes() {
        return notes;
    }

    public void setNotes(List<Note> notes) {
        this.notes = notes;
    }

    public List<Reminder> getReminders() {
        return reminders;
    }

    public void setReminders(List<Reminder> reminders) {
        this.reminders = reminders;
    }

    public List<ClassItem> getSchedule() {
        return schedule;
    }

    public void setSchedule(List<ClassItem> schedule) {
        this.schedule = schedule;
    }
}
