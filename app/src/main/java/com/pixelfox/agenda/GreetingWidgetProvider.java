package com.pixelfox.agenda;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.widget.RemoteViews;

import com.bumptech.glide.Glide;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.pixelfox.agenda.utils.AvatarHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class GreetingWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_REFRESH_GREETING = "com.pixelfox.agenda.ACTION_REFRESH_GREETING";
    public static final int INVITE_GOAL = 5;

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager, int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        updateAppWidget(context, appWidgetManager, appWidgetId);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_REFRESH_GREETING.equals(intent.getAction())
                || TaskWidgetProvider.ACTION_REFRESH.equals(intent.getAction())) {
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
            ComponentName thisAppWidget = new ComponentName(context, GreetingWidgetProvider.class);
            int[] appWidgetIds = appWidgetManager.getAppWidgetIds(thisAppWidget);
            onUpdate(context, appWidgetManager, appWidgetIds);
        }
    }

    public static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        if (Flags.ENABLE_GLANCE_GREETING_WIDGET) {
            GreetingGlanceUpdater.updateAll(context);
        }
        SharedPreferences prefs = context.getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        int cachedInvites = prefs.getInt("invite_count_cached", 0);

        new Thread(() -> {
            checkFirestoreInvites(context, appWidgetManager, appWidgetId);
            renderWidget(context, appWidgetManager, appWidgetId, cachedInvites);
        }).start();
    }

    private static void renderWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId, int inviteCount) {
        RemoteViews views;

        if (inviteCount < INVITE_GOAL) {
            // --- ESTADO BLOQUEADO (< 5 INVITACIONES) ---
            views = new RemoteViews(context.getPackageName(), R.layout.widget_greeting_locked);

            String badgeText = "🔒 " + inviteCount + " / " + INVITE_GOAL;
            views.setTextViewText(R.id.widget_lock_badge, badgeText);

            String progressText = context.getString(R.string.widget_greeting_progress_format, inviteCount, INVITE_GOAL);
            views.setTextViewText(R.id.widget_locked_progress, progressText);

            int remaining = INVITE_GOAL - inviteCount;
            String descText;
            if (inviteCount == 0) {
                descText = context.getResources().getQuantityString(R.plurals.widget_greeting_locked_desc_zero, remaining, remaining);
            } else {
                descText = context.getResources().getQuantityString(R.plurals.widget_greeting_locked_desc_more, remaining, remaining);
            }
            views.setTextViewText(R.id.widget_locked_desc, descText);

            // Al hacer clic en el widget bloqueado, abrir la pantalla de Ajustes para invitar amigos
            Intent openSettingsIntent = new Intent(context, SettingsActivity.class);
            PendingIntent pendingSettings = PendingIntent.getActivity(context, appWidgetId, openSettingsIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.widget_root, pendingSettings);
        } else {
            // --- ESTADO DESBLOQUEADO (>= 5 INVITACIONES) ---
            views = new RemoteViews(context.getPackageName(), R.layout.widget_greeting_unlocked);

            SharedPreferences prefs = context.getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
            String username = prefs.getString("username", context.getString(R.string.default_username));
            String firstName = username;
            if (username != null && username.trim().contains(" ")) {
                firstName = username.trim().split("\\s+")[0];
            }

            Calendar cal = Calendar.getInstance();
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int month = cal.get(Calendar.MONTH);

            List<Reminder> tasks = StorageHelper.loadTasks(context);
            List<Reminder> todayExams = new ArrayList<>();
            List<Reminder> todayEvents = new ArrayList<>();
            List<Reminder> todayTasks = new ArrayList<>();

            List<Reminder> tomorrowExams = new ArrayList<>();
            List<Reminder> tomorrowEvents = new ArrayList<>();
            List<Reminder> tomorrowTasks = new ArrayList<>();

            Calendar tomorrowCal = Calendar.getInstance();
            tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);

            if (tasks != null) {
                java.util.Set<String> completedOccurrences =
                        com.pixelfox.agenda.utils.RecurringReminderHelper.buildCompletedOccurrenceKeys(tasks);
                for (Reminder r : tasks) {
                    if (!r.isCompleted()) {
                        if (com.pixelfox.agenda.utils.DateUtils.isReminderOnDay(r, cal)
                                && !com.pixelfox.agenda.utils.RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, cal)) {
                            if (Reminder.CATEGORY_EXAM.equalsIgnoreCase(r.getCategory())) {
                                todayExams.add(r);
                            } else if (Reminder.CATEGORY_EVENT.equalsIgnoreCase(r.getCategory())) {
                                todayEvents.add(r);
                            } else {
                                todayTasks.add(r);
                            }
                        } else if (com.pixelfox.agenda.utils.DateUtils.isReminderOnDay(r, tomorrowCal)
                                && !com.pixelfox.agenda.utils.RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, tomorrowCal)) {
                            if (Reminder.CATEGORY_EXAM.equalsIgnoreCase(r.getCategory())) {
                                tomorrowExams.add(r);
                            } else if (Reminder.CATEGORY_EVENT.equalsIgnoreCase(r.getCategory())) {
                                tomorrowEvents.add(r);
                            } else {
                                tomorrowTasks.add(r);
                            }
                        }
                    }
                }
            }

            int totalTodayPending = todayExams.size() + todayEvents.size() + todayTasks.size();
            int totalTomorrowPending = tomorrowExams.size() + tomorrowEvents.size() + tomorrowTasks.size();
            boolean hasExamToday = !todayExams.isEmpty();

            // 1. Subtítulo superior: Icono de estación + Fecha de hoy en MAYÚSCULAS (ej. LUNES, 2 DE NOVIEMBRE)
            SimpleDateFormat dayFormat = new SimpleDateFormat("EEEE, d 'de' MMMM", Locale.getDefault());
            String fullDateStr = dayFormat.format(cal.getTime()).toUpperCase();

            views.setTextViewText(R.id.widget_season_month, fullDateStr);
            views.setImageViewResource(R.id.widget_season_icon, getSeasonIcon(month));

            // 2. Saludo Grande Fluido: Prefijo Blanco + SOLO Primer Nombre en Azul Cian Nest (#64B5F6)
            String prefixGreeting;
            if (hour >= 5 && hour < 12) {
                prefixGreeting = "¡Buenos días, ";
            } else if (hour >= 12 && hour < 19) {
                prefixGreeting = "¡Buenas tardes, ";
            } else {
                prefixGreeting = "¡Buenas noches, ";
            }

            String fullNameGreeting = prefixGreeting + firstName + "!";
            SpannableStringBuilder ssb = new SpannableStringBuilder(fullNameGreeting);
            int startName = prefixGreeting.length();
            int endName = startName + firstName.length();
            ssb.setSpan(new ForegroundColorSpan(0xFF64B5F6), startName, endName, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

            views.setTextViewText(R.id.widget_greeting_title, ssb);

            // Calcular tamaño dinámico del avatar según el ancho actual del widget
            Bundle options = appWidgetManager.getAppWidgetOptions(appWidgetId);
            int w1 = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) : 250;
            int w2 = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 250) : 250;
            int effectiveWidth = Math.max(w1, w2);

            int avatarSizeDp = effectiveWidth >= 400 ? 58 : (effectiveWidth >= 300 ? 50 : 44);
            int targetPx = (int) (avatarSizeDp * context.getResources().getDisplayMetrics().density);

            Bitmap avatarBitmap = loadUserAvatarBitmap(context, firstName, targetPx);
            if (avatarBitmap != null) {
                views.setImageViewBitmap(R.id.widget_user_avatar, avatarBitmap);
            } else {
                views.setImageViewResource(R.id.widget_user_avatar, R.drawable.widget_sample_avatar);
            }

            // 3. Frase motivacional breve o tareas para mañana
            String quote;
            if (totalTodayPending == 0 && totalTomorrowPending > 0) {
                if (totalTomorrowPending <= 3) {
                    StringBuilder sb = new StringBuilder("Para mañana: ");
                    List<Reminder> allTomorrow = new ArrayList<>();
                    allTomorrow.addAll(tomorrowExams);
                    allTomorrow.addAll(tomorrowEvents);
                    allTomorrow.addAll(tomorrowTasks);
                    
                    for (int i = 0; i < allTomorrow.size(); i++) {
                        sb.append(allTomorrow.get(i).getTitle());
                        if (i < allTomorrow.size() - 2) sb.append(", ");
                        else if (i == allTomorrow.size() - 2) sb.append(" y ");
                    }
                    quote = sb.toString();
                } else {
                    quote = "¡Descansa! Para mañana tienes " + totalTomorrowPending + " pendientes.";
                }
            } else {
                quote = GreetingManager.getWidgetQuote(context, totalTodayPending, hasExamToday);
            }
            views.setTextViewText(R.id.widget_greeting_quote, quote);

            // 4. Fila inferior: Eventos / Exámenes / Tareas del día
            String badgeText;
            if (!todayExams.isEmpty()) {
                if (todayExams.size() == 1) {
                    badgeText = "Examen hoy: " + todayExams.get(0).getTitle();
                } else {
                    badgeText = "Hoy tienes " + todayExams.size() + " exámenes programados";
                }
            } else if (!todayEvents.isEmpty()) {
                if (todayEvents.size() == 1) {
                    badgeText = todayEvents.get(0).getTitle();
                } else {
                    badgeText = "Hoy tienes " + todayEvents.size() + " eventos programados";
                }
            } else if (!todayTasks.isEmpty()) {
                int taskCount = todayTasks.size();
                badgeText = "Tienes " + taskCount + (taskCount == 1 ? " tarea pendiente hoy" : " tareas pendientes hoy");
            } else {
                if (totalTomorrowPending > 0) {
                    badgeText = "Mañana tienes " + totalTomorrowPending + (totalTomorrowPending == 1 ? " pendiente" : " pendientes");
                } else {
                    badgeText = "No tienes pendientes hoy ✨";
                }
            }
            views.setTextViewText(R.id.widget_greeting_badge, badgeText);

            // Clic en el cuerpo del widget o en el botón para abrir la app
            Intent openAppIntent = new Intent(context, MainMenu.class);
            PendingIntent pendingOpenApp = PendingIntent.getActivity(context, appWidgetId + 3000, openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.widget_root, pendingOpenApp);
            views.setOnClickPendingIntent(R.id.widget_arrow_icon, pendingOpenApp);
        }

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    private static Bitmap loadUserAvatarBitmap(Context context, String username, int targetPx) {
        SharedPreferences prefs = context.getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        String localImagePath = prefs.getString("profile_image_uri", null);

        Bitmap source = null;

        // 1. Cargar imagen desde archivo local si existe
        if (localImagePath != null && !localImagePath.isEmpty()) {
            try {
                File imgFile = new File(localImagePath);
                if (imgFile.exists()) {
                    source = BitmapFactory.decodeFile(imgFile.getAbsolutePath());
                }
            } catch (Exception e) {
                Log.e("GreetingWidget", "Error loading profile image", e);
            }
        }

        // 2. Si no hay archivo local, descargar la foto de perfil de Google con Glide
        if (source == null) {
            String photoUrlStr = prefs.getString("photoUrl", null);
            if (photoUrlStr == null || photoUrlStr.isEmpty()) {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user != null && user.getPhotoUrl() != null) {
                    photoUrlStr = user.getPhotoUrl().toString();
                }
            }

            if (photoUrlStr != null && !photoUrlStr.isEmpty()) {
                try {
                    source = Glide.with(context.getApplicationContext())
                            .asBitmap()
                            .load(photoUrlStr)
                            .override(Math.max(targetPx, 250), Math.max(targetPx, 250))
                            .centerCrop()
                            .submit()
                            .get();

                    if (source != null) {
                        try {
                            File destinationFile = new File(context.getFilesDir(), "profile_widget_avatar.jpg");
                            try (FileOutputStream out = new FileOutputStream(destinationFile)) {
                                source.compress(Bitmap.CompressFormat.JPEG, 90, out);
                            }
                            prefs.edit().putString("profile_image_uri", destinationFile.getAbsolutePath()).apply();
                        } catch (Exception e) {
                            Log.e("GreetingWidget", "Failed saving downloaded avatar to disk", e);
                        }
                    }
                } catch (Exception e) {
                    Log.e("GreetingWidget", "Failed fetching photo URL: " + photoUrlStr, e);
                }
            }
        }

        // 3. Fallback a avatar con iniciales
        if (source == null) {
            Drawable drawable = AvatarHelper.getInitialAvatar(context, username);
            if (drawable instanceof BitmapDrawable) {
                source = ((BitmapDrawable) drawable).getBitmap();
            }
        }

        if (source == null) return null;

        return getCircularBitmap(source, targetPx);
    }

    private static Bitmap getCircularBitmap(Bitmap bitmap, int targetPx) {
        if (targetPx <= 0) targetPx = Math.min(bitmap.getWidth(), bitmap.getHeight());
        Bitmap scaled = Bitmap.createScaledBitmap(bitmap, targetPx, targetPx, true);
        Bitmap output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Rect rect = new Rect(0, 0, targetPx, targetPx);
        RectF rectF = new RectF(rect);

        canvas.drawARGB(0, 0, 0, 0);
        canvas.drawRoundRect(rectF, targetPx / 2f, targetPx / 2f, paint);

        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(scaled, null, rect, paint);

        return output;
    }

    private static int getSeasonIcon(int month) {
        if (month >= 2 && month <= 4) return R.drawable.ic_spring;
        if (month >= 5 && month <= 7) return R.drawable.ic_summer;
        if (month >= 8 && month <= 10) return R.drawable.ic_autumn;
        return R.drawable.ic_winter;
    }

    private static void checkFirestoreInvites(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        FirebaseFirestore.getInstance().collection("users").document(user.getUid())
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc != null && doc.exists()) {
                        Long invitesLong = doc.getLong("inviteCount");
                        int count = invitesLong != null ? invitesLong.intValue() : 0;

                        SharedPreferences prefs = context.getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
                        int oldFont = prefs.getInt("invite_count_cached", 0);

                        if (count != oldFont) {
                            prefs.edit().putInt("invite_count_cached", count).apply();
                            renderWidget(context, appWidgetManager, appWidgetId, count);
                        }
                    }
                })
                .addOnFailureListener(e -> Log.e("GreetingWidget", "Error loading invites", e));
    }

    public static void sendRefreshBroadcast(Context context) {
        Intent intent = new Intent(context, GreetingWidgetProvider.class);
        intent.setAction(ACTION_REFRESH_GREETING);
        context.sendBroadcast(intent);

        if (Flags.ENABLE_GLANCE_GREETING_WIDGET) {
            GreetingGlanceUpdater.updateAll(context);
        }
    }
}
