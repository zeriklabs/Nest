package com.pixelfox.agenda;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class AddSubjectDialog extends DialogFragment {

    public interface OnSubjectAddedListener {
        void onSubjectAdded(List<ClassItem> classes);
    }

    private OnSubjectAddedListener listener;

    private TextInputEditText etSubjectName, etGroup, etTeacher;
    private LinearLayout containerHorarios;
    private View viewSelectedColor;
    private String selectedColorHex = "#1A237E";

    private final String[] subjectColors = {
            "#B71C1C", "#880E4F", "#4A148C", "#311B92", "#1A237E",
            "#0D47A1", "#01579B", "#006064", "#004D40", "#1B5E20",
            "#33691E", "#827717", "#F57F17", "#FF6F00", "#E65100",
            "#BF360C", "#3E2723", "#424242", "#263238", "#212121"
    };

    public AddSubjectDialog() {
    }

    public void setOnSubjectAddedListener(OnSubjectAddedListener listener) {
        this.listener = listener;
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog != null && dialog.getWindow() != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.95);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.dialog_add_subject, container, false);

        etSubjectName = view.findViewById(R.id.etSubjectName);
        etGroup = view.findViewById(R.id.etGroup);
        etTeacher = view.findViewById(R.id.etTeacher);
        containerHorarios = view.findViewById(R.id.containerHorarios);
        viewSelectedColor = view.findViewById(R.id.viewSelectedColor);

        // Inicializar color predeterminado (el primero de la paleta)
        updateSelectedColorPreview();

        viewSelectedColor.setOnClickListener(v -> showColorPickerDialog());

        Button btnAddHorario = view.findViewById(R.id.btnAddHorario);
        Button btnSave = view.findViewById(R.id.btnSave);
        Button btnCancel = view.findViewById(R.id.btnCancel);

        btnAddHorario.setOnClickListener(v -> addHorarioView());
        btnSave.setOnClickListener(v -> saveSubject());
        btnCancel.setOnClickListener(v -> dismiss());

        // Añadir un horario por defecto
        addHorarioView();

        return view;
    }

    private void updateSelectedColorPreview() {
        if (viewSelectedColor != null) {
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(Color.parseColor(selectedColorHex));
            viewSelectedColor.setBackground(shape);
            viewSelectedColor.setBackgroundTintList(null);
        }
    }

    private void showColorPickerDialog() {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_color_picker, null);
        GridLayout colorGrid = view.findViewById(R.id.colorGrid);
        TextView tvTitle = view.findViewById(R.id.tvColorPickerTitle);
        TextView tvSubtitle = view.findViewById(R.id.tvColorPickerSubtitle);

        if (tvTitle != null) tvTitle.setText(R.string.subject_color_title);
        if (tvSubtitle != null) tvSubtitle.setText(R.string.select_color_msg);

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setView(view)
                .create();
                
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        for (String colorHex : subjectColors) {
            View colorView = new View(requireContext());
            int size = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 44, getResources().getDisplayMetrics());
            int margin = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10, getResources().getDisplayMetrics());
            
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = size; params.height = size;
            params.setMargins(margin, margin, margin, margin);
            colorView.setLayoutParams(params);

            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(Color.parseColor(colorHex));
            colorView.setBackground(shape);

            colorView.setOnClickListener(v -> {
                selectedColorHex = colorHex;
                updateSelectedColorPreview();
                dialog.dismiss();
            });
            colorGrid.addView(colorView);
        }
        dialog.show();
    }

    private void addHorarioView() {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        View horarioView = inflater.inflate(R.layout.item_horario, containerHorarios, false);

        Spinner spinnerDay = horarioView.findViewById(R.id.spinnerDay);
        LinearLayout llStartTime = horarioView.findViewById(R.id.llStartTime);
        LinearLayout llEndTime = horarioView.findViewById(R.id.llEndTime);
        TextView tvStartTime = horarioView.findViewById(R.id.tvStartTime);
        TextView tvEndTime = horarioView.findViewById(R.id.tvEndTime);
        Button btnRemoveHorario = horarioView.findViewById(R.id.btnRemoveHorario);

        llStartTime.setOnClickListener(v -> showTimePicker(tvStartTime));
        llEndTime.setOnClickListener(v -> showTimePicker(tvEndTime));

        ArrayAdapter<CharSequence> dayAdapter = ArrayAdapter.createFromResource(requireContext(),
                R.array.days_of_week, android.R.layout.simple_spinner_item);
        dayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDay.setAdapter(dayAdapter);

        btnRemoveHorario.setOnClickListener(v -> {
            if (containerHorarios.getChildCount() > 1) {
                containerHorarios.removeView(horarioView);
                refreshHorarioTitles();
            } else {
                Toast.makeText(getContext(), R.string.error_min_one_schedule, Toast.LENGTH_SHORT).show();
            }
        });

        containerHorarios.addView(horarioView);
        refreshHorarioTitles();
    }

    private void refreshHorarioTitles() {
        for (int i = 0; i < containerHorarios.getChildCount(); i++) {
            View v = containerHorarios.getChildAt(i);
            TextView tvTitle = v.findViewById(R.id.tvHorarioTitle);
            if (tvTitle != null) {
                tvTitle.setText(getString(R.string.schedule_item_title) + " #" + (i + 1));
            }
        }
    }

    private void showTimePicker(TextView textView) {
        String currentTime = textView.getText().toString();
        int hour = 8;
        int minute = 0;
        try {
            String[] parts = currentTime.split(":");
            hour = Integer.parseInt(parts[0]);
            minute = Integer.parseInt(parts[1]);
        } catch (Exception ignored) {}

        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(hour)
                .setMinute(minute)
                .setTitleText(R.string.select_hour_title)
                .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
                .build();

        picker.addOnPositiveButtonClickListener(v -> {
            textView.setText(String.format(Locale.getDefault(), "%02d:%02d", picker.getHour(), picker.getMinute()));
        });

        picker.show(getParentFragmentManager(), "TIME_PICKER");
    }

    private void saveSubject() {
        String subjectName = etSubjectName.getText().toString().trim();
        String groupName = etGroup.getText().toString().trim();
        String teacherName = etTeacher != null ? etTeacher.getText().toString().trim() : "";
        
        if (groupName.isEmpty()) {
            groupName = null;
        }
        if (teacherName.isEmpty()) {
            teacherName = null;
        }

        if (subjectName.isEmpty()) {
            Toast.makeText(requireContext(), R.string.error_subject_name_required, Toast.LENGTH_SHORT).show();
            return;
        }

        ClassItem subject = new ClassItem(UUID.randomUUID().toString(), subjectName, groupName, selectedColorHex);
        subject.setTeacher(teacherName);
        List<ClassItem.ScheduleSession> sessions = new ArrayList<>();
        
        for (int i = 0; i < containerHorarios.getChildCount(); i++) {
            View horarioView = containerHorarios.getChildAt(i);
            Spinner spinnerDay = horarioView.findViewById(R.id.spinnerDay);
            TextView tvStartTime = horarioView.findViewById(R.id.tvStartTime);
            TextView tvEndTime = horarioView.findViewById(R.id.tvEndTime);
            android.widget.EditText etSessionClassroom = horarioView.findViewById(R.id.etClassroom);

            String day = spinnerDay.getSelectedItem().toString();
            String startTime = tvStartTime.getText().toString();
            String endTime = tvEndTime.getText().toString();
            String sessionClassroom = etSessionClassroom.getText().toString().trim();

            if (validateInput(startTime, endTime)) {
                ClassItem.ScheduleSession session = new ClassItem.ScheduleSession(UUID.randomUUID().toString(), day, startTime, endTime, sessionClassroom);
                sessions.add(session);
            } else {
                return; // Detener si hay error en este horario
            }
        }

        subject.setSchedules(sessions);
        List<ClassItem> result = new ArrayList<>();
        result.add(subject);

        if (listener != null) {
            listener.onSubjectAdded(result);
        }

        dismiss();
    }

    private long timeStringToMinutes(String time) {
        if(time.isEmpty()) return 0;
        String[] parts = time.split(":");
        return (Long.parseLong(parts[0]) * 60) + Long.parseLong(parts[1]);
    }

    private boolean validateInput(String startTime, String endTime) {
        if (timeStringToMinutes(startTime) >= timeStringToMinutes(endTime)) {
            Toast.makeText(requireContext(), R.string.error_time_range, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }
}
