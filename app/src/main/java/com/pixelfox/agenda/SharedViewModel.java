package com.pixelfox.agenda;

import android.net.Uri;
import android.util.SparseArray;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.Calendar;
import java.util.List;

public class SharedViewModel extends ViewModel {
    private final MutableLiveData<Uri> profileImageUri = new MutableLiveData<>();
    
    // Caché de datos para navegación fluida
    private final MutableLiveData<List<Reminder>> cachedTasks = new MutableLiveData<>();
    private final MutableLiveData<List<Note>> cachedNotes = new MutableLiveData<>();
    private final MutableLiveData<List<ClassItem>> cachedClasses = new MutableLiveData<>();
    
    // Caché de meses pre-calculados para el calendario
    private final SparseArray<List<CalendarDay>> calendarMonthsCache = new SparseArray<>();

    // Variables para el saludo persistente por sesión
    private String currentGreeting = null;
    private int greetingDay = -1;
    private String lastLocaleTag = null;

    // Flags para control de mensajes de sincronización y red
    private boolean initialSyncShown = false;
    private Boolean lastNetworkAvailable = null;

    // Estado del MotionLayout del Home
    private float homeMotionProgress = 0f;
    
    // Control de flujo del tour
    private final MutableLiveData<Boolean> mainTourFinished = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> isAnyTourActive = new MutableLiveData<>(false);
    
    // Eventos para el FAB unificado (Contador para evitar eventos duplicados al navegar)
    private final MutableLiveData<Integer> fabClickCount = new MutableLiveData<>(0);
    
    private Calendar selectedDate = null;
    private Integer calendarPosition = null;

    public LiveData<List<Reminder>> getCachedTasks() { return cachedTasks; }
    public void setCachedTasks(List<Reminder> tasks) { cachedTasks.setValue(tasks); }

    public LiveData<List<Note>> getCachedNotes() { return cachedNotes; }
    public void setCachedNotes(List<Note> notes) { cachedNotes.setValue(notes); }

    public LiveData<List<ClassItem>> getCachedClasses() { return cachedClasses; }
    public void setCachedClasses(List<ClassItem> classes) { cachedClasses.setValue(classes); }

    public LiveData<Integer> getFabClickCount() {
        return fabClickCount;
    }

    public void triggerFabClick() {
        Integer current = fabClickCount.getValue();
        fabClickCount.setValue(current != null ? current + 1 : 1);
    }

    public LiveData<Boolean> getIsAnyTourActive() {
        return isAnyTourActive;
    }

    public void setIsAnyTourActive(boolean active) {
        isAnyTourActive.setValue(active);
    }

    public LiveData<Uri> getProfileImageUri() {
        return profileImageUri;
    }

    public void setProfileImageUri(Uri uri) {
        profileImageUri.setValue(uri);
    }

    public Calendar getSelectedDate() {
        return selectedDate;
    }

    public void setSelectedDate(Calendar date) {
        this.selectedDate = date;
    }

    public Integer getCalendarPosition() {
        return calendarPosition;
    }

    public void setCalendarPosition(Integer position) {
        this.calendarPosition = position;
    }

    public String getCurrentGreeting() {
        return currentGreeting;
    }

    public void setCurrentGreeting(String greeting) {
        this.currentGreeting = greeting;
    }

    public int getGreetingDay() {
        return greetingDay;
    }

    public void setGreetingDay(int day) {
        this.greetingDay = day;
    }

    public String getLastLocaleTag() {
        return lastLocaleTag;
    }

    public void setLastLocaleTag(String localeTag) {
        this.lastLocaleTag = localeTag;
    }

    public boolean isInitialSyncShown() {
        return initialSyncShown;
    }

    public void setInitialSyncShown(boolean initialSyncShown) {
        this.initialSyncShown = initialSyncShown;
    }

    public Boolean getLastNetworkAvailable() {
        return lastNetworkAvailable;
    }

    public void setLastNetworkAvailable(Boolean lastNetworkAvailable) {
        this.lastNetworkAvailable = lastNetworkAvailable;
    }

    public float getHomeMotionProgress() {
        return homeMotionProgress;
    }

    public void setHomeMotionProgress(float progress) {
        this.homeMotionProgress = progress;
    }

    public LiveData<Boolean> getMainTourFinished() {
        return mainTourFinished;
    }

    public void setMainTourFinished(boolean finished) {
        mainTourFinished.setValue(finished);
    }

    public synchronized List<CalendarDay> getMonthFromCache(int position) {
        return calendarMonthsCache.get(position);
    }

    public synchronized void setMonthInCache(int position, List<CalendarDay> days) {
        calendarMonthsCache.put(position, days);
    }

    public synchronized void setFullCalendarCache(SparseArray<List<CalendarDay>> cache) {
        if (cache == null) return;
        for (int i = 0; i < cache.size(); i++) {
            calendarMonthsCache.put(cache.keyAt(i), cache.valueAt(i));
        }
    }

    public synchronized SparseArray<List<CalendarDay>> getFullCalendarCache() {
        SparseArray<List<CalendarDay>> clone = new SparseArray<>();
        for (int i = 0; i < calendarMonthsCache.size(); i++) {
            clone.put(calendarMonthsCache.keyAt(i), calendarMonthsCache.valueAt(i));
        }
        return clone;
    }

    public synchronized void clearCalendarCache() {
        calendarMonthsCache.clear();
    }

    public synchronized boolean isMonthCached(int position) {
        return calendarMonthsCache.get(position) != null;
    }
}
