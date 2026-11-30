package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class PublishPostDialog extends BottomSheetDialogFragment {

    public interface OnPostPublishedListener {
        void onPublish(String title, String content, GroupPost.Type type, String date, String time, String category, List<String> options, long expiry, String location, String repeat, int repeatCount, String repeatEndDate, List<Integer> daysOfWeek, List<Integer> alerts, boolean urgent, String startTime, String endTime, boolean allDay);
    }

    private OnPostPublishedListener listener;
    private GroupPost postToEdit;
    
    private EditText etTitle, etContent, etTaskLocation, etTaskRepeatCount;
    private TextView tvTaskDateDisplay, tvTaskTimeDisplay, tvTaskRepeat, tvTaskRepeatEndDate;
    private TextView tvStartTime, tvEndTime, tvTaskTimeLabel, tvAlertsLabel, tvContentLabel;
    private ChipGroup chipGroupCategory, chipGroupAlerts, chipGroupTaskEndOption, chipGroupTaskDays;
    private LinearLayout layoutTaskRepeatOptions, layoutTaskRepeatCount, layoutTaskRepeatEndDate, layoutTaskDaysOfWeek, layoutEventTimes, layoutEventOptions, layoutTaskTime, layoutTaskDetails, layoutTaskUrgent;
    private SwitchMaterial switchUrgent, switchTaskAllDay;
    private AutoCompleteTextView actvType, actvPollDuration;
    
    private List<Integer> selectedAlerts = new ArrayList<>();
    private List<EditText> dynamicOptions = new ArrayList<>();
    private LinearLayout containerOptions;
    
    private Calendar calendar;
    private Calendar startCalendar, endCalendar;
    private Calendar repeatEndCalendar;
    
    private boolean isDataChanged = false;
    private boolean isDiscardDialogOpen = false;

    public static PublishPostDialog newInstance(GroupPost postToEdit) {
        PublishPostDialog fragment = new PublishPostDialog();
        fragment.postToEdit = postToEdit;
        return fragment;
    }

    public void setOnPostPublishedListener(OnPostPublishedListener listener) {
        this.listener = listener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        calendar = Calendar.getInstance();
        startCalendar = (Calendar) calendar.clone();
        endCalendar = (Calendar) calendar.clone();
        endCalendar.add(Calendar.HOUR_OF_DAY, 1);
        repeatEndCalendar = (Calendar) calendar.clone();
        repeatEndCalendar.add(Calendar.MONTH, 1);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_publish_post, container, false);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            FrameLayout bottomSheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                // Hacer el contenedor transparente para que no "flote" nada visualmente
                bottomSheet.setBackgroundResource(android.R.color.transparent);
                
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setFitToContents(true);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                
                if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    ViewGroup.LayoutParams layoutParams = bottomSheet.getLayoutParams();
                    if (layoutParams != null) {
                        layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    }
                    bottomSheet.setLayoutParams(layoutParams);
                }
            }
        });

        // Manejar el botón/gesto Atrás del sistema para el diálogo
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

        etTitle = view.findViewById(R.id.etPostTitle);
        etContent = view.findViewById(R.id.etPostContent);
        tvContentLabel = view.findViewById(R.id.tvContentLabel);
        actvType = view.findViewById(R.id.actvPostType);
        
        LinearLayout layoutPoll = view.findViewById(R.id.layoutPollOptions);
        layoutTaskDetails = view.findViewById(R.id.layoutTaskDetails);
        layoutTaskUrgent = view.findViewById(R.id.layoutTaskUrgent);
        
        View layoutTaskDate = view.findViewById(R.id.layoutTaskDate);
        layoutTaskTime = view.findViewById(R.id.layoutTaskTime);
        tvTaskTimeLabel = view.findViewById(R.id.tvTaskTimeLabel);
        tvTaskDateDisplay = view.findViewById(R.id.tvTaskDateDisplay);
        tvTaskTimeDisplay = view.findViewById(R.id.tvTaskTimeDisplay);
        
        layoutEventOptions = view.findViewById(R.id.layoutEventOptions);
        layoutEventTimes = view.findViewById(R.id.layoutEventTimes);
        switchTaskAllDay = view.findViewById(R.id.switchTaskAllDay);
        tvStartTime = view.findViewById(R.id.tvTaskStartTimeDisplay);
        tvEndTime = view.findViewById(R.id.tvTaskEndTimeDisplay);
        tvAlertsLabel = view.findViewById(R.id.tvTaskAlertsLabel);

        etTaskLocation = view.findViewById(R.id.etTaskLocation);
        View layoutTaskRepeat = view.findViewById(R.id.layoutTaskRepeat);
        tvTaskRepeat = view.findViewById(R.id.tvTaskRepeat);
        chipGroupAlerts = view.findViewById(R.id.chipGroupTaskAlerts);
        chipGroupCategory = view.findViewById(R.id.chipGroupTaskCategory);
        switchUrgent = view.findViewById(R.id.switchTaskUrgent);

        layoutTaskRepeatOptions = view.findViewById(R.id.layoutTaskRepeatOptions);
        chipGroupTaskEndOption = view.findViewById(R.id.chipGroupTaskEndOption);
        layoutTaskRepeatCount = view.findViewById(R.id.layoutTaskRepeatCount);
        layoutTaskRepeatEndDate = view.findViewById(R.id.layoutTaskRepeatEndDate);
        etTaskRepeatCount = view.findViewById(R.id.etTaskRepeatCount);
        tvTaskRepeatEndDate = view.findViewById(R.id.tvTaskRepeatEndDate);
        layoutTaskDaysOfWeek = view.findViewById(R.id.layoutTaskDaysOfWeek);
        chipGroupTaskDays = view.findViewById(R.id.chipGroupTaskDays);

        containerOptions = view.findViewById(R.id.containerOptions);
        MaterialButton btnAddOption = view.findViewById(R.id.btnAddOption);

        dynamicOptions.clear();
        dynamicOptions.add(view.findViewById(R.id.etOption1));
        dynamicOptions.add(view.findViewById(R.id.etOption2));
        
        setupChangeListeners();

        btnAddOption.setOnClickListener(v -> {
            if (dynamicOptions.size() < 7) {
                addOptionField(null);
                if (dynamicOptions.size() >= 7) btnAddOption.setVisibility(View.GONE);
            }
        });

        actvPollDuration = view.findViewById(R.id.actvPollDuration);
        TextView btnPublish = view.findViewById(R.id.btnPublish);

        String[] types = {
                getString(R.string.post_type),
                getString(R.string.note_type),
                getString(R.string.task_type),
                getString(R.string.poll_type)
        };
        actvType.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, types));
        
        String[] durations = {
                getString(R.string.duration_1h),
                getString(R.string.duration_6h),
                getString(R.string.duration_1d),
                getString(R.string.duration_3d),
                getString(R.string.duration_1w),
                getString(R.string.duration_none)
        };
        actvPollDuration.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, durations));
        
        if (postToEdit == null) {
            actvPollDuration.setText(durations[2], false); // Por defecto 1 día para nuevas encuestas
        }

        if (postToEdit == null) {
            updateDateLabel();
            updateTimeLabel();
            updateEventTimeLabels();
            updateRepeatEndDateLabel();
            addAlert(15);
        } else {
            setupEditMode(view, layoutPoll, btnPublish);
        }
        
        isDataChanged = false;

        layoutTaskDate.setOnClickListener(v -> showM3DatePicker(calendar, this::updateDateLabel));
        layoutTaskTime.setOnClickListener(v -> showM3TimePicker(calendar, this::updateTimeLabel));
        view.findViewById(R.id.layoutTaskStartTime).setOnClickListener(v -> showM3TimePicker(startCalendar, this::updateEventTimeLabels));
        view.findViewById(R.id.layoutTaskEndTime).setOnClickListener(v -> showM3TimePicker(endCalendar, this::updateEventTimeLabels));
        layoutTaskRepeatEndDate.setOnClickListener(v -> showM3DatePicker(repeatEndCalendar, this::updateRepeatEndDateLabel));

        switchTaskAllDay.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isDataChanged = true;
            layoutEventTimes.setVisibility(isChecked ? View.GONE : View.VISIBLE);
            refreshBottomSheet();
        });

        chipGroupCategory.setOnCheckedStateChangeListener((group, checkedIds) -> {
            isDataChanged = true;
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            updateUIForCategory(id);
            refreshBottomSheet();
        });

        layoutTaskRepeat.setOnClickListener(v -> showRepeatOptions());

        chipGroupTaskEndOption.setOnCheckedStateChangeListener((group, checkedIds) -> {
            isDataChanged = true;
            int id = checkedIds.isEmpty() ? -1 : checkedIds.get(0);
            layoutTaskRepeatCount.setVisibility(id == R.id.chipTaskEndCount ? View.VISIBLE : View.GONE);
            layoutTaskRepeatEndDate.setVisibility(id == R.id.chipTaskEndDate ? View.VISIBLE : View.GONE);
            refreshBottomSheet();
        });

        view.findViewById(R.id.chipAddTaskAlert).setOnClickListener(v -> showMultiAlertOptions());

        actvType.setOnItemClickListener((parent, v, position, id) -> {
            String selected = types[position];
            updateTypeUI(selected, etTitle, etContent, tvContentLabel, layoutPoll, layoutTaskDetails, layoutTaskUrgent, btnPublish);
            isDataChanged = true;
            refreshBottomSheet();
        });

        btnPublish.setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            String content = etContent.getText().toString().trim();
            String typeStr = actvType.getText().toString();

            GroupPost.Type type = GroupPost.Type.ANNOUNCEMENT;
            if (typeStr.equals(getString(R.string.note_type))) type = GroupPost.Type.NOTE;
            else if (typeStr.equals(getString(R.string.task_type))) type = GroupPost.Type.TASK;
            else if (typeStr.equals(getString(R.string.poll_type))) type = GroupPost.Type.POLL;

            if (type == GroupPost.Type.ANNOUNCEMENT) {
                if (title.isEmpty() && content.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.error_content_required, Toast.LENGTH_SHORT).show();
                    return;
                }
            } else if (type == GroupPost.Type.NOTE) {
                if (content.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.error_note_empty, Toast.LENGTH_SHORT).show();
                    return;
                }
            } else if (type == GroupPost.Type.TASK) {
                if (title.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.error_task_name_required, Toast.LENGTH_SHORT).show();
                    return;
                }
            } else if (type == GroupPost.Type.POLL) {
                if (title.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.error_poll_question_required, Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            List<String> options = new ArrayList<>();
            if (type == GroupPost.Type.POLL) {
                for (EditText et : dynamicOptions) {
                    String opt = et.getText().toString().trim();
                    if (!opt.isEmpty()) options.add(opt);
                }
                if (options.size() < 2) {
                    Toast.makeText(requireContext(), R.string.error_poll_min_options, Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            String category = getString(R.string.task_label);
            int checkedId = chipGroupCategory.getCheckedChipId();
            if (checkedId == R.id.chipTaskCategoryReminder) category = getString(R.string.reminder_text);
            else if (checkedId == R.id.chipTaskCategoryTask) category = getString(R.string.task_label);
            else if (checkedId == R.id.chipTaskCategoryProject) category = getString(R.string.project_label);
            else if (checkedId == R.id.chipTaskCategoryExam) category = getString(R.string.exam_label);
            else if (checkedId == R.id.chipTaskCategoryEvent) category = getString(R.string.event_label);

            String repetition = tvTaskRepeat.getText().toString();
            int repeatCount = 0;
            String repeatEndDateStr = null;
            List<Integer> daysOfWeek = new ArrayList<>();

            if (!getString(R.string.never_label).equals(repetition)) {
                int endOptionId = chipGroupTaskEndOption.getCheckedChipId();
                if (endOptionId == R.id.chipTaskEndCount) {
                    try {
                        int count = Integer.parseInt(etTaskRepeatCount.getText().toString());
                        repeatCount = count > 0 ? count - 1 : 0;
                    } catch (Exception e) { repeatCount = 0; }
                } else if (endOptionId == R.id.chipTaskEndDate) {
                    SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
                    repeatEndDateStr = sdf.format(repeatEndCalendar.getTime());
                    repeatCount = -1;
                } else {
                    repeatCount = -1;
                }

                if (getString(R.string.weekly_label).equals(repetition)) {
                    for (int i = 0; i < chipGroupTaskDays.getChildCount(); i++) {
                        Chip chip = (Chip) chipGroupTaskDays.getChildAt(i);
                        if (chip.isChecked()) {
                            String idStr = getResources().getResourceEntryName(chip.getId());
                            int dayNum = Integer.parseInt(idStr.substring(idStr.lastIndexOf("_") + 1));
                            daysOfWeek.add(dayNum);
                        }
                    }
                }
            }

            long expiry = 0;
            if (type == GroupPost.Type.POLL) {
                String durationStr = actvPollDuration.getText().toString();
                long now = System.currentTimeMillis();
                if (getString(R.string.duration_1h).equals(durationStr)) expiry = now + (3600 * 1000L);
                else if (getString(R.string.duration_6h).equals(durationStr)) expiry = now + (6 * 3600 * 1000L);
                else if (getString(R.string.duration_1d).equals(durationStr)) expiry = now + (24 * 3600 * 1000L);
                else if (getString(R.string.duration_3d).equals(durationStr)) expiry = now + (3 * 24 * 3600 * 1000L);
                else if (getString(R.string.duration_1w).equals(durationStr)) expiry = now + (7 * 24 * 3600 * 1000L);
            }

            if (listener != null) {
                listener.onPublish(title, content, type, tvTaskDateDisplay.getText().toString(), tvTaskTimeDisplay.getText().toString(), 
                        category, options, expiry, etTaskLocation.getText().toString(), repetition, repeatCount,
                        repeatEndDateStr, daysOfWeek, selectedAlerts, switchUrgent.isChecked(),
                        tvStartTime.getText().toString(), tvEndTime.getText().toString(), switchTaskAllDay.isChecked());
            }
            isDataChanged = false;
            dismiss();
        });
        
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

    private void refreshBottomSheet() {
        View view = getView();
        if (view != null) {
            view.post(() -> {
                Dialog d = getDialog();
                if (d instanceof BottomSheetDialog) {
                    View sheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                    if (sheet != null) {
                        BottomSheetBehavior behavior = BottomSheetBehavior.from(sheet);
                        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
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
        etContent.addTextChangedListener(watcher);
        etTaskLocation.addTextChangedListener(watcher);
        etTaskRepeatCount.addTextChangedListener(watcher);
        for (EditText et : dynamicOptions) et.addTextChangedListener(watcher);
        
        switchUrgent.setOnCheckedChangeListener((b, isChecked) -> isDataChanged = true);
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

    private void setupEditMode(View view, View layoutPoll, TextView btnPublish) {
        etTitle.setText(postToEdit.getTitle());
        etContent.setText(postToEdit.getContent());
        
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        SimpleDateFormat sdfTime = new SimpleDateFormat("HH:mm", Locale.getDefault());

        String typeStr = getString(R.string.post_type);
        if (postToEdit.getType() == GroupPost.Type.NOTE) typeStr = getString(R.string.note_type);
        else if (postToEdit.getType() == GroupPost.Type.TASK) typeStr = getString(R.string.task_type);
        else if (postToEdit.getType() == GroupPost.Type.POLL) typeStr = getString(R.string.poll_type);
        
        actvType.setText(typeStr, false);
        updateTypeUI(typeStr, etTitle, etContent, tvContentLabel, layoutPoll, layoutTaskDetails, layoutTaskUrgent, btnPublish);

        if (postToEdit.getType() == GroupPost.Type.POLL) {
            List<String> options = postToEdit.getPollOptions();
            if (options != null) {
                for (int i = 0; i < options.size(); i++) {
                    if (i < 2) {
                        dynamicOptions.get(i).setText(options.get(i));
                    } else {
                        addOptionField(options.get(i));
                    }
                }
            }
            
            if (postToEdit.getExpiryTimestamp() == 0) {
                actvPollDuration.setText(getString(R.string.duration_none), false);
            } else {
                // Si ya tiene vencimiento, intentamos mostrar la duración original aproximada
                long duration = postToEdit.getExpiryTimestamp() - postToEdit.getTimestamp();
                if (duration <= 3600 * 1000L) actvPollDuration.setText(getString(R.string.duration_1h), false);
                else if (duration <= 6 * 3600 * 1000L) actvPollDuration.setText(getString(R.string.duration_6h), false);
                else if (duration <= 24 * 3600 * 1000L) actvPollDuration.setText(getString(R.string.duration_1d), false);
                else if (duration <= 3 * 24 * 3600 * 1000L) actvPollDuration.setText(getString(R.string.duration_3d), false);
                else if (duration <= 7 * 24 * 3600 * 1000L) actvPollDuration.setText(getString(R.string.duration_1w), false);
                else actvPollDuration.setText(getString(R.string.duration_none), false);
            }
        }

        if (postToEdit.getType() == GroupPost.Type.TASK) {
            try {
                if (postToEdit.getTaskDate() != null && !postToEdit.getTaskDate().isEmpty()) {
                    calendar.setTime(sdfDate.parse(postToEdit.getTaskDate()));
                }
                if (postToEdit.getTaskTime() != null && !postToEdit.getTaskTime().isEmpty()) {
                    Calendar t = Calendar.getInstance(); t.setTime(sdfTime.parse(postToEdit.getTaskTime()));
                    calendar.set(Calendar.HOUR_OF_DAY, t.get(Calendar.HOUR_OF_DAY));
                    calendar.set(Calendar.MINUTE, t.get(Calendar.MINUTE));
                }
                if (postToEdit.getTaskStartTime() != null && !postToEdit.getTaskStartTime().isEmpty()) {
                    Calendar t = Calendar.getInstance(); t.setTime(sdfTime.parse(postToEdit.getTaskStartTime()));
                    startCalendar.set(Calendar.HOUR_OF_DAY, t.get(Calendar.HOUR_OF_DAY));
                    startCalendar.set(Calendar.MINUTE, t.get(Calendar.MINUTE));
                }
                if (postToEdit.getTaskEndTime() != null && !postToEdit.getTaskEndTime().isEmpty()) {
                    Calendar t = Calendar.getInstance(); t.setTime(sdfTime.parse(postToEdit.getTaskEndTime()));
                    endCalendar.set(Calendar.HOUR_OF_DAY, t.get(Calendar.HOUR_OF_DAY));
                    endCalendar.set(Calendar.MINUTE, t.get(Calendar.MINUTE));
                }
            } catch (Exception ignored) {}

            updateDateLabel();
            updateTimeLabel();
            updateEventTimeLabels();
            
            etTaskLocation.setText(postToEdit.getTaskLocation());
            String rep = postToEdit.getTaskRepeat() != null ? postToEdit.getTaskRepeat() : getString(R.string.never_label);
            tvTaskRepeat.setText(rep);
            layoutTaskRepeatOptions.setVisibility(getString(R.string.never_label).equals(rep) ? View.GONE : View.VISIBLE);
            layoutTaskDaysOfWeek.setVisibility(getString(R.string.weekly_label).equals(rep) ? View.VISIBLE : View.GONE);

            if (postToEdit.getTaskRepeatCount() >= 0) {
                etTaskRepeatCount.setText(String.valueOf(postToEdit.getTaskRepeatCount() + 1));
                if (postToEdit.getTaskRepeatEndDate() == null) {
                    chipGroupTaskEndOption.check(R.id.chipTaskEndCount);
                    layoutTaskRepeatCount.setVisibility(View.VISIBLE);
                }
            }
            
            if (postToEdit.getTaskRepeatEndDate() != null) {
                tvTaskRepeatEndDate.setText(postToEdit.getTaskRepeatEndDate());
                try {
                    repeatEndCalendar.setTime(sdfDate.parse(postToEdit.getTaskRepeatEndDate()));
                } catch (Exception ignored) {}
                chipGroupTaskEndOption.check(R.id.chipTaskEndDate);
                layoutTaskRepeatEndDate.setVisibility(View.VISIBLE);
            }

            if (postToEdit.getTaskDaysOfWeek() != null) {
                for (int day : postToEdit.getTaskDaysOfWeek()) {
                    int dayResId = getResources().getIdentifier("task_day_" + day, "id", requireContext().getPackageName());
                    if (dayResId != 0) {
                        Chip dayChip = chipGroupTaskDays.findViewById(dayResId);
                        if (dayChip != null) dayChip.setChecked(true);
                    }
                }
            }

            if (postToEdit.getTaskAlerts() != null) {
                for (int minutes : postToEdit.getTaskAlerts()) {
                    addAlert(minutes);
                }
            }

            switchUrgent.setChecked(postToEdit.isUrgent());
            switchTaskAllDay.setChecked(postToEdit.isTaskAllDay());

            if (postToEdit.getTaskCategory() != null) {
                for (int i = 0; i < chipGroupCategory.getChildCount(); i++) {
                    Chip chip = (Chip) chipGroupCategory.getChildAt(i);
                    if (chip.getText().toString().equalsIgnoreCase(postToEdit.getTaskCategory())) {
                        chip.setChecked(true);
                        updateUIForCategory(chip.getId());
                        break;
                    }
                }
            }
        }
        isDataChanged = false;
    }

    private void updateUIForCategory(int checkedId) {
        boolean isEvent = checkedId == R.id.chipTaskCategoryEvent;
        layoutEventOptions.setVisibility(isEvent ? View.VISIBLE : View.GONE);
        layoutTaskTime.setVisibility(isEvent ? View.GONE : View.VISIBLE);
        tvAlertsLabel.setVisibility(isEvent ? View.GONE : View.VISIBLE);
        chipGroupAlerts.setVisibility(isEvent ? View.GONE : View.VISIBLE);
        if (!isEvent) tvTaskTimeLabel.setText(R.string.hour);
    }

    private void updateTypeUI(String selected, EditText etTitle, EditText etContent, TextView tvContentLabel, View layoutPoll, View layoutTask, View layoutTaskUrgent, TextView btnPublish) {
        etTitle.setVisibility(View.VISIBLE); etContent.setVisibility(View.VISIBLE);
        tvContentLabel.setVisibility(View.GONE); layoutPoll.setVisibility(View.GONE);
        layoutTask.setVisibility(View.VISIBLE); layoutTaskUrgent.setVisibility(View.GONE);

        if (selected.equals(getString(R.string.post_type))) {
            etTitle.setHint(R.string.title); etContent.setHint(R.string.hint_post_content); layoutTask.setVisibility(View.GONE);
        } else if (selected.equals(getString(R.string.note_type))) {
            etTitle.setVisibility(View.GONE); etContent.setHint(R.string.hint_write_note); layoutTask.setVisibility(View.GONE);
        } else if (selected.equals(getString(R.string.task_type))) {
            etTitle.setHint(R.string.hint_subject_task); etContent.setHint(R.string.hint_additional_note);
            tvContentLabel.setVisibility(View.VISIBLE); layoutTask.setVisibility(View.VISIBLE); layoutTaskUrgent.setVisibility(View.VISIBLE);
        } else if (selected.equals(getString(R.string.poll_type))) {
            etTitle.setHint(R.string.hint_poll_question); etContent.setVisibility(View.GONE); layoutPoll.setVisibility(View.VISIBLE); layoutTask.setVisibility(View.GONE);
        }
        btnPublish.setVisibility(View.VISIBLE);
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
                    tvTaskRepeat.setText(selected);
                    layoutTaskRepeatOptions.setVisibility(getString(R.string.never_label).equals(selected) ? View.GONE : View.VISIBLE);
                    layoutTaskDaysOfWeek.setVisibility(getString(R.string.weekly_label).equals(selected) ? View.VISIBLE : View.GONE);
                    isDataChanged = true;
                    refreshBottomSheet();
                }).show();
    }

    private void showM3DatePicker(Calendar targetCalendar, Runnable updateAction) {
        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.select_date_title)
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
                .setTitleText(R.string.select_hour_title).build();
        timePicker.addOnPositiveButtonClickListener(v -> {
            targetCalendar.set(Calendar.HOUR_OF_DAY, timePicker.getHour());
            targetCalendar.set(Calendar.MINUTE, timePicker.getMinute());
            updateAction.run();
            isDataChanged = true;
        });
        timePicker.show(getChildFragmentManager(), "TIME_PICKER");
    }

    private void updateDateLabel() {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        tvTaskDateDisplay.setText(sdf.format(calendar.getTime()));
    }

    private void updateTimeLabel() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());
        tvTaskTimeDisplay.setText(sdf.format(calendar.getTime()));
    }

    private void updateEventTimeLabels() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());
        tvStartTime.setText(sdf.format(startCalendar.getTime()));
        tvEndTime.setText(sdf.format(endCalendar.getTime()));
    }

    private void updateRepeatEndDateLabel() {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        tvTaskRepeatEndDate.setText(sdf.format(repeatEndCalendar.getTime()));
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
            refreshBottomSheet();
        });
        chipGroupAlerts.addView(chip, chipGroupAlerts.getChildCount() - 1);
        isDataChanged = true;
        refreshBottomSheet();
    }

    private void showMultiAlertOptions() {
        String[] alertOptions = {
                getString(R.string.at_the_time),
                getString(R.string.hours_before, 1),
                getString(R.string.hours_before, 2),
                getString(R.string.days_before, 1),
                getString(R.string.days_before, 2),
                getString(R.string.days_before, 5),
                getString(R.string.weeks_before, 1)
        };
        int[] alertValues = {0, 60, 120, 1440, 2880, 7200, 10080};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.early_alerts_label)
                .setItems(alertOptions, (dialog, which) -> addAlert(alertValues[which]))
                .show();
    }

    private String formatMinutes(int min) {
        if (min == 0) return getString(R.string.at_the_time);
        if (min < 60) return getString(R.string.min_before, min);
        if (min < 1440) return getString(R.string.hours_before, (min/60));
        if (min < 10080) return getString(R.string.days_before, (min/1440));
        return getString(R.string.weeks_before, (min/10080));
    }

    private void addOptionField(@Nullable String text) {
        EditText et = new EditText(requireContext());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, (int) (8 * getResources().getDisplayMetrics().density));
        et.setLayoutParams(params); et.setBackgroundResource(R.drawable.input_field_background);
        et.setPadding((int) (16 * getResources().getDisplayMetrics().density), (int) (14 * getResources().getDisplayMetrics().density), (int) (16 * getResources().getDisplayMetrics().density), (int) (14 * getResources().getDisplayMetrics().density));
        et.setHint(getString(R.string.option_label) + " " + (dynamicOptions.size() + 1));
        if (text != null) et.setText(text);
        
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { isDataChanged = true; }
            @Override public void afterTextChanged(Editable s) {}
        });
        
        containerOptions.addView(et); dynamicOptions.add(et);
        isDataChanged = true;
        refreshBottomSheet();
    }
}
