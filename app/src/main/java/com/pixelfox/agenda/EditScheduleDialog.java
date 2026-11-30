package com.pixelfox.agenda;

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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class EditScheduleDialog extends BottomSheetDialogFragment {

    private static final String ARG_CLASS_ITEM = "class_item";

    private EditText etEditSubject, etEditGroupName, etEditTeacher;
    private LinearLayout horariosContainer;
    private View viewEditSelectedColor;
    private String selectedColorHex = "#1A237E";
    
    private ClassItem initialClassItem;
    private boolean isDataChanged = false;
    private boolean isDiscardDialogOpen = false;

    private OnScheduleEditedListener onScheduleEditedListener;

    private final String[] subjectColors = {
            "#B71C1C", "#880E4F", "#4A148C", "#311B92", "#1A237E",
            "#0D47A1", "#01579B", "#006064", "#004D40", "#1B5E20",
            "#33691E", "#827717", "#F57F17", "#FF6F00", "#E65100",
            "#BF360C", "#3E2723", "#424242", "#263238", "#212121"
    };

    public interface OnScheduleEditedListener {
        void onScheduleEdited(ClassItem editedClass);
    }

    public void setOnScheduleEditedListener(OnScheduleEditedListener listener) {
        this.onScheduleEditedListener = listener;
    }

    public static EditScheduleDialog newInstance(ClassItem classItem) {
        EditScheduleDialog fragment = new EditScheduleDialog();
        Bundle args = new Bundle();
        args.putSerializable(ARG_CLASS_ITEM, classItem);
        fragment.setArguments(args);
        return fragment;
    }

    public static EditScheduleDialog newInstance(ClassItem classItem, ClassItem.ScheduleSession session) {
        // Ignoramos la sesión específica y siempre mostramos todas
        return newInstance(classItem);
    }

    @NonNull
    @Override
    public android.app.Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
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
                                handleDismiss();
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
                            handleDismiss();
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
                handleDismiss();
            }
        });

        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_edit_schedule, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        etEditSubject = view.findViewById(R.id.etEditSubject);
        etEditGroupName = view.findViewById(R.id.etEditGroupName);
        etEditTeacher = view.findViewById(R.id.etEditTeacher);
        horariosContainer = view.findViewById(R.id.horariosContainer);
        viewEditSelectedColor = view.findViewById(R.id.viewEditSelectedColor);
        View btnSaveChanges = view.findViewById(R.id.btnSaveChanges);
        View btnCancelEdit = view.findViewById(R.id.btnCancelEdit);
        MaterialButton btnAddHorario = view.findViewById(R.id.btnAddHorario);

        if (getArguments() != null) {
            initialClassItem = (ClassItem) getArguments().getSerializable(ARG_CLASS_ITEM);
            
            if (initialClassItem != null) {
                etEditSubject.setText(initialClassItem.getSubject());
                etEditGroupName.setText(initialClassItem.getGroupName());
                if (etEditTeacher != null) etEditTeacher.setText(initialClassItem.getTeacher());
                
                if (initialClassItem.getColor() != null) {
                    selectedColorHex = initialClassItem.getColor();
                    updateSelectedColorPreview();
                }

                horariosContainer.removeAllViews();
                for (ClassItem.ScheduleSession session : initialClassItem.getSchedules()) {
                    addHorarioView(session);
                }

                if (initialClassItem.getSchedules().isEmpty()) {
                    addHorarioView(null);
                }
            }
        }

        viewEditSelectedColor.setOnClickListener(v -> showColorPickerDialog());
        btnAddHorario.setOnClickListener(v -> addHorarioView(null));
        btnCancelEdit.setOnClickListener(v -> handleDismiss());
        btnSaveChanges.setOnClickListener(v -> saveChanges());
        
        setupChangeListeners();
    }

    private void setupChangeListeners() {
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { isDataChanged = true; }
            @Override public void afterTextChanged(android.text.Editable s) {}
        };
        etEditSubject.addTextChangedListener(watcher);
        etEditGroupName.addTextChangedListener(watcher);
        if (etEditTeacher != null) etEditTeacher.addTextChangedListener(watcher);
    }

    private void handleDismiss() {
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
                    saveChanges();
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

    private boolean hasUnsavedChanges() {
        if (initialClassItem == null) return false;

        String currentSubject = etEditSubject.getText().toString().trim();
        String currentGroup = etEditGroupName.getText().toString().trim();
        String currentTeacher = etEditTeacher != null ? etEditTeacher.getText().toString().trim() : "";
        
        if (!currentSubject.equals(initialClassItem.getSubject())) return true;
        
        String initialGroup = initialClassItem.getGroupName() != null ? initialClassItem.getGroupName() : "";
        if (!currentGroup.equals(initialGroup)) return true;

        String initialTeacher = initialClassItem.getTeacher() != null ? initialClassItem.getTeacher() : "";
        if (!currentTeacher.equals(initialTeacher)) return true;

        if (!selectedColorHex.equalsIgnoreCase(initialClassItem.getColor())) return true;

        if (horariosContainer.getChildCount() != initialClassItem.getSchedules().size()) return true;

        for (int i = 0; i < horariosContainer.getChildCount(); i++) {
            View v = horariosContainer.getChildAt(i);
            ClassItem.ScheduleSession initialSession = initialClassItem.getSchedules().get(i);
            
            Spinner spinnerDay = v.findViewById(R.id.spinnerDay);
            TextView tvStartTime = v.findViewById(R.id.tvStartTime);
            TextView tvEndTime = v.findViewById(R.id.tvEndTime);
            EditText etClassroom = v.findViewById(R.id.etClassroom);

            String currentDay = StorageHelper.getSpanishDayName(spinnerDay.getSelectedItemPosition());
            if (!currentDay.equals(initialSession.getDay())) return true;
            if (!tvStartTime.getText().toString().equals(initialSession.getStartTime())) return true;
            if (!tvEndTime.getText().toString().equals(initialSession.getEndTime())) return true;
            
            String initialRoom = initialSession.getClassroom() != null ? initialSession.getClassroom() : "";
            if (!etClassroom.getText().toString().trim().equals(initialRoom)) return true;
        }

        return false;
    }

    private void showUnsavedChangesDialog() {
        handleDismiss();
    }

    private void addHorarioView(ClassItem.ScheduleSession session) {
        isDataChanged = true;
        LayoutInflater inflater = LayoutInflater.from(getContext());
        View horarioView = inflater.inflate(R.layout.item_horario, horariosContainer, false);
        
        Spinner spinnerDay = horarioView.findViewById(R.id.spinnerDay);
        LinearLayout llStartTime = horarioView.findViewById(R.id.llStartTime);
        LinearLayout llEndTime = horarioView.findViewById(R.id.llEndTime);
        TextView tvStartTime = horarioView.findViewById(R.id.tvStartTime);
        TextView tvEndTime = horarioView.findViewById(R.id.tvEndTime);
        EditText etSessionClassroom = horarioView.findViewById(R.id.etClassroom);

        ArrayAdapter<CharSequence> dayAdapter = ArrayAdapter.createFromResource(requireContext(),
                R.array.days_of_week, android.R.layout.simple_spinner_item);
        dayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDay.setAdapter(dayAdapter);

        if (session != null) {
            int dayIndex = StorageHelper.getDayIndexRobust(session.getDay());
            if (dayIndex != -1) spinnerDay.setSelection(dayIndex);
            
            tvStartTime.setText(session.getStartTime());
            tvEndTime.setText(session.getEndTime());
            etSessionClassroom.setText(session.getClassroom());
        }

        llStartTime.setOnClickListener(v -> showTimePicker(tvStartTime));
        llEndTime.setOnClickListener(v -> showTimePicker(tvEndTime));

        horarioView.findViewById(R.id.btnRemoveHorario).setOnClickListener(v -> {
            if (horariosContainer.getChildCount() > 1) {
                horariosContainer.removeView(horarioView);
                isDataChanged = true;
                refreshHorarioTitles();
            } else {
                Toast.makeText(getContext(), R.string.error_min_one_schedule, Toast.LENGTH_SHORT).show();
            }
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

        picker.addOnPositiveButtonClickListener(v -> textView.setText(String.format(Locale.getDefault(), "%02d:%02d", picker.getHour(), picker.getMinute())));

        picker.show(getChildFragmentManager(), "TIME_PICKER");
    }

    private void updateSelectedColorPreview() {
        if (viewEditSelectedColor != null) {
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(Color.parseColor(selectedColorHex));
            viewEditSelectedColor.setBackground(shape);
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

    private void saveChanges() {
        String subjectName = etEditSubject.getText().toString().trim();
        String groupName = etEditGroupName.getText().toString().trim();
        String teacherName = etEditTeacher != null ? etEditTeacher.getText().toString().trim() : "";
        if (teacherName.isEmpty()) teacherName = null;

        if (subjectName.isEmpty()) {
            etEditSubject.setError(getString(R.string.error_required));
            return;
        }

        if (getArguments() == null) return;
        ClassItem originalSubject = (ClassItem) getArguments().getSerializable(ARG_CLASS_ITEM);
        if (originalSubject == null) return;

        List<ClassItem.ScheduleSession> newSessions = new ArrayList<>();
        List<ClassItem> allSubjects = StorageHelper.loadClasses(requireContext());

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
            String classroom = etSessionClassroom.getText().toString().trim();

            if (timeStringToMinutes(startTime) >= timeStringToMinutes(endTime)) {
                Toast.makeText(requireContext(), R.string.error_time_range, Toast.LENGTH_SHORT).show();
                return;
            }

            ClassItem.ScheduleSession session = new ClassItem.ScheduleSession(
                UUID.randomUUID().toString(), day, startTime, endTime, classroom);

            if (isOverlappingGlobal(session, originalSubject.getId(), allSubjects)) {
                String localizedDay = StorageHelper.getLocalizedDayName(getContext(), day);
                Toast.makeText(getContext(), getString(R.string.error_schedule_conflict_format, localizedDay, startTime, endTime), Toast.LENGTH_LONG).show();
                return;
            }

            if (isOverlappingLocal(session, newSessions)) {
                String localizedDay = StorageHelper.getLocalizedDayName(getContext(), day);
                Toast.makeText(getContext(), getString(R.string.error_schedule_conflict_format, localizedDay, startTime, endTime), Toast.LENGTH_LONG).show();
                return;
            }

            newSessions.add(session);
        }

        for (ClassItem s : allSubjects) {
            if (s.getId().equals(originalSubject.getId())) {
                s.setSubject(subjectName);
                s.setGroupName(groupName);
                s.setTeacher(teacherName);
                s.setColor(selectedColorHex);
                s.setSchedules(newSessions);
                
                StorageHelper.saveClasses(requireContext(), allSubjects);
                if (onScheduleEditedListener != null) {
                    onScheduleEditedListener.onScheduleEdited(s);
                }
                break;
            }
        }
        isDataChanged = false; // Reset flag after success
        dismiss();
    }

    private long timeStringToMinutes(String time) {
        if(time == null || time.isEmpty()) return 0;
        String[] parts = time.split(":");
        return (Long.parseLong(parts[0]) * 60) + Long.parseLong(parts[1]);
    }

    private boolean isOverlappingGlobal(ClassItem.ScheduleSession newSession, String currentSubjectId, List<ClassItem> allSubjects) {
        long newStart = timeStringToMinutes(newSession.getStartTime());
        long newEnd = timeStringToMinutes(newSession.getEndTime());
        
        for (ClassItem subject : allSubjects) {
            if (subject.getId().equals(currentSubjectId)) continue;

            for (ClassItem.ScheduleSession existingSession : subject.getSchedules()) {
                if (StorageHelper.getDayIndexRobust(existingSession.getDay()) == StorageHelper.getDayIndexRobust(newSession.getDay())) {
                    long existingStart = timeStringToMinutes(existingSession.getStartTime());
                    long existingEnd = timeStringToMinutes(existingSession.getEndTime());
                    if (newStart < existingEnd && existingStart < newEnd) return true;
                }
            }
        }
        return false;
    }

    private boolean isOverlappingLocal(ClassItem.ScheduleSession session, List<ClassItem.ScheduleSession> currentSessions) {
        long newStart = timeStringToMinutes(session.getStartTime());
        long newEnd = timeStringToMinutes(session.getEndTime());
        
        for (ClassItem.ScheduleSession other : currentSessions) {
            if (StorageHelper.getDayIndexRobust(other.getDay()) == StorageHelper.getDayIndexRobust(session.getDay())) {
                long existingStart = timeStringToMinutes(other.getStartTime());
                long existingEnd = timeStringToMinutes(other.getEndTime());
                if (newStart < existingEnd && existingStart < newEnd) return true;
            }
        }
        return false;
    }
}
