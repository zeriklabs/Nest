package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.Resources;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

import com.pixelfox.agenda.utils.LocaleHelper;

public class AddReminderBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_REMINDER = "arg_reminder";
    private static final String ARG_INITIAL_DATE = "arg_initial_date";
    private static final String ARG_IS_IMPORT = "arg_is_import";

    private EditText etTitle, etLocation, etDescription, etRepeatCount;
    private TextView tvDate, tvDateLabel, tvEndDate, tvTime, tvRepeat, tvDialogTitle, tvRepeatEndDate;
    private TextView tvEndTime, tvTimeLabel, tvEndTimeLabel, tvAlertsLabel;
    private ChipGroup chipGroupCategory, chipGroupAlerts, chipGroupEndOption, chipGroupDays;
    private LinearLayout layoutRepeatOptions, layoutRepeatCount, layoutRepeatEndDate, layoutEventEnd, layoutEventOptions, layoutTime, layoutDaysOfWeek, layoutEndDate, layoutEndTime;
    private SwitchMaterial switchUrgent, switchAllDay;
    private Calendar calendar;
    private Calendar eventEndCalendar;
    private Calendar endCalendar; // used for end time
    private Calendar repeatEndCalendar;
    private OnReminderSavedListener listener;
    private Reminder reminderToEdit;
    private boolean isImportMode = false;
    private List<Integer> selectedAlerts = new ArrayList<>();
    
    private boolean isDataChanged = false;
    private boolean isDiscardDialogOpen = false;

    private final int[] alertValues = {0, 60, 120, 1440, 2880, 7200, 10080, -1};

    public interface OnReminderSavedListener {
        void onReminderSaved(@Nullable Reminder savedReminder);
    }

    public static AddReminderBottomSheet newInstance(@Nullable Reminder reminder, @Nullable Calendar initialDate) {
        return newInstance(reminder, initialDate, false);
    }

    public static AddReminderBottomSheet newInstance(@Nullable Reminder reminder, @Nullable Calendar initialDate, boolean isImport) {
        AddReminderBottomSheet fragment = new AddReminderBottomSheet();
        Bundle args = new Bundle();
        if (reminder != null) {
            args.putSerializable(ARG_REMINDER, reminder);
        }
        if (initialDate != null) {
            args.putSerializable(ARG_INITIAL_DATE, initialDate);
        }
        args.putBoolean(ARG_IS_IMPORT, isImport);
        fragment.setArguments(args);
        return fragment;
    }

    public void setOnReminderSavedListener(OnReminderSavedListener listener) {
        this.listener = listener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            reminderToEdit = (Reminder) getArguments().getSerializable(ARG_REMINDER);
            Calendar initialDate = (Calendar) getArguments().getSerializable(ARG_INITIAL_DATE);
            isImportMode = getArguments().getBoolean(ARG_IS_IMPORT, false);
            calendar = Calendar.getInstance();
            if (initialDate != null) {
                calendar.setTimeInMillis(initialDate.getTimeInMillis());
            }
        } else {
            calendar = Calendar.getInstance();
        }
        eventEndCalendar = (Calendar) calendar.clone();
        endCalendar = (Calendar) calendar.clone();
        endCalendar.add(Calendar.HOUR_OF_DAY, 1);
        repeatEndCalendar = (Calendar) calendar.clone();
        repeatEndCalendar.add(Calendar.MONTH, 1);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_add_reminder, container, false);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            FrameLayout bottomSheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                
                ViewGroup.LayoutParams layoutParams = bottomSheet.getLayoutParams();
                if (layoutParams != null) {
                    layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
                }
                bottomSheet.setLayoutParams(layoutParams);
            }
        });

        // Manejar el botón/gesto Atrás del sistema
        dialog.getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleCancelAction();
            }
        });

        return dialog;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvDialogTitle = view.findViewById(R.id.tvDialogTitle);
        etTitle = view.findViewById(R.id.etTitle);
        etLocation = view.findViewById(R.id.etLocation);
        etDescription = view.findViewById(R.id.etDescription);
        tvDate = view.findViewById(R.id.tvDate);
        tvDateLabel = view.findViewById(R.id.tvDateLabel);
        tvEndDate = view.findViewById(R.id.tvEndDate);
        tvTime = view.findViewById(R.id.tvTime);
        tvTimeLabel = view.findViewById(R.id.tvTimeLabel);
        tvEndTime = view.findViewById(R.id.tvEndTime);
        tvEndTimeLabel = view.findViewById(R.id.tvEndTimeLabel);
        tvRepeat = view.findViewById(R.id.tvRepeat);
        chipGroupCategory = view.findViewById(R.id.chipGroupCategory);
        chipGroupAlerts = view.findViewById(R.id.chipGroupAlerts);
        switchUrgent = view.findViewById(R.id.switchUrgent);

        layoutTime = view.findViewById(R.id.layoutTime);
        layoutEndDate = view.findViewById(R.id.layoutEndDate);
        layoutEndTime = view.findViewById(R.id.layoutEndTime);
        layoutEventOptions = view.findViewById(R.id.layoutEventOptions);
        layoutEventEnd = view.findViewById(R.id.layoutEventEnd);
        switchAllDay = view.findViewById(R.id.switchAllDay);
        tvAlertsLabel = view.findViewById(R.id.tvAlertsLabel);

        layoutRepeatOptions = view.findViewById(R.id.layoutRepeatOptions);
        chipGroupEndOption = view.findViewById(R.id.chipGroupEndOption);
        layoutRepeatCount = view.findViewById(R.id.layoutRepeatCount);
        layoutRepeatEndDate = view.findViewById(R.id.layoutRepeatEndDate);
        etRepeatCount = view.findViewById(R.id.etRepeatCount);
        tvRepeatEndDate = view.findViewById(R.id.tvRepeatEndDate);
        layoutDaysOfWeek = view.findViewById(R.id.layoutDaysOfWeek);
        chipGroupDays = view.findViewById(R.id.chipGroupDays);

        setupRepetitionUI();
        setupCategoryUI();
        setupAllDayUI();
        setupChangeListeners();

        if (reminderToEdit != null) {
            setupEditMode();
            if (isImportMode) {
                tvDialogTitle.setText(R.string.import_task_title);
            }
        } else {
            updateDateLabel();
            updateEndDateLabel();
            updateTimeLabel();
            updateEventTimeLabels();
            updateRepeatEndDateLabel();
            addAlert(15);
        }
        
        isDataChanged = false;

        view.findViewById(R.id.btnClose).setOnClickListener(v -> handleCancelAction());
        view.findViewById(R.id.layoutDate).setOnClickListener(v -> showM3DatePicker(calendar, () -> {
            updateDateLabel();
            if (switchAllDay.isChecked()) {
                eventEndCalendar.setTime(calendar.getTime());
                updateEndDateLabel();
            }
        }));
        layoutEndDate.setOnClickListener(v -> showM3DatePicker(eventEndCalendar, this::updateEndDateLabel));
        view.findViewById(R.id.layoutTime).setOnClickListener(v -> showM3TimePicker(calendar, this::updateTimeLabel));
        layoutEndTime.setOnClickListener(v -> showM3TimePicker(endCalendar, this::updateEventTimeLabels));
        view.findViewById(R.id.btnSave).setOnClickListener(v -> saveReminder());
        view.findViewById(R.id.layoutRepeat).setOnClickListener(v -> showRepeatOptions());
        layoutRepeatEndDate.setOnClickListener(v -> showM3DatePicker(repeatEndCalendar, this::updateRepeatEndDateLabel));
        view.findViewById(R.id.chipAddAlert).setOnClickListener(v -> showMultiAlertOptions());

        // Manejar el gesto de cerrar (swipe) para interceptar si hay cambios
        BottomSheetDialog dialog = (BottomSheetDialog) getDialog();
        if (dialog != null) {
            BottomSheetBehavior<FrameLayout> behavior = dialog.getBehavior();
            behavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
                @Override public void onStateChanged(@NonNull View bottomSheet, int newState) {
                    if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                        if (isDataChanged) {
                            behavior.setHideable(false);
                            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                            dialog.show();
                            handleCancelAction();
                        } else {
                            dismiss();
                        }
                    }
                }
                @Override public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                    // Interceptar si el usuario arrastra y hay cambios
                    if (isDataChanged && slideOffset < 0.95f && behavior.isHideable() &&
                        behavior.getState() == BottomSheetBehavior.STATE_DRAGGING) {
                        behavior.setHideable(false);
                        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                        handleCancelAction();
                    }
                }
            });
        }
    }

    private void setupChangeListeners() {
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { isDataChanged = true; }
            @Override public void afterTextChanged(Editable s) {}
        };
        etTitle.addTextChangedListener(watcher);
        etLocation.addTextChangedListener(watcher);
        etDescription.addTextChangedListener(watcher);
        etRepeatCount.addTextChangedListener(watcher);
        
        switchUrgent.setOnCheckedChangeListener((b, isChecked) -> {
            isDataChanged = true;
            if (b.isPressed() && isChecked && !NotificationHelper.canUseFullScreenIntent(requireContext())) {
                showFullScreenPermissionDialog();
            }
        });
    }

    private void showFullScreenPermissionDialog() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.full_screen_permission_title)
                .setMessage(R.string.full_screen_permission_message)
                .setPositiveButton(R.string.action_open_settings, (dialog, which) ->
                        NotificationHelper.openFullScreenIntentSettings(requireContext()))
                .setNegativeButton(R.string.btn_later, null)
                .show();
    }

    private void handleCancelAction() {
        if (!isDataChanged) {
            dismiss();
            return;
        }

        if (isDiscardDialogOpen) return;
        isDiscardDialogOpen = true;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.discard_changes_title)
                .setMessage(R.string.discard_changes_msg)
                .setPositiveButton(R.string.btn_discard, (dialog, which) -> {
                    isDiscardDialogOpen = false;
                    isDataChanged = false;
                    BottomSheetDialog d = (BottomSheetDialog) getDialog();
                    if (d != null) {
                        d.getBehavior().setHideable(true);
                    }
                    dismiss();
                })
                .setNegativeButton(R.string.btn_continue_editing, (dialog, which) -> {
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

    private void setupRepetitionUI() {
        chipGroupEndOption.setOnCheckedStateChangeListener((group, checkedIds) -> {
            isDataChanged = true;
            int id = checkedIds.isEmpty() ? -1 : checkedIds.get(0);
            layoutRepeatCount.setVisibility(id == R.id.chipEndCount ? View.VISIBLE : View.GONE);
            layoutRepeatEndDate.setVisibility(id == R.id.chipEndDate ? View.VISIBLE : View.GONE);
        });
        
        chipGroupDays.setOnCheckedStateChangeListener((group, checkedIds) -> isDataChanged = true);
    }

    private void setupCategoryUI() {
        chipGroupCategory.setOnCheckedStateChangeListener((group, checkedIds) -> {
            isDataChanged = true;
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            updateUIForCategory(id);
        });
    }

    private void updateUIForCategory(int checkedId) {
        boolean isEvent = checkedId == R.id.chipEvent;
        layoutEventOptions.setVisibility(isEvent ? View.VISIBLE : View.GONE);
        
        if (isEvent) {
            boolean isAllDay = switchAllDay.isChecked();
            tvDateLabel.setText(isAllDay ? R.string.date : R.string.start_label);
            tvTimeLabel.setText(R.string.start_time_label);
            tvAlertsLabel.setVisibility(View.GONE);
            chipGroupAlerts.setVisibility(View.GONE);
            
            layoutTime.setVisibility(isAllDay ? View.GONE : View.VISIBLE);
            layoutEndTime.setVisibility(isAllDay ? View.GONE : View.VISIBLE);
            layoutEndDate.setVisibility(isAllDay ? View.GONE : View.VISIBLE);
        } else {
            tvDateLabel.setText(R.string.date);
            tvTimeLabel.setText(R.string.hour);
            layoutTime.setVisibility(View.VISIBLE);
            tvAlertsLabel.setVisibility(View.VISIBLE);
            chipGroupAlerts.setVisibility(View.VISIBLE);
            layoutEndDate.setVisibility(View.GONE);
            layoutEndTime.setVisibility(View.GONE);
        }
    }

    private void setupAllDayUI() {
        switchAllDay.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isDataChanged = true;
            layoutTime.setVisibility(isChecked ? View.GONE : View.VISIBLE);
            layoutEndTime.setVisibility(isChecked ? View.GONE : View.VISIBLE);
            layoutEndDate.setVisibility(isChecked ? View.GONE : View.VISIBLE);
            
            tvDateLabel.setText(isChecked ? R.string.date : R.string.start_label);

            if (isChecked) {
                eventEndCalendar.setTime(calendar.getTime());
                updateEndDateLabel();
            }
        });
    }

    private void setupEditMode() {
        tvDialogTitle.setText(R.string.edit_task);
        etTitle.setText(reminderToEdit.getTitle());
        etLocation.setText(reminderToEdit.getLocation());
        etDescription.setText(reminderToEdit.getDescription());
        switchUrgent.setChecked(reminderToEdit.isUrgent());
        tvRepeat.setText(reminderToEdit.getRepetition() != null ? reminderToEdit.getRepetition() : getString(R.string.never_label));
        
        layoutRepeatOptions.setVisibility(!getString(R.string.never_label).equals(tvRepeat.getText().toString()) ? View.VISIBLE : View.GONE);
        layoutDaysOfWeek.setVisibility(getString(R.string.weekly_label).equals(tvRepeat.getText().toString()) ? View.VISIBLE : View.GONE);

        if (reminderToEdit.getDaysOfWeek() != null) {
            for (int day : reminderToEdit.getDaysOfWeek()) {
                Chip dayChip = chipGroupDays.findViewById(getResources().getIdentifier("day_" + day, "id", requireContext().getPackageName()));
                if (dayChip != null) dayChip.setChecked(true);
            }
        }

        if (reminderToEdit.getAlerts() != null) {
            for (int alert : reminderToEdit.getAlerts()) {
                addAlert(alert);
            }
        }

        Locale appLocale = LocaleHelper.getAppLocale(requireContext());
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", appLocale);
        SimpleDateFormat sdfTime = new SimpleDateFormat("HH:mm", appLocale);

        try {
            if (reminderToEdit.getDate() != null && !reminderToEdit.getDate().isEmpty()) {
                calendar.setTime(sdfDate.parse(reminderToEdit.getDate()));
            }
            if (reminderToEdit.getEndDate() != null && !reminderToEdit.getEndDate().isEmpty()) {
                eventEndCalendar.setTime(sdfDate.parse(reminderToEdit.getEndDate()));
            } else {
                eventEndCalendar.setTime(calendar.getTime());
            }
            if (reminderToEdit.getTime() != null && !reminderToEdit.getTime().isEmpty()) {
                Calendar t = Calendar.getInstance(); t.setTime(sdfTime.parse(reminderToEdit.getTime()));
                calendar.set(Calendar.HOUR_OF_DAY, t.get(Calendar.HOUR_OF_DAY));
                calendar.set(Calendar.MINUTE, t.get(Calendar.MINUTE));
            }
            if (reminderToEdit.getStartTime() != null && !reminderToEdit.getStartTime().isEmpty()) {
                Calendar t = Calendar.getInstance(); t.setTime(sdfTime.parse(reminderToEdit.getStartTime()));
                calendar.set(Calendar.HOUR_OF_DAY, t.get(Calendar.HOUR_OF_DAY));
                calendar.set(Calendar.MINUTE, t.get(Calendar.MINUTE));
            }
            if (reminderToEdit.getEndTime() != null && !reminderToEdit.getEndTime().isEmpty()) {
                Calendar t = Calendar.getInstance(); t.setTime(sdfTime.parse(reminderToEdit.getEndTime()));
                endCalendar.set(Calendar.HOUR_OF_DAY, t.get(Calendar.HOUR_OF_DAY));
                endCalendar.set(Calendar.MINUTE, t.get(Calendar.MINUTE));
            }
        } catch (ParseException e) {
            e.printStackTrace(); 
        }

        updateDateLabel();
        updateEndDateLabel();
        updateTimeLabel();
        updateEventTimeLabels();

        switchAllDay.setChecked(reminderToEdit.isAllDay());

        String internalCategory = reminderToEdit.getCategory();
        if (internalCategory != null) {
            for (int i = 0; i < chipGroupCategory.getChildCount(); i++) {
                Chip chip = (Chip) chipGroupCategory.getChildAt(i);
                String chipCategoryInternal = StorageHelper.getInternalCategory(requireContext(), chip.getText().toString());
                if (chipCategoryInternal.equalsIgnoreCase(internalCategory)) {
                    chip.setChecked(true);
                    updateUIForCategory(chip.getId());
                    break;
                }
            }
        }
        
        isDataChanged = false;
    }

    private void addAlert(int minutes) {
        if (selectedAlerts.contains(minutes)) return;
        selectedAlerts.add(minutes);
        Collections.sort(selectedAlerts);

        Chip chip = new Chip(requireContext());
        chip.setText(formatMinutes(minutes));
        chip.setCloseIconVisible(true);
        chip.setOnCloseIconClickListener(v -> {
            selectedAlerts.remove(Integer.valueOf(minutes));
            chipGroupAlerts.removeView(chip);
            isDataChanged = true;
        });
        
        chipGroupAlerts.addView(chip, chipGroupAlerts.getChildCount() - 1);
        isDataChanged = true;
    }

    private void showMultiAlertOptions() {
        String[] options = {
                getString(R.string.at_the_time),
                getString(R.string.hours_before, 1),
                getString(R.string.hours_before, 2),
                getString(R.string.days_before, 1),
                getString(R.string.days_before, 2),
                getString(R.string.days_before, 5),
                getString(R.string.weeks_before, 1),
                getString(R.string.custom_label)
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.early_alerts_label)
                .setItems(options, (dialog, which) -> {
                    if (which == options.length - 1) {
                        showCustomAlertDialog();
                    } else {
                        addAlert(alertValues[which]);
                    }
                })
                .show();
    }

    private void showCustomAlertDialog() {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_custom_alert, null);
        android.widget.NumberPicker npValue = view.findViewById(R.id.npValue);
        android.widget.NumberPicker npUnit = view.findViewById(R.id.npUnit);
        npValue.setMinValue(1); npValue.setMaxValue(60);
        String[] units = {
                getString(R.string.unit_minutes),
                getString(R.string.unit_hours),
                getString(R.string.unit_days),
                getString(R.string.unit_weeks)
        };
        npUnit.setMinValue(0); npUnit.setMaxValue(units.length - 1);
        npUnit.setDisplayedValues(units);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.custom_alert_title)
                .setView(view)
                .setPositiveButton(R.string.add, (dialog, which) -> {
                    int val = npValue.getValue();
                    int unitIdx = npUnit.getValue();
                    int totalMinutes = val;
                    if (unitIdx == 1) totalMinutes *= 60;
                    else if (unitIdx == 2) totalMinutes *= 1440;
                    else if (unitIdx == 3) totalMinutes *= 10080;
                    addAlert(totalMinutes);
                })
                .setNegativeButton(R.string.btn_back, (dialog, which) -> showMultiAlertOptions())
                .show();
    }

    private String formatMinutes(int min) {
        if (min == 0) return getString(R.string.at_the_time);
        if (min < 60) return getString(R.string.min_before, min);
        if (min < 1440) return getString(R.string.hours_before, (min/60));
        if (min < 10080) return getString(R.string.days_before, (min/1440));
        return getString(R.string.weeks_before, (min/10080));
    }

    private void showM3DatePicker(Calendar targetCalendar, Runnable updateAction) {
        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText("Seleccionar fecha")
                .setSelection(targetCalendar.getTimeInMillis()).build();
        datePicker.addOnPositiveButtonClickListener(selection -> {
            Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            utc.setTimeInMillis(selection);
            targetCalendar.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH));
            updateAction.run();
            isDataChanged = true;
        });
        datePicker.show(getChildFragmentManager(), "DATE_PICKER");
    }

    private void showM3TimePicker(Calendar targetCalendar, Runnable updateAction) {
        MaterialTimePicker timePicker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
                .setHour(targetCalendar.get(Calendar.HOUR_OF_DAY))
                .setMinute(targetCalendar.get(Calendar.MINUTE))
                .setTitleText("Seleccionar hora").build();
        timePicker.addOnPositiveButtonClickListener(v -> {
            targetCalendar.set(Calendar.HOUR_OF_DAY, timePicker.getHour());
            targetCalendar.set(Calendar.MINUTE, timePicker.getMinute());
            updateAction.run();
            isDataChanged = true;
        });
        timePicker.show(getChildFragmentManager(), "TIME_PICKER");
    }

    private void showRepeatOptions() {
        String[] options = {
                getString(R.string.never_label),
                getString(R.string.daily_label),
                getString(R.string.weekly_label),
                getString(R.string.monthly_label),
                getString(R.string.yearly_label)
        };
        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.repeat_label)
                .setItems(options, (dialog, which) -> {
                    String selected = options[which];
                    tvRepeat.setText(selected);
                    layoutRepeatOptions.setVisibility(getString(R.string.never_label).equals(selected) ? View.GONE : View.VISIBLE);
                    layoutDaysOfWeek.setVisibility(getString(R.string.weekly_label).equals(selected) ? View.VISIBLE : View.GONE);
                    isDataChanged = true;
                }).show();
    }

    private void updateDateLabel() {
        SimpleDateFormat sdf = LocaleHelper.getSimpleDateFormat(requireContext(), "dd/MM/yyyy");
        tvDate.setText(sdf.format(calendar.getTime()));
    }

    private void updateEndDateLabel() {
        SimpleDateFormat sdf = LocaleHelper.getSimpleDateFormat(requireContext(), "dd/MM/yyyy");
        tvEndDate.setText(sdf.format(eventEndCalendar.getTime()));
    }

    private void updateTimeLabel() {
        SimpleDateFormat sdf = LocaleHelper.getSimpleDateFormat(requireContext(), "HH:mm");
        tvTime.setText(sdf.format(calendar.getTime()));
    }

    private void updateEventTimeLabels() {
        SimpleDateFormat sdf = LocaleHelper.getSimpleDateFormat(requireContext(), "HH:mm");
        tvEndTime.setText(sdf.format(endCalendar.getTime()));
    }

    private void updateRepeatEndDateLabel() {
        SimpleDateFormat sdf = LocaleHelper.getSimpleDateFormat(requireContext(), "dd/MM/yyyy");
        tvRepeatEndDate.setText(sdf.format(repeatEndCalendar.getTime()));
    }

    private void saveReminder() {
        String title = etTitle.getText().toString().trim();
        if (TextUtils.isEmpty(title)) { etTitle.setError(getString(R.string.error_required)); return; }

        int checkedId = chipGroupCategory.getCheckedChipId();
        String category = checkedId != View.NO_ID ? ((Chip) chipGroupCategory.findViewById(checkedId)).getText().toString() : "Tarea";
        String repetition = tvRepeat.getText().toString();

        List<Reminder> list = StorageHelper.loadTasks(requireContext());
        AlarmHelper alarmHelper = new AlarmHelper(requireContext());
        Locale appLocale = LocaleHelper.getAppLocale(requireContext());
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", appLocale);
        SimpleDateFormat sdfTime = new SimpleDateFormat("HH:mm", appLocale);

        Reminder savedReminder = null;

        if (reminderToEdit != null && !isImportMode) {
            for (Reminder r : list) {
                if (r.getId().equals(reminderToEdit.getId())) {
                    updateReminderFields(r, title, category, repetition, sdfDate, sdfTime);
                    alarmHelper.setAlarms(r);
                    savedReminder = r;
                    break;
                }
            }
        } else {
            Reminder r = createReminderBase(title, category, repetition, sdfDate, sdfTime);
            
            if (!"Nunca".equals(repetition)) {
                int endOptionId = chipGroupEndOption.getCheckedChipId();
                if (endOptionId == R.id.chipEndCount) {
                    try {
                        int count = Integer.parseInt(etRepeatCount.getText().toString());
                        r.setRepetitionCount(count > 0 ? count - 1 : 0);
                    } catch (Exception e) { r.setRepetitionCount(0); }
                } else if (endOptionId == R.id.chipEndDate) {
                    r.setRepetitionEndDate(sdfDate.format(repeatEndCalendar.getTime()));
                    r.setRepetitionCount(-1);
                } else {
                    r.setRepetitionCount(-1);
                }

                if ("Semanalmente".equals(repetition)) {
                    List<Integer> days = new ArrayList<>();
                    for (int i = 0; i < chipGroupDays.getChildCount(); i++) {
                        Chip chip = (Chip) chipGroupDays.getChildAt(i);
                        if (chip.isChecked()) {
                            String idStr = getResources().getResourceEntryName(chip.getId());
                            int dayNum = Integer.parseInt(idStr.substring(idStr.lastIndexOf("_") + 1));
                            days.add(dayNum);
                        }
                    }
                    r.setDaysOfWeek(days);
                }
            } else {
                r.setRepetitionCount(0);
            }

            list.add(r);
            alarmHelper.setAlarms(r);
            savedReminder = r;
        }

        if (savedReminder != null) {
            long eventId = CalendarSyncHelper.syncReminderToCalendar(requireContext(), savedReminder);
            if (eventId != -1) {
                savedReminder.setGoogleCalendarEventId(eventId);
            }
        }

        StorageHelper.saveTasks(requireContext(), list);
        if (listener != null) listener.onReminderSaved(savedReminder);
        isDataChanged = false;
        dismiss();
    }

    private void updateReminderFields(Reminder r, String title, String category, String repetition, SimpleDateFormat sdfDate, SimpleDateFormat sdfTime) {
        String internalCategory = StorageHelper.getInternalCategory(requireContext(), category);
        String internalRepetition = StorageHelper.getInternalRepetition(requireContext(), repetition);

        r.setTitle(title);
        r.setDate(sdfDate.format(calendar.getTime()));
        if ("Evento".equals(internalCategory)) {
            r.setEndDate(sdfDate.format(eventEndCalendar.getTime()));
            r.setAllDay(switchAllDay.isChecked());
            if (!r.isAllDay()) {
                r.setStartTime(sdfTime.format(calendar.getTime()));
                r.setEndTime(sdfTime.format(endCalendar.getTime()));
            } else {
                r.setStartTime(null);
                r.setEndTime(null);
            }
            r.setTime(null);
            r.setAlerts(new ArrayList<>());
        } else {
            r.setEndDate(null);
            r.setTime(sdfTime.format(calendar.getTime()));
            r.setAllDay(false);
            r.setStartTime(null);
            r.setEndTime(null);
            r.setAlerts(new ArrayList<>(selectedAlerts));
        }
        r.setLocation(etLocation.getText().toString().trim());
        r.setDescription(etDescription.getText().toString().trim());
        r.setCategory(internalCategory);
        r.setRepetition(internalRepetition);
        r.setUrgent(switchUrgent.isChecked());

        if (!"Nunca".equals(internalRepetition)) {
            int endOptionId = chipGroupEndOption.getCheckedChipId();
            if (endOptionId == R.id.chipEndCount) {
                try {
                    int count = Integer.parseInt(etRepeatCount.getText().toString());
                    r.setRepetitionCount(count > 0 ? count - 1 : 0);
                } catch (Exception e) { r.setRepetitionCount(0); }
            } else if (endOptionId == R.id.chipEndDate) {
                r.setRepetitionEndDate(sdfDate.format(repeatEndCalendar.getTime()));
                r.setRepetitionCount(-1);
            } else {
                r.setRepetitionCount(-1);
            }

            if ("Semanalmente".equals(internalRepetition)) {
                List<Integer> days = new ArrayList<>();
                for (int i = 0; i < chipGroupDays.getChildCount(); i++) {
                    Chip chip = (Chip) chipGroupDays.getChildAt(i);
                    if (chip.isChecked()) {
                        String idStr = getResources().getResourceEntryName(chip.getId());
                        int dayNum = Integer.parseInt(idStr.substring(idStr.lastIndexOf("_") + 1));
                        days.add(dayNum);
                    }
                }
                r.setDaysOfWeek(days);
            } else {
                r.setDaysOfWeek(new ArrayList<>());
            }
        } else {
            r.setRepetitionCount(0);
            r.setDaysOfWeek(new ArrayList<>());
        }
    }

    private Reminder createReminderBase(String title, String category, String repetition, SimpleDateFormat sdfDate, SimpleDateFormat sdfTime) {
        String internalCategory = StorageHelper.getInternalCategory(requireContext(), category);
        String internalRepetition = StorageHelper.getInternalRepetition(requireContext(), repetition);
        
        Reminder r = new Reminder(title, sdfDate.format(calendar.getTime()), sdfTime.format(calendar.getTime()), etDescription.getText().toString().trim(), internalCategory, internalRepetition);
        if ("Evento".equals(internalCategory)) {
            r.setEndDate(sdfDate.format(eventEndCalendar.getTime()));
            r.setAllDay(switchAllDay.isChecked());
            if (!r.isAllDay()) {
                r.setStartTime(sdfTime.format(calendar.getTime()));
                r.setEndTime(sdfTime.format(endCalendar.getTime()));
            }
            r.setTime(null);
            r.setAlerts(new ArrayList<>());
        } else {
            r.setEndDate(null);
            r.setAlerts(new ArrayList<>(selectedAlerts));
        }
        r.setLocation(etLocation.getText().toString().trim());
        r.setUrgent(switchUrgent.isChecked());
        return r;
    }
}
