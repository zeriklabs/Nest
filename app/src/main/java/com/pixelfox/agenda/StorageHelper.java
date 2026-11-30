package com.pixelfox.agenda;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.WriteBatch;
import com.pixelfox.agenda.utils.SyncManager;

import android.view.View;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.animation.AccelerateDecelerateInterpolator;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.pixelfox.agenda.utils.LocaleHelper;

public class StorageHelper {

    private static final String TAG = "StorageHelper";
    public static final String PREFS_NAME = "AgendaPrefs";
    public static final String KEY_TASKS = "TaskList";
    public static final String KEY_CLASSES = "ClassList";

    public static final String KEY_NOTES = "NotesList";
    public static final String KEY_NOTIFICATIONS = "NotificationsList";
    public static final String USERNAME_KEY = "username";
    public static final String PROFILE_IMAGE_URI_KEY = "profile_image_uri";
    public static final String PHOTO_URL_KEY = "photoUrl";
    public static final String TOUR_SHOWN_KEY = "tour_shown";
    public static final String TOUR_HOME_SHOWN_KEY = "tour_home_shown";
    public static final String TOUR_TASKS_SHOWN_KEY = "tour_tasks_shown";
    public static final String TOUR_SCHEDULE_SHOWN_KEY = "tour_schedule_shown";
    public static final String TOUR_NOTES_SHOWN_KEY = "tour_notes_shown";
    public static final String TOUR_GROUPS_SHOWN_KEY = "tour_groups_shown";
    private static final String KEY_PAUSE_UNTIL = "PauseUntil";
    public static final String ACTION_DATA_RESTORED = "com.pixelfox.agenda.ACTION_DATA_RESTORED";
    public static final String ACTION_NOTIFICATION_ADDED = "com.pixelfox.agenda.ACTION_NOTIFICATION_ADDED";
    
    public static boolean isRestoring = false;
    private static final Gson gson = new Gson();
    private static final Set<String> locallySentPostIds = new HashSet<>();

    // Memoria caché para acceso instantáneo
    private static List<Reminder> memoryTasks = null;
    private static List<Note> memoryNotes = null;
    private static List<ClassItem> memoryClasses = null;

    public static List<Reminder> getMemoryTasks() { return memoryTasks; }
    public static List<Note> getMemoryNotes() { return memoryNotes; }
    public static List<ClassItem> getMemoryClasses() { return memoryClasses; }

    public interface SyncProgressListener {
        void onProgress(String status, int progress);
        void onFinished();
        void onError(String error);
    }
    
    public interface RealTimeSyncListener {
        void onDataChanged();
    }

    public static class SyncRegistration implements ListenerRegistration {
        private final List<ListenerRegistration> regs = new ArrayList<>();
        public void add(ListenerRegistration r) { if (r != null) regs.add(r); }
        @Override public void remove() { for (ListenerRegistration r : regs) r.remove(); }
    }

    public static void registerLocallySentPost(String postId) {
        if (postId != null) locallySentPostIds.add(postId);
    }

    public static boolean isPostLocallySent(String postId) {
        return postId != null && locallySentPostIds.contains(postId);
    }

    public static void notifyDataRestored(Context context) {
        Intent intent = new Intent(ACTION_DATA_RESTORED);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
        
        RemindersWidgetProvider.refresh(context);
        TaskWidgetProvider.sendRefreshBroadcast(context);
    }

    // --- SINCRONIZACIÓN ---
    public static ListenerRegistration startRealTimeSync(Context context, RealTimeSyncListener listener) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return null;
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userDoc = db.collection("users").document(user.getUid());

        SyncRegistration multiReg = new SyncRegistration();

        // 1. Listen to Reminders subcollection
        final boolean[] firstReminders = {true};
        multiReg.add(userDoc.collection("reminders").addSnapshotListener((snapshot, e) -> {
            if (e != null) { Log.e(TAG, "Error en reminders listener: " + e.getMessage()); return; }
            if (snapshot == null || isRestoring) return;
            if (snapshot.getMetadata().hasPendingWrites()) return;
            List<Reminder> list = snapshot.toObjects(Reminder.class);
            boolean changed = saveTasksLocally(context, list);
            if ((changed || firstReminders[0]) && listener != null) {
                firstReminders[0] = false;
                listener.onDataChanged();
            }
        }));

        // 2. Listen to Notes subcollection
        multiReg.add(userDoc.collection("notes").addSnapshotListener((snapshot, e) -> {
            if (e != null) { Log.e(TAG, "Error en notes listener: " + e.getMessage()); return; }
            if (snapshot == null || isRestoring) return;
            if (snapshot.getMetadata().hasPendingWrites()) return;
            List<Note> list = snapshot.toObjects(Note.class);
            if (saveNotesLocally(context, list) && listener != null) {
                listener.onDataChanged();
            }
        }));

        // 3. Listen to Schedule subcollection
        multiReg.add(userDoc.collection("schedule").addSnapshotListener((snapshot, e) -> {
            if (e != null) { Log.e(TAG, "Error en schedule listener: " + e.getMessage()); return; }
            if (snapshot == null || isRestoring) return;
            if (snapshot.getMetadata().hasPendingWrites()) return;
            List<ClassItem> list = snapshot.toObjects(ClassItem.class);
            if (list != null) {
                boolean migrated = false;
                for (ClassItem item : list) {
                    if (item.hasLegacyData()) {
                        item.migrateToSessions();
                        migrated = true;
                    }
                }
                if (migrated) saveClasses(context, list);
            }
            if (saveClassesLocally(context, list) && listener != null) {
                listener.onDataChanged();
            }
        }));

        // 4. Listen to user document for PauseUntil
        multiReg.add(userDoc.addSnapshotListener((snapshot, e) -> {
            if (e != null) { Log.e(TAG, "Error en user doc listener: " + e.getMessage()); return; }
            if (snapshot == null || isRestoring) return;
            if (snapshot.getMetadata().hasPendingWrites()) return;
            
            if (snapshot.contains("inviteCount")) {
                Long countLong = snapshot.getLong("inviteCount");
                int count = countLong != null ? countLong.intValue() : 0;
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt("invite_count_cached", count).apply();
                GreetingWidgetProvider.sendRefreshBroadcast(context);
            }

            String cloudPauseUntil = snapshot.getString(KEY_PAUSE_UNTIL);
            String localPauseUntil = getPauseUntil(context);
            
            if (cloudPauseUntil != null && !cloudPauseUntil.equals(localPauseUntil)) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_PAUSE_UNTIL, cloudPauseUntil).apply();
                if (listener != null) listener.onDataChanged();
            } else if (cloudPauseUntil == null && localPauseUntil != null) {
                 context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(KEY_PAUSE_UNTIL).apply();
                 if (listener != null) listener.onDataChanged();
            }
        }));

        return multiReg;
    }

    public static boolean saveTasksLocally(Context context, List<Reminder> list) {
        List<Reminder> safeList = list != null ? list : new ArrayList<>();
        memoryTasks = safeList; // Actualizar memoria
        
        String newJson = gson.toJson(safeList);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String oldJson = prefs.getString(KEY_TASKS, "");
        
        if (newJson.equals(oldJson)) return false;

        // SOLO si el contenido cambió, invalidamos la caché del calendario
        CalendarCacheHelper.saveDataVersion(context);
        
        boolean saved = prefs.edit().putString(KEY_TASKS, newJson).commit();
        if (saved) {
            RemindersWidgetProvider.refresh(context);
            TaskWidgetProvider.sendRefreshBroadcast(context);
            GreetingWidgetProvider.sendRefreshBroadcast(context);
        }
        return saved;
    }

    public static boolean saveNotesLocally(Context context, List<Note> list) {
        List<Note> safeList = list != null ? list : new ArrayList<>();
        memoryNotes = safeList; // Actualizar memoria
        String newJson = gson.toJson(safeList);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String oldJson = prefs.getString(KEY_NOTES, "");
        if (newJson.equals(oldJson)) return false;
        return prefs.edit().putString(KEY_NOTES, newJson).commit();
    }

    public static boolean saveClassesLocally(Context context, List<ClassItem> list) {
        List<ClassItem> safeList = list != null ? list : new ArrayList<>();
        
        for (ClassItem item : safeList) {
            if (item.hasLegacyData()) item.migrateToSessions();
        }

        memoryClasses = safeList; // Actualizar memoria
        String newJson = gson.toJson(safeList);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String oldJson = prefs.getString(KEY_CLASSES, "");
        if (newJson.equals(oldJson)) return false;
        boolean saved = prefs.edit().putString(KEY_CLASSES, newJson).commit();
        if (saved) {
            CurrentClassWidgetProvider.sendRefreshBroadcast(context);
        }
        return saved;
    }

    public static void saveNotifications(Context context, List<AppNotification> notifications) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_NOTIFICATIONS, gson.toJson(notifications)).commit();
    }

    public static List<AppNotification> loadNotifications(Context context) {
        String json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_NOTIFICATIONS, null);
        if (json == null || json.equals("null")) return new ArrayList<>();
        try {
            return gson.fromJson(json, new TypeToken<ArrayList<AppNotification>>(){}.getType());
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static final String PREFS_DISMISSED_NOTIFS = "DismissedNotifsPrefs";
    public static final String KEY_DISMISSED_IDS = "dismissed_ids";

    public static void addDismissedNotificationId(Context context, String id) {
        if (id == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_DISMISSED_NOTIFS, Context.MODE_PRIVATE);
        Set<String> set = new HashSet<>(prefs.getStringSet(KEY_DISMISSED_IDS, new HashSet<>()));
        set.add(id);
        prefs.edit().putStringSet(KEY_DISMISSED_IDS, set).apply();
    }

    public static void removeDismissedNotificationId(Context context, String id) {
        if (id == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_DISMISSED_NOTIFS, Context.MODE_PRIVATE);
        Set<String> set = new HashSet<>(prefs.getStringSet(KEY_DISMISSED_IDS, new HashSet<>()));
        set.remove(id);
        prefs.edit().putStringSet(KEY_DISMISSED_IDS, set).apply();
    }

    public static boolean isNotificationDismissed(Context context, String id) {
        if (id == null) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_DISMISSED_NOTIFS, Context.MODE_PRIVATE);
        Set<String> set = prefs.getStringSet(KEY_DISMISSED_IDS, new HashSet<>());
        return set.contains(id);
    }

    public static synchronized void clearUpdateNotifications(Context context) {
        List<AppNotification> list = loadNotifications(context);
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).getType() == AppNotification.Type.APP_UPDATE) {
                list.remove(i);
                changed = true;
            }
        }
        if (changed) {
            saveNotifications(context, list);
        }
    }

    public synchronized static void addNotifications(Context context, List<AppNotification> newNotifications) {
        if (newNotifications == null || newNotifications.isEmpty()) return;
        
        List<AppNotification> list = loadNotifications(context);
        boolean addedAny = false;

        for (AppNotification notification : newNotifications) {
            if (isNotificationDismissed(context, notification.getId())) {
                continue; // Omitir notificaciones eliminadas por el usuario
            }
            boolean duplicate = false;
            for (AppNotification existing : list) {
                if (existing.getId().equals(notification.getId())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                list.add(0, notification);
                addedAny = true;
            }
        }

        if (addedAny) {
            // Ordenar por timestamp descendente para que los más nuevos estén arriba
            list.sort((n1, n2) -> Long.compare(n2.getTimestamp(), n1.getTimestamp()));
            
            if (list.size() > 50) {
                list = new ArrayList<>(list.subList(0, 50));
            }
            saveNotifications(context, list);
            
            Intent intent = new Intent(ACTION_NOTIFICATION_ADDED);
            intent.setPackage(context.getPackageName());
            context.sendBroadcast(intent);
        }
    }

    public synchronized static void addNotification(Context context, AppNotification notification) {
        List<AppNotification> list = new ArrayList<>();
        list.add(notification);
        addNotifications(context, list);
    }

    // --- CARGA DE DATOS ---
    public static void preloadData(Context context) {
        // Forzar la carga inicial en memoria
        loadTasks(context);
        loadNotes(context);
        loadClasses(context);
    }

    public static List<Reminder> loadTasks(Context context) {
        if (memoryTasks != null && !memoryTasks.isEmpty()) return memoryTasks;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_TASKS, null);
        if (json == null || json.equals("null")) {
            memoryTasks = new ArrayList<>();
            return memoryTasks;
        }
        try {
            List<Reminder> list = gson.fromJson(json, new TypeToken<ArrayList<Reminder>>(){}.getType());
            memoryTasks = list != null ? list : new ArrayList<>();
            return memoryTasks;
        } catch (Exception e) {
            Log.e(TAG, "Error cargando tareas: " + e.getMessage());
            memoryTasks = new ArrayList<>();
            return memoryTasks;
        }
    }

    public static List<Note> loadNotes(Context context) {
        if (memoryNotes != null && !memoryNotes.isEmpty()) return memoryNotes;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_NOTES, null);
        if (json == null || json.equals("null")) {
            memoryNotes = new ArrayList<>();
            return memoryNotes;
        }
        try {
            List<Note> list = gson.fromJson(json, new TypeToken<ArrayList<Note>>(){}.getType());
            memoryNotes = list != null ? list : new ArrayList<>();
            return memoryNotes;
        } catch (Exception e) {
            Log.e(TAG, "Error cargando notas: " + e.getMessage());
            memoryNotes = new ArrayList<>();
            return memoryNotes;
        }
    }

    public static List<ClassItem> loadClasses(Context context) {
        if (memoryClasses != null && !memoryClasses.isEmpty()) return memoryClasses;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_CLASSES, null);
        if (json == null || json.equals("null")) {
            memoryClasses = new ArrayList<>();
            return memoryClasses;
        }
        try {
            List<ClassItem> list = gson.fromJson(json, new TypeToken<ArrayList<ClassItem>>(){}.getType());
            if (list != null) {
                boolean migrated = false;
                for (ClassItem item : list) {
                    if (item.hasLegacyData()) {
                        item.migrateToSessions();
                        migrated = true;
                    }
                }
                if (migrated) {
                    saveClasses(context, list); // Guardar cambios migrados
                }
                memoryClasses = list;
                return memoryClasses;
            }
            memoryClasses = new ArrayList<>();
            return memoryClasses;
        } catch (Exception e) {
            Log.e(TAG, "Error cargando horario: " + e.getMessage());
            memoryClasses = new ArrayList<>();
            return memoryClasses;
        }
    }

    public static boolean hasLocalData(Context context) {
        return !loadTasks(context).isEmpty() || !loadNotes(context).isEmpty() || !loadClasses(context).isEmpty();
    }

    public static void clearLocalData(Context context) {
        Log.d(TAG, "Iniciando limpieza total de datos locales...");
        
        // 1. Bloquear cualquier intento de guardado posterior
        isRestoring = true; 

        // 2. Limpiar SharedPreferences principal de forma síncrona
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().commit(); 
        
        // 3. Limpiar otras SharedPreferences
        context.getSharedPreferences("hidden_users_prefs", Context.MODE_PRIVATE).edit().clear().commit();

        // 4. Limpiar caché en memoria
        memoryTasks = null;
        memoryNotes = null;
        memoryClasses = null;
        locallySentPostIds.clear();

        // 5. Borrar archivos de perfil locales
        File dir = context.getFilesDir();
        File[] files = dir.listFiles((d, name) -> name.startsWith("profile_"));
        if (files != null) {
            for (File f : files) {
                if (!f.delete()) Log.w(TAG, "No se pudo borrar archivo: " + f.getName());
            }
        }

        // 6. Limpiar persistencia de Firebase
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            // Terminar de forma asíncrona pero sin esperar en este hilo
            db.terminate().addOnCompleteListener(task -> {
                db.clearPersistence();
            });
        } catch (Exception e) {
            Log.e(TAG, "Error terminando Firestore: " + e.getMessage());
        }
        
        // 7. Notificar a widgets que los datos han sido borrados
        RemindersWidgetProvider.refresh(context);
        TaskWidgetProvider.sendRefreshBroadcast(context);
        
        Log.d(TAG, "Limpieza completada.");
    }

    // --- LÓGICA DE COMBINACIÓN (REAL MERGE ATÓMICO) ---
    public static void combineLocalWithCloud(Context context, List<Reminder> cloudTasks, List<Note> cloudNotes, List<ClassItem> cloudSchedule, String cloudPauseUntil) {
        isRestoring = true; // BLOQUEAR SINCRONIZACIÓN DURANTE EL MERGE
        Log.d(TAG, "Iniciando combinación de datos Local <-> Nube");

        try {
            // 1. Combinar Recordatorios
            List<Reminder> localTasks = loadTasks(context);
            Map<String, Reminder> taskMap = new HashMap<>();
            if (cloudTasks != null) for (Reminder r : cloudTasks) if (r != null && r.getId() != null) taskMap.put(r.getId(), r);
            for (Reminder r : localTasks) if (r != null && r.getId() != null) taskMap.put(r.getId(), r);
            List<Reminder> combinedTasks = new ArrayList<>(taskMap.values());
            saveTasksLocally(context, combinedTasks);

            // 2. Combinar Notas
            List<Note> localNotes = loadNotes(context);
            Map<String, Note> noteMap = new HashMap<>();
            if (cloudNotes != null) for (Note n : cloudNotes) if (n != null && n.getId() != null) noteMap.put(n.getId(), n);
            for (Note n : localNotes) if (n != null && n.getId() != null) noteMap.put(n.getId(), n);
            List<Note> combinedNotes = new ArrayList<>(noteMap.values());
            saveNotesLocally(context, combinedNotes);

            // 3. Combinar Horario
            List<ClassItem> localSchedule = loadClasses(context);
            Map<String, ClassItem> scheduleMap = new HashMap<>();
            if (cloudSchedule != null) for (ClassItem c : cloudSchedule) if (c != null && c.getId() != null) scheduleMap.put(c.getId(), c);
            for (ClassItem c : localSchedule) if (c != null && c.getId() != null) scheduleMap.put(c.getId(), c);
            List<ClassItem> combinedSchedule = new ArrayList<>(scheduleMap.values());
            saveClassesLocally(context, combinedSchedule);

            // 4. Combinar PauseUntil
            if (cloudPauseUntil != null) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_PAUSE_UNTIL, cloudPauseUntil).apply();
            }

            // 5. ESCRITURA EN LA NUBE
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            saveTasks(context, combinedTasks);
            saveNotes(context, combinedNotes);
            saveClasses(context, combinedSchedule);
            
            String localPauseUntil = getPauseUntil(context);
            if (cloudPauseUntil == null && localPauseUntil != null) {
                updatePauseUntilInCloud(localPauseUntil);
            }
        }
        } catch (Exception e) {
            Log.e(TAG, "Error crítico durante la combinación de datos: " + e.getMessage());
        } finally {
            isRestoring = false;
            notifyDataRestored(context);
        }
    }

    // --- GUARDADO COMPLETO ---
    public static void saveTasks(Context context, List<Reminder> list) {
        // 1. Cancelar todas las alarmas actuales antes de actualizar la lista
        AlarmHelper alarmHelper = new AlarmHelper(context);
        List<Reminder> currentTasks = loadTasks(context);
        for (Reminder r : currentTasks) {
            alarmHelper.cancelAlarm(r);
        }

        // 2. Guardar y programar las nuevas
        saveTasksLocally(context, list);
        if (list != null) {
            for (Reminder r : list) {
                if (!r.isDone()) {
                    alarmHelper.setAlarms(r);
                }
            }
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            CollectionReference coll = db.collection("users").document(user.getUid()).collection("reminders");
            coll.get().addOnSuccessListener(snapshot -> {
                WriteBatch batch = db.batch();
                Set<String> newIds = new HashSet<>();
                if (list != null) {
                    for (Reminder r : list) {
                        if (r.getId() != null) {
                            newIds.add(r.getId());
                            batch.set(coll.document(r.getId()), r);
                        }
                    }
                }
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    if (!newIds.contains(doc.getId())) batch.delete(doc.getReference());
                }
                batch.commit();
            });
        }
        notifyDataRestored(context);
    }

    public static void saveNotes(Context context, List<Note> list) {
        saveNotesLocally(context, list);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            CollectionReference coll = db.collection("users").document(user.getUid()).collection("notes");
            coll.get().addOnSuccessListener(snapshot -> {
                WriteBatch batch = db.batch();
                Set<String> newIds = new HashSet<>();
                if (list != null) {
                    for (Note n : list) {
                        if (n.getId() != null) {
                            newIds.add(n.getId());
                            batch.set(coll.document(n.getId()), n);
                        }
                    }
                }
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    if (!newIds.contains(doc.getId())) batch.delete(doc.getReference());
                }
                batch.commit();
            });
        }
        notifyDataRestored(context);
    }

    public static void saveClasses(Context context, List<ClassItem> list) {
        if (list != null) {
            for (ClassItem item : list) {
                if (item.hasLegacyData()) item.migrateToSessions();
            }
        }

        // 1. Cancelar todas las alarmas actuales antes de actualizar la lista
        new ScheduleAlarmHelper(context).cancelAllClassAlarms();

        // 2. Guardar y programar las nuevas
        saveClassesLocally(context, list);
        new ScheduleAlarmHelper(context).scheduleAllClassAlarms();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            CollectionReference coll = db.collection("users").document(user.getUid()).collection("schedule");
            coll.get().addOnSuccessListener(snapshot -> {
                WriteBatch batch = db.batch();
                Set<String> newIds = new HashSet<>();
                if (list != null) {
                    for (ClassItem c : list) {
                        if (c.getId() != null) {
                            newIds.add(c.getId());
                            batch.set(coll.document(c.getId()), c);
                        }
                    }
                }
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    if (!newIds.contains(doc.getId())) batch.delete(doc.getReference());
                }
                batch.commit();
            });
        }
        notifyDataRestored(context);
    }

    public static void updateUserProfileInCloud(String username, String email, String photoUrl) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        Map<String, Object> p = new HashMap<>();
        p.put("username", username);
        p.put("userIdentifier", getUserIdentifier(user.getUid()));
        if (email != null && !email.isEmpty()) p.put("email", email);
        if (photoUrl != null && !photoUrl.isEmpty()) p.put("photoUrl", photoUrl);
        
        // Campo obligatorio para cumplimiento de políticas de Google Play
        p.put("isBanned", false); 

        DocumentReference userDoc = FirebaseFirestore.getInstance().collection("users").document(user.getUid());
        userDoc.get().addOnSuccessListener(doc -> {
            if (doc != null && !doc.contains("inviteCount")) {
                p.put("inviteCount", 0);
            }
            userDoc.set(p, SetOptions.merge());
        }).addOnFailureListener(e -> userDoc.set(p, SetOptions.merge()));
    }

    public static void updateTourStatusInCloud(String tourKey, boolean shown) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        Log.d(TAG, "Updating tour status in cloud: " + tourKey + " = " + shown);

        // Se guarda en una subcolección del usuario para aislamiento
        Map<String, Object> tourUpdate = new HashMap<>();
        tourUpdate.put(tourKey, shown);

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(user.getUid())
                .collection("tours").document("status")
                .set(tourUpdate, SetOptions.merge())
                .addOnSuccessListener(aVoid -> Log.d(TAG, "Tour status updated successfully in subcollection"))
                .addOnFailureListener(e -> Log.e(TAG, "Error updating tour status: " + e.getMessage()));

        // Limpieza: Borrar el campo antiguo del documento raíz si existe
        db.collection("users").document(user.getUid()).update("tours." + tourKey, FieldValue.delete());
    }

    public static void syncTourStatusFromCloud(Context context, DocumentSnapshot document) {
        if (document == null || !document.exists()) return;
        
        Map<String, Object> data = document.getData();
        if (data == null) return;

        SharedPreferences.Editor editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        String[] tourKeys = {TOUR_SHOWN_KEY, TOUR_HOME_SHOWN_KEY, TOUR_TASKS_SHOWN_KEY, 
                           TOUR_SCHEDULE_SHOWN_KEY, TOUR_NOTES_SHOWN_KEY, TOUR_GROUPS_SHOWN_KEY};

        // 1. Intentar leer campos (funciona tanto para el documento status de la subcolección como para el documento de usuario plano)
        boolean foundAny = false;
        for (String key : tourKeys) {
            Object val = data.get(key);
            if (val instanceof Boolean) {
                editor.putBoolean(key, (Boolean) val);
                foundAny = true;
            }
        }

        // 2. Retrocompatibilidad: Si no se encontró nada, intentar leer del mapa anidado "tours" (formato antiguo en doc de usuario)
        if (!foundAny) {
            if (data.containsKey("tours") && data.get("tours") instanceof Map) {
                Map<String, Object> toursMap = (Map<String, Object>) data.get("tours");
                for (String key : tourKeys) {
                    Object val = toursMap.get(key);
                    if (val instanceof Boolean) {
                        editor.putBoolean(key, (Boolean) val);
                    }
                }
            }
            // 3. Campos planos "tours.key"
            for (String key : tourKeys) {
                String flatKey = "tours." + key;
                Object val = data.get(flatKey);
                if (val instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) val);
                }
            }
        }
        
        editor.apply();
    }

    public static String getPauseUntil(Context context) { return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_PAUSE_UNTIL, null); }
    
    public static void savePauseUntil(Context context, String date) { 
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_PAUSE_UNTIL, date).apply(); 
        updatePauseUntilInCloud(date);
    }

    public static void updatePauseUntilInCloud(String date) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        Map<String, Object> data = new HashMap<>();
        data.put(KEY_PAUSE_UNTIL, date);
        FirebaseFirestore.getInstance().collection("users").document(user.getUid()).set(data, SetOptions.merge());
    }

    public static String getDayName(Calendar cal) {
        return getSpanishDayName(cal);
    }

    public static String getSpanishDayName(int dayIndex) {
        switch (dayIndex) {
            case 0: return "Lunes";
            case 1: return "Martes";
            case 2: return "Miércoles";
            case 3: return "Jueves";
            case 4: return "Viernes";
            case 5: return "Sábado";
            case 6: return "Domingo";
            default: return "";
        }
    }

    public static String getSpanishDayName(Calendar cal) {
        int d = cal.get(Calendar.DAY_OF_WEEK);
        switch (d) {
            case Calendar.MONDAY: return "Lunes";
            case Calendar.TUESDAY: return "Martes";
            case Calendar.WEDNESDAY: return "Miércoles";
            case Calendar.THURSDAY: return "Jueves";
            case Calendar.FRIDAY: return "Viernes";
            case Calendar.SATURDAY: return "Sábado";
            case Calendar.SUNDAY: return "Domingo";
            default: return "";
        }
    }

    public static String getLocalizedDayName(Context context, Calendar cal) {
        int d = cal.get(Calendar.DAY_OF_WEEK);
        String[] days = context.getResources().getStringArray(R.array.days_of_week);
        switch (d) {
            case Calendar.MONDAY: return days[0];
            case Calendar.TUESDAY: return days[1];
            case Calendar.WEDNESDAY: return days[2];
            case Calendar.THURSDAY: return days[3];
            case Calendar.FRIDAY: return days[4];
            case Calendar.SATURDAY: return days[5];
            case Calendar.SUNDAY: return days.length > 6 ? days[6] : days[0];
            default: return "";
        }
    }

    /**
     * Devuelve el índice del día (0-6) a partir de su nombre en español o inglés.
     * Útil para mapear datos guardados que pueden estar en distintos idiomas.
     */
    public static int getDayIndexRobust(String dayName) {
        if (dayName == null) return -1;
        String normalized = dayName.trim().toLowerCase()
                .replace("á", "a")
                .replace("é", "e")
                .replace("í", "i")
                .replace("ó", "o")
                .replace("ú", "u");

        String[] spanish = {"lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo"};
        String[] english = {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"};

        for (int i = 0; i < 7; i++) {
            if (spanish[i].equals(normalized) || english[i].equals(normalized)) return i;
        }
        return -1;
    }

    public static String getLocalizedDayName(Context context, String dayName) {
        int index = getDayIndexRobust(dayName);
        if (index == -1) return dayName;
        String[] days = context.getResources().getStringArray(R.array.days_of_week);
        if (days != null && index >= 0 && index < days.length) return days[index];
        return dayName;
    }

    public static String getLocalizedDayAbbreviation(Context context, String dayName) {
        int index = getDayIndexRobust(dayName);
        if (index == -1) {
            if (dayName == null || dayName.isEmpty()) return "";
            return dayName.substring(0, 1).toUpperCase();
        }
        
        int[] chipResIds = {
            R.string.monday_chip, R.string.tuesday_chip, R.string.wednesday_chip,
            R.string.thursday_chip, R.string.friday_chip, R.string.saturday_chip, R.string.sunday_chip
        };
        
        if (index >= 0 && index < chipResIds.length) return context.getString(chipResIds[index]);
        if (dayName == null || dayName.isEmpty()) return "";
        return dayName.substring(0, 1).toUpperCase();
    }

    public static String getInternalCategory(Context context, String localizedCategory) {
        if (localizedCategory.equals(context.getString(R.string.reminder_text))) return Reminder.CATEGORY_REMINDER;
        if (localizedCategory.equals(context.getString(R.string.task_label))) return Reminder.CATEGORY_TASK;
        if (localizedCategory.equals(context.getString(R.string.project_label))) return Reminder.CATEGORY_PROJECT;
        if (localizedCategory.equals(context.getString(R.string.exam_label)) || 
            localizedCategory.equals(context.getString(R.string.exams_label))) return Reminder.CATEGORY_EXAM;
        if (localizedCategory.equals(context.getString(R.string.event_label))) return Reminder.CATEGORY_EVENT;
        return Reminder.CATEGORY_TASK;
    }

    public static String getLocalizedCategory(Context context, String internalCategory) {
        if (internalCategory == null) return context.getString(R.string.task_label);
        switch (internalCategory) {
            case Reminder.CATEGORY_REMINDER: return context.getString(R.string.reminder_text);
            case Reminder.CATEGORY_TASK: return context.getString(R.string.task_label);
            case Reminder.CATEGORY_PROJECT: return context.getString(R.string.project_label);
            case Reminder.CATEGORY_EXAM: return context.getString(R.string.exam_label);
            case Reminder.CATEGORY_EVENT: return context.getString(R.string.event_label);
            default: return internalCategory;
        }
    }

    public static String getInternalRepetition(Context context, String localizedRepetition) {
        if (localizedRepetition.equals(context.getString(R.string.never_label))) return Reminder.REPEAT_NEVER;
        if (localizedRepetition.equals(context.getString(R.string.daily_label))) return Reminder.REPEAT_DAILY;
        if (localizedRepetition.equals(context.getString(R.string.weekly_label))) return Reminder.REPEAT_WEEKLY;
        if (localizedRepetition.equals(context.getString(R.string.monthly_label))) return Reminder.REPEAT_MONTHLY;
        if (localizedRepetition.equals(context.getString(R.string.yearly_label))) return Reminder.REPEAT_YEARLY;
        return Reminder.REPEAT_NEVER;
    }

    public static String getLocalizedRepetition(Context context, String internalRepetition) {
        if (internalRepetition == null) return context.getString(R.string.never_label);
        switch (internalRepetition) {
            case Reminder.REPEAT_NEVER: return context.getString(R.string.never_label);
            case Reminder.REPEAT_DAILY: return context.getString(R.string.daily_label);
            case Reminder.REPEAT_WEEKLY: return context.getString(R.string.weekly_label);
            case Reminder.REPEAT_MONTHLY: return context.getString(R.string.monthly_label);
            case Reminder.REPEAT_YEARLY: return context.getString(R.string.yearly_label);
            default: return internalRepetition;
        }
    }

    public static String getUserIdentifier(String uid) {
        if (uid == null || uid.isEmpty()) return "N-0000";
        // Generar un hash determinista de 4 dígitos basado en el UID
        int hash = Math.abs(uid.hashCode() % 10000);
        return String.format(Locale.US, "N-%04d", hash);
    }

    public static class NextClassResult {
        public ClassItem subject;
        public ClassItem.ScheduleSession session;
        public String date;

        public NextClassResult(ClassItem subject, ClassItem.ScheduleSession session, String date) {
            this.subject = subject;
            this.session = session;
            this.date = date;
        }
    }

    public static NextClassResult getNextClassInfo(Context context) {
        List<ClassItem> allSubjects = loadClasses(context);
        if (allSubjects == null || allSubjects.isEmpty()) return null;

        Calendar now = Calendar.getInstance();
        Locale appLocale = LocaleHelper.getAppLocale(context);
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", appLocale);
        SimpleDateFormat sdfTime = new SimpleDateFormat("HH:mm", appLocale);
        String today = sdfDate.format(now.getTime());
        String currentDayName = getDayName(now);
        String nowS = sdfTime.format(now.getTime());

        // 1. Check remaining classes today
        List<ClassItem.SessionInfo> todaySessions = new ArrayList<>();
        for (ClassItem subject : allSubjects) {
            for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                if (session.getDay() != null && getDayIndexRobust(session.getDay()) == getDayIndexRobust(currentDayName)) {
                    if (!session.isDiscarded(today)) {
                        todaySessions.add(new ClassItem.SessionInfo(subject, session));
                    }
                }
            }
        }
        todaySessions.sort(Comparator.comparing(s -> {
            String time = s.session.getStartTimeForDate(today);
            return time != null ? time : "00:00";
        }));

        for (ClassItem.SessionInfo info : todaySessions) {
            String start = info.session.getStartTimeForDate(today);
            if (start != null && nowS.compareTo(start) < 0) {
                return new NextClassResult(info.subject, info.session, today);
            }
        }

        // 2. Check future days (up to 7 days ahead)
        Calendar searchCal = (Calendar) now.clone();
        for (int d = 1; d <= 7; d++) {
            searchCal.add(Calendar.DAY_OF_YEAR, 1);
            String sDate = sdfDate.format(searchCal.getTime());
            String sDayName = getDayName(searchCal);

            List<ClassItem.SessionInfo> nextDaySessions = new ArrayList<>();
            for (ClassItem subject : allSubjects) {
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    if (session.getDay() != null && getDayIndexRobust(session.getDay()) == getDayIndexRobust(sDayName)) {
                        if (!session.isDiscarded(sDate)) {
                            nextDaySessions.add(new ClassItem.SessionInfo(subject, session));
                        }
                    }
                }
            }
            nextDaySessions.sort(Comparator.comparing(s -> {
                String time = s.session.getStartTimeForDate(sDate);
                return time != null ? time : "00:00";
            }));

            if (!nextDaySessions.isEmpty()) {
                ClassItem.SessionInfo first = nextDaySessions.get(0);
                return new NextClassResult(first.subject, first.session, sDate);
            }
        }

        return null;
    }

    public static ClassItem.SessionInfo getNextClass(Context context) {
        NextClassResult result = getNextClassInfo(context);
        return result != null ? new ClassItem.SessionInfo(result.subject, result.session) : null;
    }

    public static void downloadFullCloudData(Context context, SyncProgressListener listener) {
        if (SyncManager.isOfflineModeActive()) {
            Log.w(TAG, "Modo sin conexión activo. Omitiendo descarga de datos en la nube.");
            preloadData(context);
            if (listener != null) listener.onError("Modo sin conexión activo");
            return;
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            if (listener != null) listener.onError("No user logged in");
            return;
        }

        isRestoring = true;
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userDoc = db.collection("users").document(user.getUid());

        if (listener != null) listener.onProgress(context.getString(R.string.status_searching_cloud_data), 10);

        Task<DocumentSnapshot> userTask = userDoc.get();
        Task<QuerySnapshot> remindersTask = userDoc.collection("reminders").get();
        Task<QuerySnapshot> notesTask = userDoc.collection("notes").get();
        Task<QuerySnapshot> scheduleTask = userDoc.collection("schedule").get();
        Task<DocumentSnapshot> toursTask = userDoc.collection("tours").document("status").get();

        Tasks.whenAllComplete(userTask, remindersTask, notesTask, scheduleTask, toursTask).addOnCompleteListener(task -> {
            try {
                // 1. Sincronizar Tours
                try {
                    if (toursTask.isSuccessful()) {
                        syncTourStatusFromCloud(context, toursTask.getResult());
                    } else if (userTask.isSuccessful()) {
                        syncTourStatusFromCloud(context, userTask.getResult());
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error procesando Tours en la nube: " + e.getMessage());
                }

                if (listener != null) listener.onProgress(context.getString(R.string.status_downloading), 30);

                // 2. Procesar Datos Heredados (Legacy)
                try {
                    if (userTask.isSuccessful() && userTask.getResult() != null && userTask.getResult().exists()) {
                        DocumentSnapshot doc = userTask.getResult();
                        Map<String, Object> data = doc.getData();
                        if (data != null) {
                            if (data.containsKey("reminders")) saveTasksLocally(context, (List<Reminder>) data.get("reminders"));
                            if (data.containsKey("notes")) saveNotesLocally(context, (List<Note>) data.get("notes"));
                            if (data.containsKey("schedule")) saveClassesLocally(context, (List<ClassItem>) data.get("schedule"));
                            if (data.containsKey("PauseUntil")) savePauseUntil(context, doc.getString("PauseUntil"));
                            if (data.containsKey("inviteCount")) {
                                Long countLong = doc.getLong("inviteCount");
                                int count = countLong != null ? countLong.intValue() : 0;
                                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt("invite_count_cached", count).apply();
                            }
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error procesando datos heredados: " + e.getMessage());
                }

                if (listener != null) listener.onProgress(context.getString(R.string.status_writing_local_data), 50);

                // 3. Descargar de Subcolecciones de forma independiente y segura
                if (remindersTask.isSuccessful() && remindersTask.getResult() != null) {
                    try {
                        saveTasksLocally(context, remindersTask.getResult().toObjects(Reminder.class));
                        notifyDataRestored(context);
                    } catch (Exception e) {
                        Log.e(TAG, "Error al deserializar recordatorios de Firestore: " + e.getMessage());
                    }
                }

                if (listener != null) listener.onProgress(context.getString(R.string.status_restoring_db), 70);

                if (notesTask.isSuccessful() && notesTask.getResult() != null) {
                    try {
                        saveNotesLocally(context, notesTask.getResult().toObjects(Note.class));
                        notifyDataRestored(context);
                    } catch (Exception e) {
                        Log.e(TAG, "Error al deserializar notas de Firestore: " + e.getMessage());
                    }
                }
                
                if (scheduleTask.isSuccessful() && scheduleTask.getResult() != null) {
                    try {
                        saveClassesLocally(context, scheduleTask.getResult().toObjects(ClassItem.class));
                        notifyDataRestored(context);
                    } catch (Exception e) {
                        Log.e(TAG, "Error al deserializar horario de Firestore: " + e.getMessage());
                    }
                }

                if (listener != null) listener.onProgress(context.getString(R.string.status_finishing), 90);

                // 4. Finalizar
                isRestoring = false;
                if (listener != null) listener.onFinished();
                
            } catch (Exception e) {
                isRestoring = false;
                Log.e(TAG, "Error fatal en downloadFullCloudData: " + e.getMessage(), e);
                preloadData(context); // Cargar respaldo local garantizado
                SyncManager.handleSyncFailure(context, e.getLocalizedMessage(), e);
                if (listener != null) listener.onError(e.getMessage());
            }
        });
    }

    public static void uploadLocalDataToCloud(Context context) {
        saveTasks(context, loadTasks(context));
        saveNotes(context, loadNotes(context));
        saveClasses(context, loadClasses(context));
    }

    public static void discardClassForDate(Context context, String sessionId, String date) {
        if (sessionId == null || date == null) return;
        List<ClassItem> list = loadClasses(context);
        boolean modified = false;
        for (ClassItem subject : list) {
            if (subject.getSchedules() == null) continue;
            for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                if (sessionId.equals(session.getId())) {
                    session.addDiscardedDate(date);
                    modified = true;
                }
            }
        }
        if (modified) {
            saveClasses(context, list);
        }
    }

    public static void discardAllClassesForDate(Context context, String date, String day) {
        List<ClassItem> list = loadClasses(context);
        for (ClassItem subject : list) {
            for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                if (getDayIndexRobust(session.getDay()) == getDayIndexRobust(day)) {
                    session.addDiscardedDate(date);
                }
            }
        }
        saveClasses(context, list);
    }

    public static void startJumpingDots(View dialogView) {
        View dot1 = dialogView.findViewById(R.id.dot1);
        View dot2 = dialogView.findViewById(R.id.dot2);
        View dot3 = dialogView.findViewById(R.id.dot3);

        if (dot1 != null) animateDot(dot1, 0);
        if (dot2 != null) animateDot(dot2, 250);
        if (dot3 != null) animateDot(dot3, 500);
    }

    private static void animateDot(View dot, long delay) {
        ObjectAnimator animator = ObjectAnimator.ofFloat(dot, "translationY", 0, -10, 0);
        animator.setDuration(1000); // Aumentado de 500ms a 1000ms para un salto más calmado
        animator.setStartDelay(delay);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.start();
    }
}
