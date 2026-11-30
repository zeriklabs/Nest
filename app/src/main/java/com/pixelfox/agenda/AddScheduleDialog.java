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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class AddScheduleDialog extends BottomSheetDialogFragment {

    public interface OnScheduleAddedListener {
        void onScheduleAdded(List<ClassItem> classItems);
    }

    private OnScheduleAddedListener listener;
    private String singleGroupName;
    private final List<ClassItem> existingSubjects;
    private LinearLayout horariosContainer;
    private View viewSelectedColor;
    private String selectedColorHex = "#1A237E";
    private EditText etGroup, etSubject, etTeacher;
    private boolean isDataChanged = false;
    private boolean isDiscardDialogOpen = false;

    private final String[] subjectColors = {
            "#B71C1C", "#880E4F", "#4A148C", "#311B92", "#1A237E",
            "#0D47A1", "#01579B", "#006064", "#004D40", "#1B5E20",
            "#33691E", "#827717", "#F57F17", "#FF6F00", "#E65100",
            "#BF360C", "#3E2723", "#424242", "#263238", "#212121"
    };

    public AddScheduleDialog(String singleGroupName, List<ClassItem> existingSubjects) {
        this.singleGroupName = singleGroupName;
        this.existingSubjects = existingSubjects != null ? existingSubjects : new ArrayList<>();
    }

    public AddScheduleDialog(List<ClassItem> existingSubjects) {
        this.singleGroupName = null;
        this.existingSubjects = existingSubjects != null ? existingSubjects : new ArrayList<>();
    }

    public void setOnScheduleAddedListener(OnScheduleAddedListener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        
        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            FrameLayout bottomSheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                
                behavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
                    @Override
                    public void onStateChanged(@NonNull View bottomSheet, int newState) {
                        if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                            if (isDataChanged) {
                                behavior.setHideable(false);
                                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                                handleCancelAction();
                            } else {
                                dismiss();
                            }
                        }
                    }

                    @Override
                    public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                        if (isDataChanged && slideOffset < 0.95f && behavior.isHideable() && 
                            behavior.getState() == BottomSheetBehavior.STATE_DRAGGING) {
                            behavior.setHideable(false);
                            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                            handleCancelAction();
                        }
                    }
                });

                ViewGroup.LayoutParams layoutParams = bottomSheet.getLayoutParams();
                if (layoutParams != null) {
                    layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
                }
                bottomSheet.setLayoutParams(layoutParams);
            }
        });

        // Manejar el botón Atrás físico del dispositivo
        dialog.getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleCancelAction();
            }
        });

        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_add_schedule, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        etGroup = view.findViewById(R.id.etGroup);
        etSubject = view.findViewById(R.id.etSubject);
        etTeacher = view.findViewById(R.id.etTeacher);
        horariosContainer = view.findViewById(R.id.horariosContainer);
        viewSelectedColor = view.findViewById(R.id.viewSelectedColor);

        if (singleGroupName != null) {
            etGroup.setText(singleGroupName);
            etGroup.setEnabled(false);
        }

        setupChangeListeners();
        updateSelectedColorPreview();
        viewSelectedColor.setOnClickListener(v -> showColorPickerDialog());

        addHorarioView();

        view.findViewById(R.id.btnAddHorario).setOnClickListener(v -> addHorarioView());
        view.findViewById(R.id.btnCancelSchedule).setOnClickListener(v -> handleCancelAction());
        view.findViewById(R.id.btnAddSchedule).setOnClickListener(v -> {
            String group = etGroup.getText().toString().trim();
            if (group.isEmpty()) group = null;
            String subjectName = etSubject.getText().toString().trim();
            String teacherName = etTeacher != null ? etTeacher.getText().toString().trim() : "";
            if (teacherName.isEmpty()) teacherName = null;

            if (subjectName.isEmpty()) {
                etSubject.setError(getString(R.string.error_required));
                return;
            }

            ClassItem subject = new ClassItem(UUID.randomUUID().toString(), subjectName, group, selectedColorHex);
            subject.setTeacher(teacherName);
            List<ClassItem.ScheduleSession> newSessions = new ArrayList<>();

            for (int i = 0; i < horariosContainer.getChildCount(); i++) {
                View horarioView = horariosContainer.getChildAt(i);
                Spinner spinnerDay = horarioView.findViewById(R.id.spinnerDay);
                TextView tvStartTime = horarioView.findViewById(R.id.tvStartTime);
                TextView tvEndTime = horarioView.findViewById(R.id.tvEndTime);
                EditText etSessionClassroom = horarioView.findViewById(R.id.etClassroom);

                int dayPosition = spinnerDay.getSelectedItemPosition();
                String day = StorageHelper.getSpanishDayName(dayPosition);
                String startTime = tvStartTime.getText().toString();
                String endTime = tvEndTime.getText().toString();
                String sessionClassroom = etSessionClassroom.getText().toString().trim();

                if (validateInput(startTime, endTime)) {
                    ClassItem.ScheduleSession session = new ClassItem.ScheduleSession(UUID.randomUUID().toString(), day, startTime, endTime, sessionClassroom);
                    
                    if (isOverlapping(session, newSessions)) {
                        String localizedDay = StorageHelper.getLocalizedDayName(getContext(), day);
                        Toast.makeText(getContext(), getString(R.string.error_schedule_conflict_format, localizedDay, startTime, endTime), Toast.LENGTH_LONG).show();
                        return;
                    }
                    newSessions.add(session);
                } else return;
            }

            subject.setSchedules(newSessions);
            List<ClassItem> result = new ArrayList<>();
            result.add(subject);

            if (listener != null) listener.onScheduleAdded(result);
            dismiss();
        });
    }

    private void setupChangeListeners() {
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { isDataChanged = true; }
            @Override public void afterTextChanged(android.text.Editable s) {}
        };
        etSubject.addTextChangedListener(watcher);
        etGroup.addTextChangedListener(watcher);
        if (etTeacher != null) etTeacher.addTextChangedListener(watcher);
    }

    private void handleCancelAction() {
        if (!isDataChanged) {
            dismiss();
            return;
        }

        if (isDiscardDialogOpen) return;
        isDiscardDialogOpen = true;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.unsaved_changes_title)
                .setMessage(R.string.unsaved_changes_msg)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    isDiscardDialogOpen = false;
                    View btnAdd = getView() != null ? getView().findViewById(R.id.btnAddSchedule) : null;
                    if (btnAdd != null) btnAdd.performClick();
                })
                .setNegativeButton(R.string.action_discard, (dialog, which) -> {
                    isDiscardDialogOpen = false;
                    isDataChanged = false;
                    BottomSheetDialog d = (BottomSheetDialog) getDialog();
                    if (d != null) {
                        d.getBehavior().setHideable(true);
                    }
                    dismiss();
                })
                .setNeutralButton(R.string.action_keep_editing, (dialog, which) -> {
                    isDiscardDialogOpen = false;
                    BottomSheetDialog d = (BottomSheetDialog) getDialog();
                    if (d != null) {
                        d.getBehavior().setHideable(true);
                        d.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
                    }
                })
                .setOnCancelListener(dialog -> isDiscardDialogOpen = false)
                .setCancelable(false)
                .show();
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
                isDataChanged = true;
                updateSelectedColorPreview();
                dialog.dismiss();
            });
            colorGrid.addView(colorView);
        }
        dialog.show();
    }

    private void addHorarioView() {
        isDataChanged = true;
        LayoutInflater inflater = LayoutInflater.from(getContext());
        View horarioView = inflater.inflate(R.layout.item_horario, horariosContainer, false);
        Spinner spinnerDay = horarioView.findViewById(R.id.spinnerDay);
        LinearLayout llStartTime = horarioView.findViewById(R.id.llStartTime);
        LinearLayout llEndTime = horarioView.findViewById(R.id.llEndTime);
        TextView tvStartTime = horarioView.findViewById(R.id.tvStartTime);
        TextView tvEndTime = horarioView.findViewById(R.id.tvEndTime);

        llStartTime.setOnClickListener(v -> showTimePicker(tvStartTime));
        llEndTime.setOnClickListener(v -> showTimePicker(tvEndTime));

        ArrayAdapter<CharSequence> dayAdapter = ArrayAdapter.createFromResource(requireContext(),
                R.array.days_of_week, android.R.layout.simple_spinner_item);
        dayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDay.setAdapter(dayAdapter);

        horarioView.findViewById(R.id.btnRemoveHorario).setOnClickListener(v -> {
            if (horariosContainer.getChildCount() > 1) {
                horariosContainer.removeView(horarioView);
                isDataChanged = true;
                refreshHorarioTitles();
            } else Toast.makeText(getContext(), R.string.error_min_one_schedule, Toast.LENGTH_SHORT).show();
        });
        horariosContainer.addView(horarioView);
        refreshHorarioTitles();
    }

    private void refreshHorarioTitles() {
        for (int i = 0; i < horariosContainer.getChildCount(); i++) {
            View v = horariosContainer.getChildAt(i);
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
            isDataChanged = true;
        });

        picker.show(getParentFragmentManager(), "TIME_PICKER");
    }

    private long timeStringToMinutes(String time) {
        if(time == null || time.isEmpty()) return 0;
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

    private boolean isOverlapping(ClassItem.ScheduleSession newSession, List<ClassItem.ScheduleSession> currentNewSessions) {
        long newStart = timeStringToMinutes(newSession.getStartTime());
        long newEnd = timeStringToMinutes(newSession.getEndTime());
        
        for (ClassItem subject : existingSubjects) {
            for (ClassItem.ScheduleSession existingSession : subject.getSchedules()) {
                if (StorageHelper.getDayIndexRobust(existingSession.getDay()) == StorageHelper.getDayIndexRobust(newSession.getDay())) {
                    long existingStart = timeStringToMinutes(existingSession.getStartTime());
                    long existingEnd = timeStringToMinutes(existingSession.getEndTime());
                    if (newStart < existingEnd && existingStart < newEnd) return true;
                }
            }
        }
        
        if (currentNewSessions != null) {
            for (ClassItem.ScheduleSession otherSession : currentNewSessions) {
                if (StorageHelper.getDayIndexRobust(otherSession.getDay()) == StorageHelper.getDayIndexRobust(newSession.getDay())) {
                    long otherStart = timeStringToMinutes(otherSession.getStartTime());
                    long otherEnd = timeStringToMinutes(otherSession.getEndTime());
                    if (newStart < otherEnd && otherStart < newEnd) return true;
                }
            }
        }
        return false;
    }
}
