package com.pixelfox.agenda;

import android.app.NotificationChannel;
import android.app.NotificationChannelGroup;
import android.app.NotificationManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;

import org.json.JSONException;
import org.json.JSONObject;

public class NotificationHelper extends ContextWrapper {

    private static final String TAG = "NotificationHelper";
    
    // Configuración para Notificaciones Push (inyectada vía secrets.properties -> BuildConfig)
    private static final String SERVER_URL = BuildConfig.NOTIFICATION_SERVER_URL;

    // Configuración para Notificaciones Locales
    public static final String CHANNEL_ID = "agenda_tasks_channel";
    public static final String CHANNEL_NAME = "Recordatorios de Tarea";
    
    public static final String URGENT_CHANNEL_ID = "agenda_urgent_tasks_channel_v2";
    public static final String URGENT_CHANNEL_NAME = "Recordatorios Urgentes";
    
    public static final String SCHEDULE_CHANNEL_ID = "agenda_schedule_channel";
    public static final String SCHEDULE_CHANNEL_NAME = "Recordatorios de Clases";
    
    public static final String GROUP_CHANNEL_ID = "agenda_groups_channel";
    public static final String GROUP_CHANNEL_NAME = "Mensajes de Grupos";

    private NotificationManager mManager;

    public NotificationHelper(Context base) {
        super(base);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createChannels();
        }
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getManager();
            
            // 1. Crear el Grupo de Canales para que Android no los oculte
            String groupId = "agenda_main_group";
            NotificationChannelGroup group = new NotificationChannelGroup(groupId, "Notificaciones de Agenda");
            manager.createNotificationChannelGroup(group);

            NotificationChannel taskChannel = new NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            taskChannel.enableLights(true);
            taskChannel.enableVibration(true);
            taskChannel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            taskChannel.setGroup(groupId);

            NotificationChannel urgentChannel = new NotificationChannel(URGENT_CHANNEL_ID, URGENT_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            urgentChannel.enableLights(true);
            urgentChannel.enableVibration(true);
            urgentChannel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            urgentChannel.setGroup(groupId);

            NotificationChannel scheduleChannel = new NotificationChannel(SCHEDULE_CHANNEL_ID, SCHEDULE_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            scheduleChannel.enableLights(true);
            scheduleChannel.enableVibration(true);
            scheduleChannel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            scheduleChannel.setGroup(groupId);
            
            NotificationChannel groupChannel = new NotificationChannel(GROUP_CHANNEL_ID, GROUP_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            groupChannel.enableLights(true);
            groupChannel.enableVibration(true);
            groupChannel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            groupChannel.setGroup(groupId);

            manager.createNotificationChannel(taskChannel);
            manager.createNotificationChannel(urgentChannel);
            manager.createNotificationChannel(scheduleChannel);
            manager.createNotificationChannel(groupChannel);
        }
    }

    public NotificationManager getManager() {
        if (mManager == null) {
            mManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        }
        return mManager;
    }

    public NotificationCompat.Builder getChannelNotification(String title, String message) {
        return new NotificationCompat.Builder(getApplicationContext(), CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(message)
                .setSmallIcon(R.drawable.ic_bell)
                .setAutoCancel(true);
    }

    public NotificationCompat.Builder getUrgentChannelNotification(String title, String message) {
        return new NotificationCompat.Builder(getApplicationContext(), URGENT_CHANNEL_ID)
                .setContentTitle("⚠️ " + title)
                .setContentText(message)
                .setSmallIcon(R.drawable.ic_bell)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setAutoCancel(true);
    }

    public NotificationCompat.Builder getScheduleNotification(String title, String message) {
        return new NotificationCompat.Builder(getApplicationContext(), SCHEDULE_CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(message)
                .setSmallIcon(R.drawable.ic_schedule_filled)
                .setAutoCancel(true);
    }

    /**
     * Comprueba si la app tiene permiso para mostrar notificaciones a pantalla completa (Android 14+).
     */
    public static boolean canUseFullScreenIntent(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            return manager != null && manager.canUseFullScreenIntent();
        }
        return true;
    }

    /**
     * Abre la pantalla de ajustes del sistema para habilitar notificaciones a pantalla completa.
     */
    public static void openFullScreenIntentSettings(Context context) {
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            intent = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
        } else {
            intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        }
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            Intent fallback = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            fallback.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
            try {
                context.startActivity(fallback);
            } catch (Exception ex) {
                Log.w(TAG, "Unable to open notification settings", ex);
            }
        }
    }

    /**
     * Notifica al microservicio que hay un nuevo post en un grupo.
     */
    public static void notifyNewPost(Context context, String groupId, String groupName, String userName, String postContent) {
        Log.d(TAG, "== INICIO notifyNewPost ==");
        com.google.firebase.auth.FirebaseUser user = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        
        if (user == null) {
            Log.e(TAG, "CRÍTICO: No se puede enviar notificación porque el usuario es NULL");
            return;
        }

        Log.d(TAG, "Solicitando ID Token FRESCO para el servidor...");
        user.getIdToken(true).addOnSuccessListener(result -> {
            String idToken = result.getToken();
            if (idToken != null && idToken.length() > 20) {
                Log.d(TAG, "Token obtenido. Empieza por: " + idToken.substring(0, 15) + "...");
                executeNotifyNewPost(context, groupId, groupName, userName, postContent, idToken);
            } else {
                Log.e(TAG, "ERROR: El token obtenido es nulo o demasiado corto.");
            }
        }).addOnFailureListener(e -> Log.e(TAG, "Error al obtener ID Token: " + e.getMessage()));
    }

    private static void executeNotifyNewPost(Context context, String groupId, String groupName, String userName, String postContent, String idToken) {
        if (SERVER_URL == null || SERVER_URL.isEmpty()) {
            Log.w(TAG, "NOTIFICATION_SERVER_URL no configurada en secrets.properties; se omite el envío push.");
            return;
        }
        RequestQueue queue = Volley.newRequestQueue(context);

        JSONObject jsonBody = new JSONObject();
        try {
            jsonBody.put("topic", "group_" + groupId);
            // Quitamos las comillas
            jsonBody.put("title", "Nuevo post en " + groupName);
            jsonBody.put("body", userName + " ha hecho un post");
            
            jsonBody.put("senderId", com.google.firebase.auth.FirebaseAuth.getInstance().getUid());
        } catch (JSONException e) {
            e.printStackTrace();
        }

        Log.d(TAG, "Llamando al servidor: " + SERVER_URL);
        Log.d(TAG, "Topic enviado: group_" + groupId);

        JsonObjectRequest request = new JsonObjectRequest(Request.Method.POST, SERVER_URL, jsonBody,
                response -> Log.d(TAG, "¡EL SERVIDOR DE RENDER DIJO OK!: " + response.toString()),
                error -> {
                    String errorLog = "Fallo en la llamada al servidor";
                    if (error.networkResponse != null) {
                        errorLog += " (Código HTTP: " + error.networkResponse.statusCode + ")";
                        try {
                            String responseBody = new String(error.networkResponse.data, "utf-8");
                            errorLog += " Detalle: " + responseBody;
                        } catch (Exception ignored) {}
                    } else {
                        errorLog += " (Error de red/conexión)";
                    }
                    Log.e(TAG, errorLog);
                }
        ) {
            @Override
            public java.util.Map<String, String> getHeaders() {
                java.util.Map<String, String> headers = new java.util.HashMap<>();
                headers.put("Authorization", "Bearer " + idToken);
                headers.put("Content-Type", "application/json");
                return headers;
            }
        };

        queue.add(request);
    }
}
