package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.util.Linkify;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.Collections;
import java.util.List;

public class ReminderDetailActivity extends AppCompatActivity {

    public static final String EXTRA_REMINDER = "EXTRA_REMINDER";
    public static final String EXTRA_REMINDER_ID = "REMINDER_ID";
    public static final String RESULT_ACTION = "RESULT_ACTION";
    public static final String ACTION_DELETED = "ACTION_DELETED";
    public static final String ACTION_EDIT = "ACTION_EDIT";

    private Reminder reminder;
    private AlarmHelper alarmHelper;
    private FirebaseAnalytics mFirebaseAnalytics;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        
        // Si venimos de un FullScreenIntent (alarma urgente), mostrar incluso sobre la pantalla de bloqueo
        if (getIntent() != null && getIntent().getBooleanExtra("IS_URGENT_ALARM", false)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true);
                setTurnScreenOn(true);
            }
        }
        
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reminder_detail);

        alarmHelper = new AlarmHelper(this);

        mFirebaseAnalytics = FirebaseAnalytics.getInstance(this);
        Bundle bundle = new Bundle();
        bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, "Detalles del Recordatorio");
        bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, "ReminderDetailActivity");
        mFirebaseAnalytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        TextView tvTitle = findViewById(R.id.detailTextViewTitle);
        TextView tvDate = findViewById(R.id.detailTextViewDate);
        TextView tvTime = findViewById(R.id.detailTextViewTime);
        ImageView ivTime = findViewById(R.id.detailIconTime);
        TextView tvDescription = findViewById(R.id.detailTextViewDescription);
        TextView tvPlace = findViewById(R.id.detailTextViewPlace);
        TextView tvRepeat = findViewById(R.id.detailTextViewRepeat);
        TextView tvAlerts = findViewById(R.id.detailTextViewAlerts);
        Chip chipCategory = findViewById(R.id.detailChipCategory);
        View cardUrgent = findViewById(R.id.cardUrgent);
        View layoutPlace = findViewById(R.id.layoutDetailPlace);
        
        View layoutEventTimes = findViewById(R.id.layoutDetailEventTimes);
        TextView tvEventTimes = findViewById(R.id.detailTextViewEventTimes);

        // Modernización: Lectura segura de Serializable
        Intent intent = getIntent();
        if (intent != null) {
            if (intent.hasExtra(EXTRA_REMINDER)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    reminder = intent.getSerializableExtra(EXTRA_REMINDER, Reminder.class);
                } else {
                    //noinspection deprecation
                    reminder = (Reminder) intent.getSerializableExtra(EXTRA_REMINDER);
                }
            } else if (intent.hasExtra(EXTRA_REMINDER_ID)) {
                String id = intent.getStringExtra(EXTRA_REMINDER_ID);
                if (id != null) {
                    List<Reminder> list = StorageHelper.loadTasks(this);
                    for (Reminder r : list) {
                        if (id.equals(r.getId())) {
                            reminder = r;
                            break;
                        }
                    }
                }
            }
        }

        if (reminder == null) {
            Toast.makeText(this, R.string.error_load_reminder, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Rellenar campos básicos
        tvTitle.setText(reminder.getTitle());
        
        if (reminder.getEndDate() != null && !reminder.getEndDate().equals(reminder.getDate())) {
            tvDate.setText(reminder.getDate() + " - " + reminder.getEndDate());
        } else {
            tvDate.setText(reminder.getDate());
        }
        
        if (Reminder.CATEGORY_EVENT.equals(reminder.getCategory())) {
            if (reminder.isAllDay()) {
                layoutEventTimes.setVisibility(View.VISIBLE);
                tvEventTimes.setText(R.string.all_day_label);
                tvTime.setVisibility(View.GONE);
                ivTime.setVisibility(View.GONE);
            } else if (reminder.getStartTime() != null) {
                layoutEventTimes.setVisibility(View.VISIBLE);
                tvEventTimes.setText(reminder.getStartTime() + " - " + (reminder.getEndTime() != null ? reminder.getEndTime() : ""));
                tvTime.setVisibility(View.GONE);
                ivTime.setVisibility(View.GONE);
            } else {
                layoutEventTimes.setVisibility(View.GONE);
                tvTime.setText(reminder.getTime());
            }
        } else {
            layoutEventTimes.setVisibility(View.GONE);
            tvTime.setText(reminder.getTime());
        }

        tvDescription.setText(reminder.getDescription() != null && !reminder.getDescription().isEmpty() ? 
                reminder.getDescription() : getString(R.string.no_description));
        
        // Habilitar enlaces en la descripción del recordatorio
        Linkify.addLinks(tvDescription, Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES | Linkify.PHONE_NUMBERS);
        // Modernización: Uso de ContextCompat para obtener colores
        tvDescription.setLinkTextColor(ContextCompat.getColor(this, android.R.color.holo_blue_dark));

        // Rellenar Categoría
        if (reminder.getCategory() != null) {
            chipCategory.setText(StorageHelper.getLocalizedCategory(this, reminder.getCategory()));
            chipCategory.setVisibility(View.VISIBLE);
        } else {
            chipCategory.setVisibility(View.GONE);
        }

        // Rellenar Lugar
        if (reminder.getLocation() != null && !reminder.getLocation().isEmpty()) {
            tvPlace.setText(reminder.getLocation());
            layoutPlace.setVisibility(View.VISIBLE);
            Linkify.addLinks(tvPlace, Linkify.WEB_URLS);
        } else {
            layoutPlace.setVisibility(View.GONE);
        }

        // Rellenar Repetición
        tvRepeat.setText(StorageHelper.getLocalizedRepetition(this, reminder.getRepetition()));

        // Rellenar Alertas
        if (Reminder.CATEGORY_EVENT.equals(reminder.getCategory())) {
            tvAlerts.setText(R.string.not_applicable);
            View alertsParent = (View) tvAlerts.getParent();
            if (alertsParent != null && alertsParent.getParent() instanceof View) {
                ((View)alertsParent.getParent()).setVisibility(View.GONE);
            }
        } else {
            updateAlertsText(tvAlerts);
        }

        // Mostrar tarjeta de urgente
        cardUrgent.setVisibility(reminder.isUrgent() ? View.VISIBLE : View.GONE);

        if (reminder.isDone()) {
            if (toolbar.getMenu().findItem(R.id.menu_edit_detail) != null) {
                toolbar.getMenu().findItem(R.id.menu_edit_detail).setVisible(false);
            }
        }

        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.menu_edit_detail) {
                handleEdit();
                return true;
            } else if (itemId == R.id.menu_delete_detail) {
                handleDelete();
                return true;
            }
            return false;
        });
    }

    private void updateAlertsText(TextView tvAlerts) {
        List<Integer> alerts = reminder.getAlerts();
        if (alerts == null || alerts.isEmpty()) {
            tvAlerts.setText(R.string.no_alerts_configured);
            return;
        }
        Collections.sort(alerts);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < alerts.size(); i++) {
            sb.append(formatMinutes(alerts.get(i)));
            if (i < alerts.size() - 1) sb.append(", ");
        }
        tvAlerts.setText(sb.toString());
    }

    private String formatMinutes(int min) {
        if (min == 0) return getString(R.string.at_the_time);
        if (min < 60) return getString(R.string.min_before, min);
        if (min < 1440) return getString(R.string.hours_before, (min/60));
        if (min < 10080) return getString(R.string.days_before, (min/1440));
        return getString(R.string.weeks_before, (min/10080));
    }

    private void handleEdit() {
        Intent resultIntent = new Intent();
        resultIntent.putExtra(RESULT_ACTION, ACTION_EDIT);
        resultIntent.putExtra(EXTRA_REMINDER, reminder);
        setResult(RESULT_OK, resultIntent);
        finish();
    }

    private void handleDelete() {
        final Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_confirmation);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        TextView tvTitle = dialog.findViewById(R.id.tv_dialog_title);
        TextView tvMessage = dialog.findViewById(R.id.tv_dialog_message);
        MaterialButton btnPositive = dialog.findViewById(R.id.btn_positive);
        MaterialButton btnNegative = dialog.findViewById(R.id.btn_negative);

        tvTitle.setText(R.string.confirm_deletion);
        tvMessage.setText(R.string.confirm_delete_reminder_msg);
        btnPositive.setText(R.string.delete_label);
        btnNegative.setText(R.string.cancel);

        btnPositive.setOnClickListener(v -> {
            alarmHelper.cancelAlarm(reminder);
            Intent resultIntent = new Intent();
            resultIntent.putExtra(RESULT_ACTION, ACTION_DELETED);
            resultIntent.putExtra(EXTRA_REMINDER, reminder);
            setResult(RESULT_OK, resultIntent);
            
            List<Reminder> list = StorageHelper.loadTasks(this);
            list.removeIf(r -> r.getId().equals(reminder.getId()));
            StorageHelper.saveTasks(this, list);

            dialog.dismiss();
            finish();
        });

        btnNegative.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
