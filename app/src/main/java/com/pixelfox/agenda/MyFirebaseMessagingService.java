package com.pixelfox.agenda;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;

public class MyFirebaseMessagingService extends FirebaseMessagingService {

    private static final String TAG = "FCM_AGENDA";
    private static final String CHANNEL_ID = NotificationHelper.GROUP_CHANNEL_ID;

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);
        Log.d(TAG, "¡Mensaje FCM recibido!");

        // Verificar si el usuario está baneado
        boolean isBanned = getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE)
                .getBoolean("is_banned", false);
        if (isBanned) {
            Log.w(TAG, "Usuario baneado, ignorando notificación.");
            return;
        }
        
        Map<String, String> data = remoteMessage.getData();
        String senderId = data.get("senderId");
        String myUid = FirebaseAuth.getInstance().getUid();

        // Si el emisor soy yo mismo, ignoramos la notificación completamente
        if (senderId != null && senderId.equals(myUid)) {
            Log.d(TAG, "Notificación descartada: el emisor es el usuario actual.");
            return;
        }

        String groupId = data.get("groupId");
        String authorName = data.get("authorName");
        String groupName = data.get("groupName");
        String content = data.get("content");

        String title = "Nuevo post";
        String body = "Toca para ver";

        // Caso 1: Mensaje con notificación (Consola Firebase)
        if (remoteMessage.getNotification() != null) {
            title = remoteMessage.getNotification().getTitle();
            body = remoteMessage.getNotification().getBody();
            Log.d(TAG, "Recibido mensaje tipo 'Notification': " + title);
        } 
        // Caso 2: Mensaje con datos (Nuestro Microservicio)
        else if (!data.isEmpty()) {
            title = data.get("title");
            body = data.get("body");
            
            // Si el servidor mandó campos diferentes, intentamos recuperarlos
            if (title == null) title = data.get("authorName");
            if (title == null) title = "Agenda";
            
            if (body == null) body = data.get("content");
            if (body == null) body = "Nuevo mensaje en el grupo";

            Log.d(TAG, "Recibido mensaje tipo 'Data': " + title + " - " + body);
        }

        showNotification(title, body, groupId);
    }

    private void showNotification(String title, String message, String groupId) {
        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        String channelId = NotificationHelper.GROUP_CHANNEL_ID; 

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    channelId,
                    "Mensajes de Grupos",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.enableVibration(true);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            notificationManager.createNotificationChannel(channel);
        }

        Intent intent = new Intent(this, GroupDetailsActivity.class);
        if (groupId != null) {
            intent.putExtra("groupId", groupId);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        
        // Usamos FLAG_UPDATE_CURRENT para que el Intent siempre sea el más reciente
        PendingIntent pendingIntent = PendingIntent.getActivity(this, (int) System.currentTimeMillis(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent);

        notificationManager.notify((int) System.currentTimeMillis(), notificationBuilder.build());
    }
}
