package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.HorizontalScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetSequence;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.gson.Gson;

import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.pixelfox.agenda.utils.LocaleHelper;
import com.pixelfox.agenda.utils.DateUtils;
import com.pixelfox.agenda.utils.SchedulePatternHelper;
import java.util.TimeZone;
import java.util.TreeSet;

public class ScheduleFragment extends Fragment implements ClassDetailDialog.OnScheduleEditedListener {

    private LinearLayout timeColumn;
    private LinearLayout daysContainer;
    private LinearLayout headerDaysContainer;
    private HorizontalScrollView headerHorizontalScroll;
    private HorizontalScrollView contentHorizontalScroll;
    private List<ClassItem> classList;
    private ScrollView scheduleScrollView;
    private View llEmptySchedule;
    private View stickyHeaderContainer;
    private Button btnAñadirHorarioCompleto;
    private ListenerRegistration realTimeSync;

    private String[] days;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        days = getResources().getStringArray(R.array.days_of_week);
        return inflater.inflate(R.layout.fragment_schedule_redesigned, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        classList = StorageHelper.loadClasses(requireContext());
        if (classList == null) {
            classList = new ArrayList<>();
        }

        timeColumn = view.findViewById(R.id.time_column);
        daysContainer = view.findViewById(R.id.days_container);
        headerDaysContainer = view.findViewById(R.id.header_days_container);
        headerHorizontalScroll = view.findViewById(R.id.header_horizontal_scroll);
        contentHorizontalScroll = view.findViewById(R.id.content_horizontal_scroll);
        scheduleScrollView = view.findViewById(R.id.schedule_scroll_view);
        llEmptySchedule = view.findViewById(R.id.llEmptySchedule);
        stickyHeaderContainer = view.findViewById(R.id.sticky_header_container);

        // Sincronizar scrolls horizontales en ambas direcciones y desactivar eventos touch directos en el header
        if (headerHorizontalScroll != null && contentHorizontalScroll != null) {
            headerHorizontalScroll.setOnTouchListener((v, event) -> true); // Intercepta toques para que no deslice independiente

            contentHorizontalScroll.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                headerHorizontalScroll.scrollTo(scrollX, 0);
            });
        }

        Button btnAnadirClase = view.findViewById(R.id.btnAnadirClase);
        btnAñadirHorarioCompleto = view.findViewById(R.id.btnAñadirHorarioCompleto);
        ImageButton btnMoreOptions = view.findViewById(R.id.btnMoreOptions);

        btnAnadirClase.setOnClickListener(v -> showAddScheduleDialog());
        btnAñadirHorarioCompleto.setOnClickListener(v -> showAddCompleteScheduleBottomSheet());
        btnMoreOptions.setOnClickListener(this::showPopupMenu);

        // Construir la vista de inmediato para que sea visible al entrar
        updateScheduleView();

        // El scroll sí debe ser diferido para que la vista haya calculado sus dimensiones
        view.post(() -> {
            if (isAdded()) {
                scrollToEarliestClass();
            }
        });

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        sharedViewModel.getMainTourFinished().observe(getViewLifecycleOwner(), finished -> {
            if (finished != null) {
                if (finished) {
                    checkAndShowTour();
                } else {
                    isTourShowing = false;
                }
            }
        });

        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            realTimeSync = StorageHelper.startRealTimeSync(requireContext(), () -> {
                classList = StorageHelper.loadClasses(requireContext());
                updateScheduleView();
                scrollToEarliestClass();
            });
        }
    }

    private SharedViewModel sharedViewModel;
    private boolean isTourShowing = false;
    private Runnable tourRunnable;
    private final Handler tourHandler = new Handler(Looper.getMainLooper());

    private void checkAndShowTour() {
        if (!isAdded() || isTourShowing) return;

        // Bloquear si ya hay un tour activo de otra pestaña
        if (sharedViewModel != null && Boolean.TRUE.equals(sharedViewModel.getIsAnyTourActive().getValue())) {
            return;
        }

        SharedPreferences prefs = requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        if (prefs.getBoolean("tour_shown", false) && !prefs.getBoolean("tour_schedule_shown", false)) {
            isTourShowing = true;
            showScheduleTour();
        }
    }

    private void showScheduleTour() {
        if (!isAdded() || getView() == null) {
            isTourShowing = false;
            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
            return;
        }
        
        tourRunnable = () -> {
            if (!isAdded()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(true);

            View view = getView();
            if (view == null) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }
            
            View addClassBtn = view.findViewById(R.id.btnAñadirHorarioCompleto);
            View moreBtn = view.findViewById(R.id.btnMoreOptions);

            List<TapTarget> targets = new ArrayList<>();

            if (addClassBtn != null) {
                boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
                String desc = isLandscape ? getString(R.string.tour_schedule_desc_landscape) : getString(R.string.tour_schedule_desc_portrait);
                
                targets.add(TapTarget.forView(addClassBtn, getString(R.string.tour_schedule_create_title), desc)
                        .outerCircleColor(R.color.md_theme_light_primary)
                        .targetCircleColor(android.R.color.white)
                        .titleTextColor(android.R.color.white)
                        .descriptionTextColor(android.R.color.white)
                        .titleTextSize(20)
                        .descriptionTextSize(16)
                        .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                        .drawShadow(false)
                        .cancelable(false)
                        .tintTarget(true)
                        .transparentTarget(true)
                        .targetRadius(35)
                        .outerCircleAlpha(0.96f));
            }

            if (moreBtn != null) {
                targets.add(TapTarget.forView(moreBtn, getString(R.string.tour_schedule_options_title), getString(R.string.tour_schedule_options_desc))
                        .outerCircleColor(R.color.md_theme_light_secondary)
                        .targetCircleColor(android.R.color.white)
                        .titleTextColor(android.R.color.white)
                        .descriptionTextColor(android.R.color.white)
                        .titleTextSize(20)
                        .descriptionTextSize(16)
                        .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                        .drawShadow(false)
                        .cancelable(false)
                        .tintTarget(true)
                        .transparentTarget(true)
                        .targetRadius(30)
                        .outerCircleAlpha(0.96f));
            }

            if (targets.isEmpty()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            new TapTargetSequence(requireActivity())
                    .targets(targets)
                    .listener(new TapTargetSequence.Listener() {
                        @Override
                        public void onSequenceFinish() {
                            if (isAdded()) {
                                requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE)
                                        .edit().putBoolean("tour_schedule_shown", true).apply();
                                StorageHelper.updateTourStatusInCloud(StorageHelper.TOUR_SCHEDULE_SHOWN_KEY, true);
                            }
                            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                            isTourShowing = false;
                        }
                        @Override public void onSequenceStep(TapTarget lastTarget, boolean targetClicked) {}
                        @Override public void onSequenceCanceled(TapTarget lastTarget) {
                            onSequenceFinish();
                        }
                    }).start();
        };
        tourHandler.postDelayed(tourRunnable, 800);
    }

    private void showPopupMenu(View view) {
        PopupMenu popupMenu = new PopupMenu(requireContext(), view);
        popupMenu.getMenuInflater().inflate(R.menu.schedule_menu, popupMenu.getMenu());
        popupMenu.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_manage_schedule) {
                showExtendedScheduleDialog();
                return true;
            } else if (itemId == R.id.action_share_schedule) {
                shareScheduleInfo();
                return true;
            } else if (itemId == R.id.action_export_schedule_image) {
                com.pixelfox.agenda.utils.ScheduleExportHelper.exportScheduleAsImage(requireContext(), classList);
                return true;
            } else if (itemId == R.id.action_delete_all_schedule) {
                if (classList == null || classList.isEmpty()) {
                    showNoScheduleToDeleteDialog();
                } else {
                    showDeleteConfirmationDialog();
                }
                return true;
            }
            return false;
        });
        popupMenu.show();
    }

    private void showDeleteConfirmationDialog() {
        final Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_confirmation);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        TextView tvTitle = dialog.findViewById(R.id.tv_dialog_title);
        TextView tvMessage = dialog.findViewById(R.id.tv_dialog_message);
        MaterialButton btnPositive = dialog.findViewById(R.id.btn_positive);
        MaterialButton btnNegative = dialog.findViewById(R.id.btn_negative);

        tvTitle.setText(R.string.dialog_delete_schedule_title);
        tvMessage.setText(R.string.dialog_delete_schedule_msg);
        btnPositive.setText(R.string.btn_continue);
        btnNegative.setText(R.string.cancel);

        btnPositive.setOnClickListener(v -> {
            deleteAllSchedule();
            dialog.dismiss();
        });
        btnNegative.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showExtendedScheduleDialog() {
        Intent intent = new Intent(requireContext(), ScheduleManagementActivity.class);
        startActivity(intent);
        if (getActivity() != null) {
            getActivity().overridePendingTransition(R.anim.slide_in_bottom, R.anim.stay);
        }
    }

    private void showGlobalScheduleActions(View v, RecyclerView rv, List<ClassItem> allItems) {
        if (allItems == null || allItems.isEmpty()) {
            showNoScheduleToDeleteDialog();
            return;
        }
        PopupMenu popup = new PopupMenu(requireContext(), v);
        popup.getMenu().add(R.string.action_discard_today_classes);
        popup.getMenu().add(R.string.action_discard_tomorrow_classes);
        popup.getMenu().add(R.string.action_discard_rest_week);
        popup.getMenu().add(R.string.action_pause_until);
        String pauseUntil = StorageHelper.getPauseUntil(requireContext());
        if (pauseUntil != null) {
            popup.getMenu().add(R.string.action_resume_schedule);
        }
        popup.setOnMenuItemClickListener(item -> {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            Calendar cal = Calendar.getInstance();
            CharSequence itemTitle = item.getTitle();
            if (itemTitle == null) return false;
            String title = itemTitle.toString();
            String todayClasses = getString(R.string.action_discard_today_classes);
            String tomorrowClasses = getString(R.string.action_discard_tomorrow_classes);
            String restWeek = getString(R.string.action_discard_rest_week);
            String pauseUntilStr = getString(R.string.action_pause_until);
            String resumeSchedule = getString(R.string.action_resume_schedule);

            if (title.equals(todayClasses)) {
                String date = sdf.format(cal.getTime());
                String dayName = StorageHelper.getDayName(cal);
                for (ClassItem subject : allItems) {
                    for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                        if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) session.addDiscardedDate(date);
                    }
                }
                StorageHelper.saveClasses(requireContext(), allItems);
            } else if (title.equals(tomorrowClasses)) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
                String date = sdf.format(cal.getTime());
                String dayName = StorageHelper.getDayName(cal);
                for (ClassItem subject : allItems) {
                    for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                        if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) session.addDiscardedDate(date);
                    }
                }
                StorageHelper.saveClasses(requireContext(), allItems);
            } else if (title.equals(restWeek)) {
                int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
                int daysUntilSunday = (Calendar.SUNDAY - dayOfWeek + 7) % 7;
                for (int i = 0; i <= daysUntilSunday; i++) {
                    String date = sdf.format(cal.getTime());
                    String dayName = StorageHelper.getDayName(cal);
                    for (ClassItem subject : allItems) {
                        for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                            if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) session.addDiscardedDate(date);
                        }
                    }
                    cal.add(Calendar.DAY_OF_YEAR, 1);
                }
                StorageHelper.saveClasses(requireContext(), allItems);
            } else if (title.equals(pauseUntilStr)) {
                showPauseDatePickerInDialog(rv, allItems);
            } else if (title.equals(resumeSchedule)) {
                StorageHelper.savePauseUntil(requireContext(), null);
            }
            refreshExtendedSchedule(rv, allItems);
            return true;
        });
        popup.show();
    }

    private void showPauseDatePickerInDialog(RecyclerView rv, List<ClassItem> allItems) {
        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.action_pause_until)
                .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
                .setCalendarConstraints(new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointForward.now())
                        .build())
                .build();
        datePicker.addOnPositiveButtonClickListener(selection -> {
            Locale appLocale = LocaleHelper.getAppLocale(requireContext());
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", appLocale);
            sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
            String dateStr = sdf.format(new Date(selection));
            StorageHelper.savePauseUntil(requireContext(), dateStr);
            refreshExtendedSchedule(rv, allItems);
        });
        datePicker.show(getChildFragmentManager(), "PAUSE_DATE_PICKER");
    }

    private void refreshExtendedSchedule(RecyclerView rv, List<ClassItem> allItems) {
        List<ExtendedScheduleAdapter.ClassOccurrence> occurrences = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        Locale appLocale = LocaleHelper.getAppLocale(requireContext());
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", appLocale);
        // Localized format for date labels
        SimpleDateFormat sdfLabel = new SimpleDateFormat(getString(R.string.date_format_extended_header), appLocale);
        for (int i = 0; i < 14; i++) {
            String dateStr = sdfDate.format(cal.getTime());
            String dayName = StorageHelper.getDayName(cal);
            String label = sdfLabel.format(cal.getTime());
            label = label.substring(0, 1).toUpperCase() + label.substring(1);

            List<ExtendedScheduleAdapter.ClassOccurrence> dayOccurrences = new ArrayList<>();
            for (ClassItem subject : allItems) {
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    boolean isNormalDay = (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName));
                    ClassItem.DateOverride ov = session.getOverrides() != null ? session.getOverrides().get(dateStr) : null;
                    boolean hasShiftOnDate = (ov != null && ov.startTime != null && !session.isDiscarded(dateStr));

                    if (isNormalDay || hasShiftOnDate) {
                        dayOccurrences.add(new ExtendedScheduleAdapter.ClassOccurrence(subject, session, dateStr, label, false));
                    }
                }
            }

            dayOccurrences.sort(Comparator.comparing(o -> {
                String time = o.session.getStartTimeForDate(dateStr);
                return time != null ? time : "00:00";
            }));

            if (!dayOccurrences.isEmpty()) {
                dayOccurrences.get(0).showHeader = true;
                occurrences.addAll(dayOccurrences);
            }

            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        ExtendedScheduleAdapter adapter = (ExtendedScheduleAdapter) rv.getAdapter();
        if (adapter == null) {
            rv.setAdapter(new ExtendedScheduleAdapter(occurrences, occurrence -> {
                showOccurrenceActionMenu(occurrence, rv, allItems);
            }));
        } else {
            adapter.updateData(occurrences);
        }
    }

    private void showOccurrenceActionMenu(ExtendedScheduleAdapter.ClassOccurrence occ, RecyclerView rv, List<ClassItem> allItems) {
        String[] options;
        boolean isDiscarded = occ.session.isDiscarded(occ.date);
        if (isDiscarded) {
            options = new String[]{getString(R.string.action_enable_class)};
        } else {
            options = new String[]{getString(R.string.action_discard_for_day), getString(R.string.action_shift_subject)};
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(occ.subject.getSubject())
                .setItems(options, (dialog, which) -> {
                    if (isDiscarded) {
                        occ.session.removeDiscardedDate(occ.date);
                    } else {
                        if (which == 0) {
                            occ.session.addDiscardedDate(occ.date);
                            occ.session.removeShift(occ.date);
                        } else {
                            tryShiftClass(occ, rv, allItems);
                            return;
                        }
                    }
                    StorageHelper.saveClasses(requireContext(), allItems);
                    refreshExtendedSchedule(rv, allItems);
                })
                .show();
    }

    private void saveAndRefreshSchedule(RecyclerView rv, List<ClassItem> allItems) {
        StorageHelper.saveClasses(requireContext(), allItems);
        TaskWidgetProvider.sendRefreshBroadcast(requireContext());
        updateScheduleView();
        refreshExtendedSchedule(rv, allItems);
    }

    private void tryShiftClass(ExtendedScheduleAdapter.ClassOccurrence occ, RecyclerView rv, List<ClassItem> allItems) {
        showRescheduleOptionsDialog(occ, rv, allItems, occ.date, occ.session.getDay(), false);
    }

    private void showRescheduleOptionsDialog(
            ExtendedScheduleAdapter.ClassOccurrence occ,
            RecyclerView rv,
            List<ClassItem> allItems,
            String targetDate,
            String dayName,
            boolean isCrossDay
    ) {
        List<SchedulePatternHelper.CandidateSlot> availableSlots =
                SchedulePatternHelper.findAvailableSlots(occ.session, targetDate, dayName, allItems);

        List<String> options = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        for (SchedulePatternHelper.CandidateSlot s : availableSlots) {
            String label = s.startTime + " - " + s.endTime +
                    (s.isOriginal && !isCrossDay ? " (" + getString(R.string.original_schedule_label) + ")" : " (" + getString(R.string.available_label) + ")");
            options.add(label);
            actions.add(() -> {
                if (s.isOriginal && !isCrossDay) {
                    occ.session.removeShift(targetDate);
                } else {
                    if (isCrossDay) {
                        occ.session.addDiscardedDate(occ.date);
                    }
                    occ.session.addShift(targetDate, s.startTime, s.endTime);
                }
                saveAndRefreshSchedule(rv, allItems);
            });
        }

        // Opción: Horario personalizado
        options.add("⏱️ " + getString(R.string.reschedule_option_custom));
        actions.add(() -> showCustomTimePickerDialog(occ, rv, allItems, targetDate, isCrossDay));

        // Opción: Reprogramar a otro día
        if (!isCrossDay) {
            options.add("📅 " + getString(R.string.reschedule_option_other_day));
            actions.add(() -> showTargetDatePickerDialog(occ, rv, allItems));
        }

        String dialogTitle = getString(R.string.shift_to_free_slot) + " (" + targetDate + ")";

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(dialogTitle)
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    if (which >= 0 && which < actions.size()) {
                        actions.get(which).run();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showTargetDatePickerDialog(
            ExtendedScheduleAdapter.ClassOccurrence occ,
            RecyclerView rv,
            List<ClassItem> allItems
    ) {
        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setValidator(DateValidatorPointForward.now())
                .build();

        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.select_target_date)
                .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
                .setCalendarConstraints(constraints)
                .build();

        datePicker.addOnPositiveButtonClickListener(selection -> {
            Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            cal.setTimeInMillis(selection);

            SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            sdfDate.setTimeZone(TimeZone.getTimeZone("UTC"));
            String newTargetDate = sdfDate.format(cal.getTime());
            String newDayName = StorageHelper.getDayName(cal);

            showRescheduleOptionsDialog(occ, rv, allItems, newTargetDate, newDayName, true);
        });

        datePicker.show(getParentFragmentManager(), "DATE_PICKER_RESCHEDULE");
    }

    private void showCustomTimePickerDialog(
            ExtendedScheduleAdapter.ClassOccurrence occ,
            RecyclerView rv,
            List<ClassItem> allItems,
            String targetDate,
            boolean isCrossDay
    ) {
        String baseStart = occ.session.getStartTimeForDate(targetDate);
        String baseEnd = occ.session.getEndTimeForDate(targetDate);
        int defaultStartMin = DateUtils.timeStringToMinutes(baseStart);
        int defaultEndMin = DateUtils.timeStringToMinutes(baseEnd);

        if (defaultEndMin <= defaultStartMin) {
            defaultStartMin = 8 * 60;
            defaultEndMin = 9 * 60;
        }

        final int[] startMinHolder = new int[]{defaultStartMin};
        final int[] endMinHolder = new int[]{defaultEndMin};

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_custom_time_picker, null);
        MaterialButton btnStartTime = dialogView.findViewById(R.id.btnStartTime);
        MaterialButton btnEndTime = dialogView.findViewById(R.id.btnEndTime);

        btnStartTime.setText(DateUtils.minutesToTimeString(startMinHolder[0]));
        btnEndTime.setText(DateUtils.minutesToTimeString(endMinHolder[0]));

        btnStartTime.setOnClickListener(v -> {
            int h = startMinHolder[0] / 60;
            int m = startMinHolder[0] % 60;
            MaterialTimePicker picker = new MaterialTimePicker.Builder()
                    .setTimeFormat(TimeFormat.CLOCK_24H)
                    .setHour(h)
                    .setMinute(m)
                    .setTitleText(R.string.select_start_time)
                    .build();
            picker.addOnPositiveButtonClickListener(dialog -> {
                startMinHolder[0] = picker.getHour() * 60 + picker.getMinute();
                btnStartTime.setText(DateUtils.minutesToTimeString(startMinHolder[0]));
                if (endMinHolder[0] <= startMinHolder[0]) {
                    endMinHolder[0] = startMinHolder[0] + 60;
                    btnEndTime.setText(DateUtils.minutesToTimeString(endMinHolder[0]));
                }
            });
            picker.show(getParentFragmentManager(), "TIME_PICKER_START");
        });

        btnEndTime.setOnClickListener(v -> {
            int h = endMinHolder[0] / 60;
            int m = endMinHolder[0] % 60;
            MaterialTimePicker picker = new MaterialTimePicker.Builder()
                    .setTimeFormat(TimeFormat.CLOCK_24H)
                    .setHour(h)
                    .setMinute(m)
                    .setTitleText(R.string.select_end_time)
                    .build();
            picker.addOnPositiveButtonClickListener(dialog -> {
                endMinHolder[0] = picker.getHour() * 60 + picker.getMinute();
                btnEndTime.setText(DateUtils.minutesToTimeString(endMinHolder[0]));
            });
            picker.show(getParentFragmentManager(), "TIME_PICKER_END");
        });

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.custom_time_title)
                .setView(dialogView)
                .setPositiveButton(R.string.apply, (dialog, which) -> {
                    if (endMinHolder[0] <= startMinHolder[0]) {
                        Toast.makeText(requireContext(), R.string.invalid_time_range, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String newStart = DateUtils.minutesToTimeString(startMinHolder[0]);
                    String newEnd = DateUtils.minutesToTimeString(endMinHolder[0]);

                    if (isCrossDay) {
                        occ.session.addDiscardedDate(occ.date);
                    }
                    occ.session.addShift(targetDate, newStart, newEnd);
                    saveAndRefreshSchedule(rv, allItems);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void deleteAllSchedule() {
        classList.clear();
        StorageHelper.saveClasses(requireContext(), classList);
        TaskWidgetProvider.sendRefreshBroadcast(requireContext()); 
        updateScheduleView();
        Toast.makeText(requireContext(), R.string.msg_schedule_deleted, Toast.LENGTH_SHORT).show();
    }


    private void updateScheduleView() {
        if (!isAdded()) return;

        boolean isEmpty = classList == null || classList.isEmpty();
        
        if (llEmptySchedule != null) llEmptySchedule.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (scheduleScrollView != null) scheduleScrollView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        if (stickyHeaderContainer != null) stickyHeaderContainer.setVisibility(isEmpty ? View.GONE : View.VISIBLE);

        if (btnAñadirHorarioCompleto != null) {
            btnAñadirHorarioCompleto.setText(isEmpty ? getString(R.string.btn_start_creating_schedule) : getString(R.string.add_complete_schedule));
        }

        if (isEmpty) return;

        timeColumn.removeAllViews();
        daysContainer.removeAllViews();
        if (headerDaysContainer != null) headerDaysContainer.removeAllViews();

        final int startHour = 0;
        final int endHour = 23;
        final float hourHeightDp = 70f; 
        final int hourHeightPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, hourHeightDp, getResources().getDisplayMetrics());
        final int headerHeightPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48, getResources().getDisplayMetrics()); 
        final int columnWidthPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 140, getResources().getDisplayMetrics()); 

        // Columna de tiempo
        for (int i = startHour; i <= endHour; i++) {
            TextView timeLabel = new TextView(requireContext());
            timeLabel.setText(String.format("%02d:00", i));
            timeLabel.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            timeLabel.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, hourHeightPx));
            timeLabel.setTextSize(11); 
            timeLabel.setAlpha(0.6f);
            timeLabel.setIncludeFontPadding(false); // Evitar desfase por tipografía
            timeColumn.addView(timeLabel);
        }

        for (String day : days) {
            // Header del día (Sticky)
            if (headerDaysContainer != null) {
                TextView dayHeader = new TextView(requireContext());
                dayHeader.setText(day);
                dayHeader.setGravity(Gravity.CENTER);
                dayHeader.setLayoutParams(new LinearLayout.LayoutParams(columnWidthPx, headerHeightPx));
                dayHeader.setTypeface(null, Typeface.BOLD);
                dayHeader.setTextSize(14); 
                dayHeader.setAlpha(0.9f);
                dayHeader.setIncludeFontPadding(false);
                headerDaysContainer.addView(dayHeader);
            }

            // Contenedor de bloques para el día
            RelativeLayout blocksContainer = new RelativeLayout(requireContext());
            // Altura total fija para evitar problemas de alineación
            int totalHeight = (endHour - startHour + 1) * hourHeightPx;
            blocksContainer.setLayoutParams(new LinearLayout.LayoutParams(columnWidthPx, totalHeight));
            
            // Líneas de guía (opcional, ayuda a ver el desfase)
            for (int i = 0; i <= (endHour - startHour); i++) {
                View line = new View(requireContext());
                line.setBackgroundColor(Color.LTGRAY);
                line.setAlpha(0.3f);
                RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
                lp.topMargin = i * hourHeightPx;
                blocksContainer.addView(line, lp);
            }

            daysContainer.addView(blocksContainer);
        }

        if (classList != null) {
            for (ClassItem subject : classList) {
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    int dayIndex = getDayIndex(session.getDay());
                    if (dayIndex == -1) continue;

                    RelativeLayout blocksContainer = (RelativeLayout) daysContainer.getChildAt(dayIndex);

                    float startMinutes = timeStringToMinutes(session.getStartTime()) - (startHour * 60);
                    float endMinutes = timeStringToMinutes(session.getEndTime()) - (startHour * 60);

                    // Cálculo de posición Y sin redondeos prematuros que causen desfase
                    float yPosition = (startMinutes / 60f) * hourHeightPx;
                    float height = ((endMinutes - startMinutes) / 60f) * hourHeightPx;

                    TextView classView = createClassTextView(subject, session);
                    RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, (int) height);
                    params.topMargin = (int) yPosition;
                    params.leftMargin = 4; 
                    params.rightMargin = 4;
                    classView.setLayoutParams(params);
                    blocksContainer.addView(classView);
                }
            }
        }
    }

    private void scrollToEarliestClass() {
        if (classList == null || classList.isEmpty()) return;

        int earliestMinutes = 24 * 60;
        for (ClassItem subject : classList) {
            for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                int minutes = (int) timeStringToMinutes(session.getStartTime());
                if (minutes < earliestMinutes) {
                    earliestMinutes = minutes;
                }
            }
        }

        if (earliestMinutes == 24 * 60) return;

        final float hourHeightDp = 70f; 
        final int hourHeightPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, hourHeightDp, getResources().getDisplayMetrics());

        // Ya no necesitamos headerHeightPx aquí si el scrollview no incluye los headers
        final int yPosition = (int) ((earliestMinutes / 60f) * hourHeightPx);

        if (scheduleScrollView != null) {
            scheduleScrollView.post(() -> scheduleScrollView.scrollTo(0, yPosition - (hourHeightPx/2)));
        }
    }

    private TextView createClassTextView(ClassItem subject, ClassItem.ScheduleSession session) {
        TextView textView = new TextView(requireContext());
        
        String text = subject.getSubject();
        if (session.getClassroom() != null && !session.getClassroom().isEmpty()) {
            text += "\n" + session.getClassroom();
        }
        textView.setText(text);

        textView.setTextColor(Color.WHITE); 
        textView.setGravity(Gravity.CENTER);
        textView.setPadding(8, 8, 8, 8); 
        textView.setTextSize(11); 
        textView.setTypeface(null, Typeface.BOLD);
        textView.setIncludeFontPadding(false);

        String colorHex = subject.getColor() != null ? subject.getColor() : "#1A237E";
        int color = Color.parseColor(colorHex);

        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(12f); 
        background.setStroke(2, adjustAlpha(color, 0.8f));
        textView.setBackground(background);
        
        textView.setElevation(4f); 

        textView.setOnClickListener(v -> {
            ClassDetailDialog dialog = ClassDetailDialog.newInstance(subject, session);
            dialog.setOnScheduleEditedListener(this);
            dialog.show(getParentFragmentManager(), "ClassDetailDialog");
        });

        return textView;
    }
    
    private int adjustAlpha(int color, float factor) {
        int alpha = Math.round(Color.alpha(color) * factor);
        int red = Color.red(color);
        int green = Color.green(color);
        int blue = Color.blue(color);
        return Color.argb(alpha, red, green, blue);
    }

    private int getDayIndex(String day) {
        return StorageHelper.getDayIndexRobust(day);
    }

    private float timeStringToMinutes(String time) {
        if (time == null || time.isEmpty()) return 0;
        String[] parts = time.split(":");
        if (parts.length < 2) return 0;
        try {
            return (Integer.parseInt(parts[0]) * 60) + Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void showAddScheduleDialog() {
        AddScheduleDialog dialog = new AddScheduleDialog(classList);
        dialog.setOnScheduleAddedListener(classItems -> {
            classList.addAll(classItems);
            StorageHelper.saveClasses(requireContext(), classList);
            TaskWidgetProvider.sendRefreshBroadcast(requireContext());
            updateScheduleView();
            scrollToEarliestClass();
            Toast.makeText(requireContext(), R.string.msg_class_added, Toast.LENGTH_SHORT).show();
        });
        dialog.show(getParentFragmentManager(), "AddScheduleDialog");
    }

    private void showAddCompleteScheduleBottomSheet() {
        AddCompleteScheduleBottomSheet bottomSheet = new AddCompleteScheduleBottomSheet();
        bottomSheet.setOnCompleteScheduleAddedListener(classes -> {
            classList.addAll(classes);
            StorageHelper.saveClasses(requireContext(), classList);
            TaskWidgetProvider.sendRefreshBroadcast(requireContext());
            updateScheduleView();
            scrollToEarliestClass();
            Toast.makeText(requireContext(), R.string.msg_subject_added, Toast.LENGTH_SHORT).show();
        });
        bottomSheet.show(getChildFragmentManager(), "AddCompleteScheduleBottomSheet");
    }

    private void shareScheduleInfo() {
        if (classList == null || classList.isEmpty()) {
            Toast.makeText(requireContext(), R.string.error_no_schedule_to_share, Toast.LENGTH_SHORT).show();
            return;
        }

        // Crear una copia limpia para compartir (sin IDs personales ni modificaciones personales)
        List<ClassItem> exportList = new ArrayList<>();
        for (ClassItem original : classList) {
            ClassItem cleanSubject = new ClassItem(null, original.getSubject(), original.getGroupName(), original.getColor());
            cleanSubject.setTeacher(original.getTeacher());
            cleanSubject.setBuilding(original.getBuilding());

            List<ClassItem.ScheduleSession> cleanSessions = new ArrayList<>();
            for (ClassItem.ScheduleSession originalSession : original.getSchedules()) {
                // No incluimos 'overrides' ya que son personales (clases descartadas, etc.)
                ClassItem.ScheduleSession cleanSession = new ClassItem.ScheduleSession(
                        null, 
                        originalSession.getDay(), 
                        originalSession.getStartTime(), 
                        originalSession.getEndTime(), 
                        originalSession.getClassroom()
                );
                cleanSessions.add(cleanSession);
            }
            cleanSubject.setSchedules(cleanSessions);
            exportList.add(cleanSubject);
        }

        Gson gson = new Gson();
        String jsonSchedule = gson.toJson(exportList);
        try {
            File cachePath = new File(requireContext().getCacheDir(), "schedules");
            if (!cachePath.exists()) cachePath.mkdirs();
            File file = new File(cachePath, "horario_nest.json");
            FileWriter writer = new FileWriter(file);
            writer.write(jsonSchedule);
            writer.close();
            
            Uri contentUri = FileProvider.getUriForFile(requireContext(), "com.pixelfox.agenda.fileprovider", file);
            if (contentUri != null) {
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("application/json");
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(shareIntent, getString(R.string.share_schedule_chooser)));
            }
        } catch (IOException e) {
            Log.e("ScheduleFragment", "Error generating share file", e);
            Toast.makeText(requireContext(), R.string.error_generating_file, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onScheduleEdited(ClassItem editedClass) {
        int indexToUpdate = -1;
        for (int i = 0; i < classList.size(); i++) {
            if (Objects.equals(classList.get(i).getId(), editedClass.getId())) {
                indexToUpdate = i;
                break;
            }
        }
        if (indexToUpdate != -1) {
            classList.set(indexToUpdate, editedClass);
            StorageHelper.saveClasses(requireContext(), classList);
            TaskWidgetProvider.sendRefreshBroadcast(requireContext());
            updateScheduleView();
            scrollToEarliestClass();
            Toast.makeText(requireContext(), R.string.msg_class_updated, Toast.LENGTH_SHORT).show();
        }
    }

    private void showNoScheduleToDeleteDialog() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.no_schedule_pill)
                .setMessage(R.string.no_subjects_added_yet)
                .setPositiveButton(R.string.btn_accept, null)
                .show();
    }

    @Override
    public void onClassDeleted(ClassItem classItem) {
        classList.removeIf(c -> Objects.equals(c.getId(), classItem.getId()));
        StorageHelper.saveClasses(requireContext(), classList);
        TaskWidgetProvider.sendRefreshBroadcast(requireContext());
        updateScheduleView();
        scrollToEarliestClass();
        Toast.makeText(requireContext(), R.string.msg_class_deleted, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (tourRunnable != null) tourHandler.removeCallbacks(tourRunnable);
        if (isTourShowing && sharedViewModel != null) {
            sharedViewModel.setIsAnyTourActive(false);
        }
        if (realTimeSync != null) {
            realTimeSync.remove();
        }
    }
}
