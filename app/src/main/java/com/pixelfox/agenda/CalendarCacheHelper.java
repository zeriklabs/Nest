package com.pixelfox.agenda;

import android.content.Context;
import android.util.Log;
import android.util.SparseArray;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;

public class CalendarCacheHelper {
    private static final String TAG = "CalendarCacheHelper";
    private static final String CACHE_FILE_NAME = "calendar_days_cache.dat";
    private static final String PREFS_NAME = "CalendarCachePrefs";
    private static final String KEY_CACHE_VERSION = "cache_version";
    private static final String KEY_DATA_VERSION = "data_version";

    public static void saveDataVersion(Context context) {
        long currentVersion = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_DATA_VERSION, 0);
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_DATA_VERSION, currentVersion + 1)
                .apply();
    }

    public static boolean isCacheValid(Context context) {
        long dataVersion = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_DATA_VERSION, 0);
        long cacheVersion = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_CACHE_VERSION, -1);
        
        File file = new File(context.getCacheDir(), CACHE_FILE_NAME);
        return file.exists() && dataVersion == cacheVersion;
    }

    public static void saveCacheToDisk(Context context, SparseArray<List<CalendarDay>> cache) {
        new Thread(() -> {
            try {
                File file = new File(context.getCacheDir(), CACHE_FILE_NAME);
                try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(file))) {
                    // Convert SparseArray to a simple Map or similar for serialization if needed,
                    // but SparseArray isn't serializable. Let's use a HashMap for the file.
                    java.util.HashMap<Integer, List<CalendarDay>> serializableMap = new java.util.HashMap<>();
                    for (int i = 0; i < cache.size(); i++) {
                        serializableMap.put(cache.keyAt(i), cache.valueAt(i));
                    }
                    oos.writeObject(serializableMap);
                }
                
                long dataVersion = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getLong(KEY_DATA_VERSION, 0);
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putLong(KEY_CACHE_VERSION, dataVersion)
                        .apply();
                
                Log.d(TAG, "Caché de calendario guardada en disco");
            } catch (Exception e) {
                Log.e(TAG, "Error guardando caché en disco", e);
            }
        }).start();
    }

    @SuppressWarnings("unchecked")
    public static SparseArray<List<CalendarDay>> loadCacheFromDisk(Context context) {
        try {
            File file = new File(context.getCacheDir(), CACHE_FILE_NAME);
            if (!file.exists()) return null;

            try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(file))) {
                java.util.HashMap<Integer, List<CalendarDay>> map = 
                        (java.util.HashMap<Integer, List<CalendarDay>>) ois.readObject();
                
                SparseArray<List<CalendarDay>> sparseArray = new SparseArray<>();
                for (java.util.Map.Entry<Integer, List<CalendarDay>> entry : map.entrySet()) {
                    sparseArray.put(entry.getKey(), entry.getValue());
                }
                return sparseArray;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error cargando caché desde disco", e);
            return null;
        }
    }
    
    public static void clearDiskCache(Context context) {
        File file = new File(context.getCacheDir(), CACHE_FILE_NAME);
        if (file.exists()) file.delete();
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply();
    }
}
