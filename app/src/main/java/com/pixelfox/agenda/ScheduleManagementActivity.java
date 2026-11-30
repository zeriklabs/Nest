package com.pixelfox.agenda;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.pixelfox.agenda.utils.DateUtils;
import com.pixelfox.agenda.utils.LocaleHelper;
import com.pixelfox.agenda.utils.SchedulePatternHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Calendar;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class ScheduleManagementActivity extends AppCompatActivity {

    private RecyclerView rvScheduleManagement;
    private View llEmptySchedule;
    private MaterialToolbar toolbar;
    private List<ClassItem> classList = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_schedule_management);

        View rootLayout = findViewById(R.id.rootLayout);
        if (rootLayout != null) {
            ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }

        toolbar = findViewById(R.id.toolbar);
        rvScheduleManagement = findViewById(R.id.rvScheduleManagement);
        llEmptySchedule = findViewById(R.id.llEmptySchedule);

        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_global_options) {
                View menuView = findViewById(R.id.action_global_options);
                if (menuView == null) menuView = toolbar;
                showGlobalScheduleActions(menuView);
                return true;
            }
            return false;
        });

        rvScheduleManagement.setLayoutManager(new LinearLayoutManager(this));
        loadAndDisplaySchedule();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAndDisplaySchedule();
    }

    private void loadAndDisplaySchedule() {
        classList = StorageHelper.loadClasses(this);

        if (classList == null || classList.isEmpty()) {
            rvScheduleManagement.setVisibility(View.GONE);
            if (llEmptySchedule != null) llEmptySchedule.setVisibility(View.VISIBLE);
        } else {
            rvScheduleManagement.setVisibility(View.VISIBLE);
            if (llEmptySchedule != null) llEmptySchedule.setVisibility(View.GONE);
            refreshExtendedSchedule();
        }
    }

    private void refreshExtendedSchedule() {
        List<ExtendedScheduleAdapter.ClassOccurrence> occurrences = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        Locale appLocale = LocaleHelper.getAppLocale(this);
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", appLocale);
        SimpleDateFormat sdfLabel = new SimpleDateFormat(getString(R.string.date_format_extended_header), appLocale);

        for (int i = 0; i < 14; i++) {
            String dateStr = sdfDate.format(cal.getTime());
            String dayName = StorageHelper.getDayName(cal);
            String label = sdfLabel.format(cal.getTime());
            label = label.substring(0, 1).toUpperCase(appLocale) + label.substring(1);

            List<ExtendedScheduleAdapter.ClassOccurrence> dayOccurrences = new ArrayList<>();
            for (ClassItem subject : classList) {
                if (subject.getSchedules() == null) continue;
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

        ExtendedScheduleAdapter adapter = (ExtendedScheduleAdapter) rvScheduleManagement.getAdapter();
        if (adapter == null) {
            rvScheduleManagement.setAdapter(new ExtendedScheduleAdapter(occurrences, this::showOccurrenceActionMenu));
        } else {
            adapter.updateData(occurrences);
        }
    }

    private void showOccurrenceActionMenu(ExtendedScheduleAdapter.ClassOccurrence occ) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_occurrence_action, null);
        dialog.setContentView(view);

        View vClassColor = view.findViewById(R.id.vClassColor);
        TextView tvClassName = view.findViewById(R.id.tvClassName);
        TextView tvClassDetails = view.findViewById(R.id.tvClassDetails);
        MaterialCardView cardReschedule = view.findViewById(R.id.cardReschedule);
        MaterialCardView cardDiscard = view.findViewById(R.id.cardDiscard);
        ImageView ivDiscardIcon = view.findViewById(R.id.ivDiscardIcon);
        TextView tvDiscardTitle = view.findViewById(R.id.tvDiscardTitle);
        TextView tvDiscardSubtitle = view.findViewById(R.id.tvDiscardSubtitle);

        tvClassName.setText(occ.subject.getSubject());
        String startTime = occ.session.getStartTimeForDate(occ.date);
        String endTime = occ.session.getEndTimeForDate(occ.date);
        tvClassDetails.setText(occ.dateLabel + " • " + startTime + " - " + endTime + " | " + occ.session.getClassroom());

        if (occ.subject.getColor() != null) {
            try {
                vClassColor.setBackgroundColor(Color.parseColor(occ.subject.getColor()));
            } catch (Exception e) {
                vClassColor.setBackgroundColor(Color.GRAY);
            }
        }

        boolean isDiscarded = occ.session.isDiscarded(occ.date);
        if (isDiscarded) {
            tvDiscardTitle.setText(R.string.action_enable_class);
            tvDiscardSubtitle.setText(R.string.enable_class_subtitle);
            ivDiscardIcon.setImageResource(R.drawable.ic_check);
            ivDiscardIcon.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(view, com.google.android.material.R.attr.colorPrimary)));
            cardReschedule.setVisibility(View.GONE);
        } else {
            tvDiscardTitle.setText(R.string.action_discard_for_day);
            tvDiscardSubtitle.setText(R.string.discard_class_subtitle);
            ivDiscardIcon.setImageResource(R.drawable.ic_close);
            ivDiscardIcon.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(view, com.google.android.material.R.attr.colorError)));
            cardReschedule.setVisibility(View.VISIBLE);
        }

        cardReschedule.setOnClickListener(v -> {
            dialog.dismiss();
            tryShiftClass(occ);
        });

        cardDiscard.setOnClickListener(v -> {
            dialog.dismiss();
            if (isDiscarded) {
                occ.session.removeDiscardedDate(occ.date);
            } else {
                occ.session.addDiscardedDate(occ.date);
                occ.session.removeShift(occ.date);
            }
            saveAndRefresh();
        });

        dialog.show();
    }

    private void tryShiftClass(ExtendedScheduleAdapter.ClassOccurrence occ) {
        showRescheduleOptionsDialog(occ, occ.date, occ.session.getDay(), false);
    }

    private void showRescheduleOptionsDialog(
            ExtendedScheduleAdapter.ClassOccurrence occ,
            String targetDate,
            String dayName,
            boolean isCrossDay
    ) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_reschedule_options, null);
        dialog.setContentView(view);

        TextView tvRescheduleTitle = view.findViewById(R.id.tvRescheduleTitle);
        TextView tvRescheduleSubtitle = view.findViewById(R.id.tvRescheduleSubtitle);
        LinearLayout llSuggestedSlots = view.findViewById(R.id.llSuggestedSlots);
        MaterialCardView cardOtherDay = view.findViewById(R.id.cardOtherDay);
        MaterialCardView cardCustomTime = view.findViewById(R.id.cardCustomTime);

        tvRescheduleTitle.setText(getString(R.string.shift_to_free_slot));
        tvRescheduleSubtitle.setText(occ.subject.getSubject() + " • " + targetDate);

        List<SchedulePatternHelper.CandidateSlot> availableSlots =
                SchedulePatternHelper.findAvailableSlots(occ.session, targetDate, dayName, classList);

        llSuggestedSlots.removeAllViews();

        if (availableSlots.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText(R.string.error_no_free_slots);
            emptyTv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            emptyTv.setPadding(0, 8, 0, 16);
            llSuggestedSlots.addView(emptyTv);
        } else {
            for (SchedulePatternHelper.CandidateSlot s : availableSlots) {
                View slotView = LayoutInflater.from(this).inflate(R.layout.item_suggested_slot_card, llSuggestedSlots, false);
                TextView tvSlotTime = slotView.findViewById(R.id.tvSlotTime);
                TextView tvSlotBadge = slotView.findViewById(R.id.tvSlotBadge);

                tvSlotTime.setText(s.startTime + " - " + s.endTime);
                if (s.isOriginal && !isCrossDay) {
                    tvSlotBadge.setText(R.string.original_schedule_label);
                    tvSlotBadge.setBackgroundResource(R.drawable.bg_pill_indicator);
                } else {
                    tvSlotBadge.setText(R.string.available_label);
                }

                slotView.setOnClickListener(v -> {
                    dialog.dismiss();
                    if (s.isOriginal && !isCrossDay) {
                        occ.session.removeShift(targetDate);
                    } else {
                        if (isCrossDay) {
                            occ.session.addDiscardedDate(occ.date);
                        }
                        occ.session.addShift(targetDate, s.startTime, s.endTime);
                    }
                    saveAndRefresh();
                });

                llSuggestedSlots.addView(slotView);
            }
        }

        if (isCrossDay && cardOtherDay != null) {
            cardOtherDay.setVisibility(View.GONE);
        } else if (cardOtherDay != null) {
            cardOtherDay.setOnClickListener(v -> {
                dialog.dismiss();
                showTargetDatePickerDialog(occ);
            });
        }

        if (cardCustomTime != null) {
            cardCustomTime.setOnClickListener(v -> {
                dialog.dismiss();
                showCustomTimePickerDialog(occ, targetDate, isCrossDay);
            });
        }

        dialog.show();
    }

    private void showTargetDatePickerDialog(ExtendedScheduleAdapter.ClassOccurrence occ) {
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

            showRescheduleOptionsDialog(occ, newTargetDate, newDayName, true);
        });

        datePicker.show(getSupportFragmentManager(), "DATE_PICKER_RESCHEDULE");
    }

    private void showCustomTimePickerDialog(
            ExtendedScheduleAdapter.ClassOccurrence occ,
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

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_custom_time_picker, null);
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
            picker.show(getSupportFragmentManager(), "TIME_PICKER_START");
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
            picker.show(getSupportFragmentManager(), "TIME_PICKER_END");
        });

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.custom_time_title)
                .setView(dialogView)
                .setPositiveButton(R.string.apply, (dialog, which) -> {
                    if (endMinHolder[0] <= startMinHolder[0]) {
                        Toast.makeText(this, R.string.invalid_time_range, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String newStart = DateUtils.minutesToTimeString(startMinHolder[0]);
                    String newEnd = DateUtils.minutesToTimeString(endMinHolder[0]);

                    if (isCrossDay) {
                        occ.session.addDiscardedDate(occ.date);
                    }
                    occ.session.addShift(targetDate, newStart, newEnd);
                    saveAndRefresh();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showGlobalScheduleActions(View v) {
        PopupMenu popup = new PopupMenu(this, v);
        popup.getMenu().add(0, 0, 0, R.string.action_discard_today_classes);
        popup.getMenu().add(0, 1, 0, R.string.action_discard_tomorrow_classes);
        popup.getMenu().add(0, 2, 0, R.string.action_discard_rest_week);
        popup.getMenu().add(0, 3, 0, R.string.action_pause_until);

        String pauseUntil = StorageHelper.getPauseUntil(this);
        if (pauseUntil != null) {
            popup.getMenu().add(0, 4, 0, R.string.action_resume_schedule);
        }
        popup.getMenu().add(0, 5, 0, R.string.action_export_schedule_image);

        popup.setOnMenuItemClickListener(item -> {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            Calendar cal = Calendar.getInstance();
            int id = item.getItemId();

            switch (id) {
                case 0: { // Descartar hoy
                    String date = sdf.format(cal.getTime());
                    String dayName = StorageHelper.getDayName(cal);
                    for (ClassItem subject : classList) {
                        if (subject.getSchedules() == null) continue;
                        for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                            if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) {
                                session.addDiscardedDate(date);
                            }
                        }
                    }
                    saveAndRefresh();
                    break;
                }
                case 1: { // Descartar mañana
                    cal.add(Calendar.DAY_OF_YEAR, 1);
                    String date = sdf.format(cal.getTime());
                    String dayName = StorageHelper.getDayName(cal);
                    for (ClassItem subject : classList) {
                        if (subject.getSchedules() == null) continue;
                        for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                            if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) {
                                session.addDiscardedDate(date);
                            }
                        }
                    }
                    saveAndRefresh();
                    break;
                }
                case 2: { // Descartar resto de la semana
                    int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
                    int daysUntilSunday = (Calendar.SUNDAY - dayOfWeek + 7) % 7;
                    for (int i = 0; i <= daysUntilSunday; i++) {
                        String date = sdf.format(cal.getTime());
                        String dayName = StorageHelper.getDayName(cal);
                        for (ClassItem subject : classList) {
                            if (subject.getSchedules() == null) continue;
                            for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                                if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) {
                                    session.addDiscardedDate(date);
                                }
                            }
                        }
                        cal.add(Calendar.DAY_OF_YEAR, 1);
                    }
                    saveAndRefresh();
                    break;
                }
                case 3: // Pausar horario hasta...
                    showPauseDatePickerInDialog();
                    break;
                case 4: // Reanudar horario
                    StorageHelper.savePauseUntil(this, null);
                    saveAndRefresh();
                    break;
                case 5: // Exportar como imagen
                    com.pixelfox.agenda.utils.ScheduleExportHelper.exportScheduleAsImage(this, classList);
                    break;
            }
            return true;
        });

        popup.show();
    }

    private void showPauseDatePickerInDialog() {
        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setValidator(DateValidatorPointForward.now())
                .build();

        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.action_pause_until)
                .setCalendarConstraints(constraints)
                .build();

        datePicker.addOnPositiveButtonClickListener(selection -> {
            Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            cal.setTimeInMillis(selection);
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
            String date = sdf.format(cal.getTime());
            StorageHelper.savePauseUntil(this, date);
            saveAndRefresh();
        });

        datePicker.show(getSupportFragmentManager(), "PAUSE_DATE_PICKER");
    }

    private void saveAndRefresh() {
        StorageHelper.saveClasses(this, classList);
        TaskWidgetProvider.sendRefreshBroadcast(this);
        loadAndDisplaySchedule();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.stay, R.anim.slide_out_bottom);
    }
}
