package com.pixelfox.agenda;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.textfield.TextInputEditText;

import java.util.Calendar;
import java.util.Locale;

public class AddGroupReminderActivity extends AppCompatActivity {

    private TextInputEditText etReminderTitle, etReminderDate, etReminderTime, etReminderDescription;
    private AutoCompleteTextView actvReminderCategory;
    private Button btnSaveReminder;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_group_reminder);

        etReminderTitle = findViewById(R.id.etReminderTitle);
        etReminderDate = findViewById(R.id.etReminderDate);
        etReminderTime = findViewById(R.id.etReminderTime);
        etReminderDescription = findViewById(R.id.etReminderDescription);
        actvReminderCategory = findViewById(R.id.actvReminderCategory);
        btnSaveReminder = findViewById(R.id.btnSaveReminder);

        // Setup category dropdown
        String[] categories = {
                getString(R.string.event_label),
                getString(R.string.task_label),
                getString(R.string.exam_label),
                getString(R.string.reminder_text)
        };
        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, categories);
        actvReminderCategory.setAdapter(categoryAdapter);

        // Setup date and time pickers
        etReminderDate.setOnClickListener(v -> showDatePickerDialog());
        etReminderTime.setOnClickListener(v -> showTimePickerDialog());

        btnSaveReminder.setOnClickListener(v -> saveReminder());
    }

    private void showDatePickerDialog() {
        Calendar calendar = Calendar.getInstance();
        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH);
        int day = calendar.get(Calendar.DAY_OF_MONTH);

        DatePickerDialog datePickerDialog = new DatePickerDialog(this, (view, year1, month1, dayOfMonth) -> {
            String selectedDate = String.format(Locale.getDefault(), "%02d/%02d/%d", dayOfMonth, month1 + 1, year1);
            etReminderDate.setText(selectedDate);
        }, year, month, day);
        datePickerDialog.show();
    }

    private void showTimePickerDialog() {
        Calendar calendar = Calendar.getInstance();
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);

        TimePickerDialog timePickerDialog = new TimePickerDialog(this, (view, hourOfDay, minute1) -> {
            String selectedTime = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute1);
            etReminderTime.setText(selectedTime);
        }, hour, minute, true);
        timePickerDialog.show();
    }

    private void saveReminder() {
        String title = etReminderTitle.getText().toString().trim();
        if (title.isEmpty()) {
            Toast.makeText(this, R.string.error_title_required, Toast.LENGTH_SHORT).show();
            return;
        }

        // For now, just show a Toast. Later, we will pass this data back to GroupDetailsActivity.
        Toast.makeText(this, getString(R.string.msg_reminder_saved_format, title), Toast.LENGTH_SHORT).show();
        finish(); // Close the activity
    }
}
