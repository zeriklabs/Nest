package com.pixelfox.agenda;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import java.util.List;

public class UrgentAlarmActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Asegurar que esta pantalla se muestre y encienda la pantalla, saltándose el bloqueo de Android
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager keyguardManager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (keyguardManager != null) {
                keyguardManager.requestDismissKeyguard(this, null);
            }
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                                 WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                                 WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_urgent_alarm);
        
        // Comprobar si Material You (Dynamic Colors) está habilitado
        SharedPreferences prefs = getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        boolean isDynamicEnabled = prefs.getBoolean(SettingsActivity.DYNAMIC_COLORS_KEY, true);
        
        if (!isDynamicEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // Aplicar escala de grises elegante
            View rootView = getWindow().getDecorView().findViewById(android.R.id.content);
            if (rootView != null) {
                rootView.setBackgroundColor(Color.parseColor("#121212")); // Fondo principal (Gris casi negro Material Dark)
            }
            
            // Forzar el ConstraintLayout padre también por si el DecorView no cubre todo
            View mainLayout = findViewById(R.id.tvAppBrand).getParent() instanceof View ? (View) findViewById(R.id.tvAppBrand).getParent() : null;
            if (mainLayout != null) {
                mainLayout.setBackgroundColor(Color.parseColor("#121212"));
            }

            // Tarjeta grande principal
            com.google.android.material.card.MaterialCardView contentCard = findViewById(R.id.contentCard);
            if (contentCard != null) {
                contentCard.setCardBackgroundColor(Color.parseColor("#1E1E1E"));
            }

            TextView tvAppBrand = findViewById(R.id.tvAppBrand);
            if (tvAppBrand != null) tvAppBrand.setTextColor(Color.parseColor("#EEEEEE"));

            com.google.android.material.chip.Chip chipUrgent = findViewById(R.id.chipUrgent);
            if (chipUrgent != null) {
                chipUrgent.setChipBackgroundColorResource(android.R.color.darker_gray);
                chipUrgent.setTextColor(Color.parseColor("#121212"));
                chipUrgent.setChipIconTintResource(android.R.color.black);
            }

            TextView tvTitle = findViewById(R.id.tvTaskTitle);
            if (tvTitle != null) tvTitle.setTextColor(Color.parseColor("#FFFFFF"));

            TextView tvTime = findViewById(R.id.tvTaskTime);
            if (tvTime != null) {
                tvTime.setTextColor(Color.parseColor("#BDBDBD"));
                // Arreglar también el ícono del reloj
                android.graphics.drawable.Drawable[] drawables = tvTime.getCompoundDrawablesRelative();
                if (drawables[0] != null) {
                    drawables[0].setTint(Color.parseColor("#BDBDBD"));
                }
            }
            
            TextView tvDesc = findViewById(R.id.tvTaskDescription);
            if (tvDesc != null) tvDesc.setTextColor(Color.parseColor("#9E9E9E"));

            com.google.android.material.button.MaterialButton btnMarkDone = findViewById(R.id.btnMarkDone);
            if (btnMarkDone != null) {
                btnMarkDone.setBackgroundColor(Color.parseColor("#EEEEEE"));
                btnMarkDone.setTextColor(Color.parseColor("#121212"));
            }

            com.google.android.material.button.MaterialButton btnDismiss = findViewById(R.id.btnDismiss);
            if (btnDismiss != null) {
                btnDismiss.setTextColor(Color.parseColor("#EEEEEE"));
                btnDismiss.setBackgroundColor(Color.TRANSPARENT);
            }
        }

        final Reminder finalReminder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            finalReminder = getIntent().getSerializableExtra("EXTRA_REMINDER", Reminder.class);
        } else {
            //noinspection deprecation
            finalReminder = (Reminder) getIntent().getSerializableExtra("EXTRA_REMINDER");
        }

        int notificationId = getIntent().getIntExtra("NOTIFICATION_ID", -1);

        if (finalReminder == null) {
            finish();
            return;
        }

        TextView tvTitle = findViewById(R.id.tvTaskTitle);
        TextView tvTime = findViewById(R.id.tvTaskTime);
        TextView tvDesc = findViewById(R.id.tvTaskDescription);

        tvTitle.setText(finalReminder.getTitle());

        String timeDisplay = finalReminder.getDate();
        if (finalReminder.getTime() != null && !finalReminder.getTime().isEmpty()) {
            timeDisplay += ", " + finalReminder.getTime();
        }
        tvTime.setText(timeDisplay);

        if (finalReminder.getDescription() != null && !finalReminder.getDescription().isEmpty()) {
            tvDesc.setText(finalReminder.getDescription());
        } else {
            tvDesc.setText("");
        }

        // Botón "Entendido" (Descarta la alarma)
        findViewById(R.id.btnDismiss).setOnClickListener(v -> {
            if (notificationId != -1) {
                NotificationManagerCompat.from(this).cancel(notificationId);
            }
            finish();
        });

        // Botón "Marcar como Completado"
        findViewById(R.id.btnMarkDone).setOnClickListener(v -> {
            markTaskAsDone(finalReminder.getId());
            if (notificationId != -1) {
                NotificationManagerCompat.from(this).cancel(notificationId);
            }
            finish();
        });
    }

    private void markTaskAsDone(String reminderId) {
        List<Reminder> taskList = StorageHelper.loadTasks(this);
        // La alarma corresponde a la ocurrencia actual: en repetidos solo se completa esa
        com.pixelfox.agenda.utils.RecurringReminderHelper.Result result =
                com.pixelfox.agenda.utils.RecurringReminderHelper.markOccurrenceDone(taskList, reminderId, null);
        if (result != null) {
            com.pixelfox.agenda.utils.RecurringReminderHelper.updateAlarms(new AlarmHelper(this), result);
            StorageHelper.saveTasks(this, taskList);
        }
    }
}
