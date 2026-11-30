package com.pixelfox.agenda;

import static android.app.Activity.RESULT_OK;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import com.pixelfox.agenda.utils.DateUtils;
import com.pixelfox.agenda.utils.RecurringReminderHelper;

public class CalendarGridFragment extends Fragment implements TaskAdapter.OnItemClickListener, TaskAdapter.OnTaskCompletedListener {

    private TextView tvMonthYear;
    private TextView tvStats;
    private ViewPager2 viewPagerCalendar;
    private GridView gridViewHeader;
    private Calendar currentCalendar;
    private Calendar selectedDate; 
    private List<Reminder> reminderList;
    private HashMap<String, List<Reminder>> remindersByDate;
    private CalendarMonthAdapter monthAdapter;
    private TextView tvSelectedDate;
    private TextView tvEmptyState;
    private RecyclerView rvTasks;
    private TaskAdapter taskAdapter;
    private AlarmHelper alarmHelper;
    private SharedViewModel sharedViewModel;
    private BottomSheetBehavior<MaterialCardView> bottomSheetBehavior;
    private MaterialCardView taskBottomSheet;


    private final ActivityResultLauncher<String> requestPermissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
        if (!isGranted) {
            Toast.makeText(requireContext(), "Permiso de notificaciones denegado", Toast.LENGTH_SHORT).show();
        }
    });

    private final ActivityResultLauncher<Intent> detailLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    String action = data.getStringExtra(ReminderDetailActivity.RESULT_ACTION);
                    
                    Reminder reminder;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        reminder = data.getSerializableExtra(ReminderDetailActivity.EXTRA_REMINDER, Reminder.class);
                    } else {
                        //noinspection deprecation
                        reminder = (Reminder) data.getSerializableExtra(ReminderDetailActivity.EXTRA_REMINDER);
                    }
                    
                    if (action != null && reminder != null) {
                        if (action.equals(ReminderDetailActivity.ACTION_DELETED)) {
                            deleteTaskPermanently(reminder);
                        } else if (action.equals(ReminderDetailActivity.ACTION_EDIT)) {
                            launchEditTaskSheet(reminder);
                        }
                    } else {
                        onResume();
                    }
                } else if (result.getResultCode() == RESULT_OK) {
                    onResume();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_calendar_grid, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        askForNotificationPermission();
        alarmHelper = new AlarmHelper(requireContext());
        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        if (sharedViewModel.getSelectedDate() != null) {
            selectedDate = (Calendar) sharedViewModel.getSelectedDate().clone();
        } else {
            selectedDate = Calendar.getInstance();
            sharedViewModel.setSelectedDate(selectedDate);
        }

        tvMonthYear = view.findViewById(R.id.tvMonthYear);
        tvStats = view.findViewById(R.id.tvStats);
        viewPagerCalendar = view.findViewById(R.id.viewPagerCalendar);
        gridViewHeader = view.findViewById(R.id.gridViewHeader);
        tvSelectedDate = view.findViewById(R.id.tvSelectedDate);
        tvEmptyState = view.findViewById(R.id.tvEmptyState);
        rvTasks = view.findViewById(R.id.rvTasks);
        taskBottomSheet = view.findViewById(R.id.taskBottomSheet);

        rvTasks.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvTasks.setNestedScrollingEnabled(true);
        
        if (taskBottomSheet != null) {
            bottomSheetBehavior = BottomSheetBehavior.from(taskBottomSheet);
            bottomSheetBehavior.setFitToContents(false);
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            bottomSheetBehavior.setExpandedOffset((int) (screenHeight * 0.10));
            bottomSheetBehavior.setHalfExpandedRatio(0.4f); 
            bottomSheetBehavior.setPeekHeight((int) (80 * getResources().getDisplayMetrics().density));
            bottomSheetBehavior.setHideable(false);
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        }

        ImageButton btnPreviousMonth = view.findViewById(R.id.btnPreviousMonth);
        ImageButton btnNextMonth = view.findViewById(R.id.btnNextMonth);
        ImageButton btnListView = view.findViewById(R.id.btn_list_view);
        MaterialButton btnAddTask = view.findViewById(R.id.btn_add_task_calendar);

        if (btnAddTask != null) {
            btnAddTask.setOnClickListener(v -> launchAddTaskActivity());
        }

        btnPreviousMonth.setOnClickListener(v -> {
            if (viewPagerCalendar != null) viewPagerCalendar.setCurrentItem(viewPagerCalendar.getCurrentItem() - 1, true);
        });
        btnNextMonth.setOnClickListener(v -> {
            if (viewPagerCalendar != null) viewPagerCalendar.setCurrentItem(viewPagerCalendar.getCurrentItem() + 1, true);
        });
        btnListView.setOnClickListener(v -> {
            requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE)
                    .edit().putString("last_tasks_view", "list").apply();
            NavHostFragment.findNavController(this).navigate(R.id.action_calendarGridFragment_to_tasksFragment);
        });

        // Carga inmediata de datos
        reminderList = StorageHelper.getMemoryTasks();
        if (reminderList == null) reminderList = StorageHelper.loadTasks(requireContext());
        if (sharedViewModel != null) {
            sharedViewModel.setCachedTasks(reminderList);
        }
        organizeRemindersByDate();
        
        setupCalendarAdapter();
        updateTasksForSelectedDate(selectedDate);
        updateStats();
        setupResponsiveViews();
    }

    private void setupCalendarAdapter() {
        if (!isAdded()) return;
        
        monthAdapter = new CalendarMonthAdapter(requireContext(), selectedDate, new CalendarMonthAdapter.OnDaySelectedListener() {
            @Override
            public void onDaySelected(Calendar date, int positionInMonth, boolean shouldOpen) {
                selectedDate = (Calendar) date.clone();
                sharedViewModel.setSelectedDate(selectedDate);
                updateTasksForSelectedDate(selectedDate);
                monthAdapter.setSelectedDate(selectedDate);
                
                if (shouldOpen && bottomSheetBehavior != null && bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_COLLAPSED) {
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HALF_EXPANDED);
                }
            }

            @Override
            public void onNavigateToMonth(int direction) {
                if (viewPagerCalendar != null) {
                    viewPagerCalendar.setCurrentItem(viewPagerCalendar.getCurrentItem() + direction, true);
                }
            }
        });
        
        viewPagerCalendar.setAdapter(monthAdapter);
        viewPagerCalendar.setOffscreenPageLimit(1);

        viewPagerCalendar.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                sharedViewModel.setCalendarPosition(position);
                Calendar monthCal = Calendar.getInstance();
                monthCal.set(Calendar.DAY_OF_MONTH, 1); 
                monthCal.add(Calendar.MONTH, position - monthAdapter.getCenterPosition());
                currentCalendar = monthCal;
                updateMonthTitle();
                updateStats();
                
                // Pre-cálculo vecino en background
                new Thread(() -> {
                    if (sharedViewModel != null && reminderList != null) {
                        for (int offset : new int[]{1, -1}) {
                            int targetPos = position + offset;
                            if (!sharedViewModel.isMonthCached(targetPos)) {
                                Calendar targetCal = (Calendar) monthCal.clone();
                                targetCal.add(Calendar.MONTH, offset);
                                sharedViewModel.setMonthInCache(targetPos, 
                                    CalendarPrecalculator.generateDaysForMonth(targetCal, reminderList));
                            }
                        }
                    }
                }).start();
            }
        });

        Integer savedPos = sharedViewModel.getCalendarPosition();
        int initialPos = (savedPos != null) ? savedPos : monthAdapter.getCenterPosition();
        viewPagerCalendar.setCurrentItem(initialPos, false);

        Calendar initialCal = Calendar.getInstance();
        initialCal.set(Calendar.DAY_OF_MONTH, 1);
        initialCal.add(Calendar.MONTH, initialPos - monthAdapter.getCenterPosition());
        currentCalendar = initialCal;
        updateMonthTitle();
    }

    private void updateMonthTitle() {
        if (tvMonthYear != null && currentCalendar != null) {
            SimpleDateFormat sdf = new SimpleDateFormat("MMMM yyyy", Locale.getDefault());
            String monthName = sdf.format(currentCalendar.getTime());
            if (monthName.length() > 0) {
                monthName = monthName.substring(0, 1).toUpperCase() + monthName.substring(1);
            }
            tvMonthYear.setText(monthName);
        }
    }

    private void deleteTaskPermanently(Reminder reminder) {
        String originalId;
        if (reminder.getRepetitionGroupId() != null && reminder.getRepetitionGroupId().startsWith("SNAPSHOT_")) {
            originalId = reminder.getRepetitionGroupId().substring(9);
        } else {
            originalId = reminder.getId();
        }

        reminderList.removeIf(r -> r.getId().equals(originalId) ||
                (r.getRepetitionGroupId() != null && r.getRepetitionGroupId().equals("SNAPSHOT_" + originalId)));

        StorageHelper.saveTasks(requireContext(), reminderList);
        alarmHelper.cancelAlarm(reminder);
        onResume();
    }

    private void askForNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void updateTasksForSelectedDate(Calendar date) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
        String dateStr = sdf.format(date.getTime());

        tvSelectedDate.setText(getString(R.string.tasks_on_date_format, dateStr));

        List<Reminder> tasksForDate = new ArrayList<>();
        if (reminderList != null) {
            java.util.Set<String> completedOccurrences = RecurringReminderHelper.buildCompletedOccurrenceKeys(reminderList);

            for (Reminder r : reminderList) {
                boolean isSnapshot = RecurringReminderHelper.isSnapshot(r);

                if (isReminderOnDay(r, date)) {
                    if (isSnapshot) {
                        tasksForDate.add(r);
                    } else if (RecurringReminderHelper.isRecurring(r)) {
                        if (!RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, date)) {
                            if (!dateStr.equals(RecurringReminderHelper.normalizeDate(r.getDate()))) {
                                Reminder projection = cloneReminder(r);
                                projection.setDate(dateStr);
                                tasksForDate.add(projection);
                            } else {
                                tasksForDate.add(r);
                            }
                        }
                    } else {
                        tasksForDate.add(r);
                    }
                }
            }
        }

        tasksForDate.sort((r1, r2) -> {
            int p1 = getPriorityRank(r1);
            int p2 = getPriorityRank(r2);
            if (p1 != p2) return Integer.compare(p1, p2);

            String t1 = r1.getTime() != null ? r1.getTime() : "";
            String t2 = r2.getTime() != null ? r2.getTime() : "";
            return t1.compareTo(t2);
        });

        taskAdapter = new TaskAdapter(new ArrayList<>(tasksForDate), this, this);
        rvTasks.setAdapter(taskAdapter);

        if (tvEmptyState != null) {
            if (tasksForDate.isEmpty()) {
                Calendar today = Calendar.getInstance();
                boolean isToday = date.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                        date.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR);

                if (isToday) {
                    tvEmptyState.setText(R.string.no_tasks_today);
                } else {
                    tvEmptyState.setText(R.string.no_tasks_for_this_day);
                }
                tvEmptyState.setVisibility(View.VISIBLE);
                rvTasks.setVisibility(View.GONE);
            } else {
                tvEmptyState.setVisibility(View.GONE);
                rvTasks.setVisibility(View.VISIBLE);
            }
        }
    }

    private int getPriorityRank(Reminder r) {
        String cat = r.getCategory() != null ? r.getCategory() : "";
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_EVENT)) return 0;
        if (r.isUrgent()) return 1;
        if (r.isExam()) return 2;
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_PROJECT)) return 3;
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_TASK)) return 4;
        return 5;
    }

    private boolean isReminderOnDay(Reminder r, Calendar day) {
        return DateUtils.isReminderOnDay(r, day);
    }

    private Reminder cloneReminder(Reminder r) {
        Reminder clone = new Reminder();
        clone.setId(r.getId());
        clone.setTitle(r.getTitle());
        clone.setDescription(r.getDescription());
        clone.setDate(r.getDate());
        clone.setTime(r.getTime());
        clone.setStartTime(r.getStartTime());
        clone.setEndTime(r.getEndTime());
        clone.setAllDay(r.isAllDay());
        clone.setCategory(r.getCategory());
        clone.setLocation(r.getLocation());
        clone.setUrgent(r.isUrgent());
        clone.setDone(r.isDone());
        clone.setRepetition(r.getRepetition());
        clone.setRepetitionCount(r.getRepetitionCount());
        clone.setRepetitionEndDate(r.getRepetitionEndDate());
        clone.setRepetitionGroupId(r.getRepetitionGroupId());
        if (r.getDaysOfWeek() != null) {
            clone.setDaysOfWeek(new ArrayList<>(r.getDaysOfWeek()));
        }
        return clone;
    }

    @Override
    public void onItemClick(Reminder reminder) {
        Intent intent = new Intent(requireContext(), ReminderDetailActivity.class);
        intent.putExtra(ReminderDetailActivity.EXTRA_REMINDER, reminder);
        detailLauncher.launch(intent);
    }

    @Override
    public void onTaskCompleted(Reminder reminder) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
        String selectedDateStr = sdf.format(selectedDate.getTime());
        boolean examFinished = false;
        boolean examUnfinished = false;

        // Solo se completa la ocurrencia del día seleccionado, no toda la serie
        RecurringReminderHelper.Result result =
                RecurringReminderHelper.toggleCompletion(reminderList, reminder.getId(), selectedDateStr);
        if (result != null) {
            RecurringReminderHelper.updateAlarms(alarmHelper, result);
            if (result.isExam) {
                if (result.nowDone) examFinished = true;
                else examUnfinished = true;
            }
        }
        StorageHelper.saveTasks(requireContext(), reminderList);
        if (sharedViewModel != null) {
            sharedViewModel.setCachedTasks(reminderList);
            sharedViewModel.clearCalendarCache();
        }

        if (examFinished) {
            triggerPostExamGreeting(true);
        } else if (examUnfinished && sharedViewModel != null) {
            sharedViewModel.setCurrentGreeting(null);
        }

        organizeRemindersByDate();
        if (monthAdapter != null) {
            monthAdapter.setSelectedDate(selectedDate);
            monthAdapter.refreshMonthData();
        }
        updateStats();
        updateTasksForSelectedDate(selectedDate);
    }

    private void triggerPostExamGreeting(boolean justFinished) {
        SharedPreferences prefs = requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        String fullName = prefs.getString("username", "Usuario");
        String firstName = (fullName != null && fullName.contains(" ")) ? fullName.split(" ")[0] : fullName;

        List<Reminder> allTasks = StorageHelper.loadTasks(requireContext());
        String today = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(new Date());
        long todayTaskCount = allTasks.stream().filter(r -> !r.isDone() && today.equals(r.getDate())).count();
        boolean hasMoreExams = allTasks.stream().filter(r -> !r.isDone() && today.equals(r.getDate()) && r.isExam()).findFirst().isPresent();

        String greeting = GreetingManager.getRandomGreeting(requireContext(), firstName, (int) todayTaskCount, hasMoreExams, justFinished);
        if (sharedViewModel != null) {
            sharedViewModel.setCurrentGreeting(greeting);
            String currentLocale = getResources().getConfiguration().getLocales().get(0).toLanguageTag();
            sharedViewModel.setLastLocaleTag(currentLocale);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        reminderList = StorageHelper.loadTasks(requireContext());
        if (sharedViewModel != null) {
            sharedViewModel.setCachedTasks(reminderList);
            sharedViewModel.clearCalendarCache();
        }
        organizeRemindersByDate();
        if (monthAdapter != null) monthAdapter.refreshMonthData();
        updateStats();
        if (selectedDate != null) updateTasksForSelectedDate(selectedDate);
    }

    private void setupResponsiveViews() {
        setupHeaderAdapter();
        adjustMonthTextSize();
    }

    private void setupHeaderAdapter() {
        CalendarHeaderAdapter headerAdapter = new CalendarHeaderAdapter(requireContext());
        gridViewHeader.setAdapter(headerAdapter);
        ViewGroup.LayoutParams headerParams = gridViewHeader.getLayoutParams();
        headerParams.height = (int) (40 * getResources().getDisplayMetrics().density);
        gridViewHeader.setLayoutParams(headerParams);
    }

    private void adjustMonthTextSize() {
        float density = getResources().getDisplayMetrics().density;
        tvMonthYear.setTextSize(density >= 2.0f ? 20f : 18f);
    }

    private void organizeRemindersByDate() {
        remindersByDate = new HashMap<>();
        if (reminderList == null) return;
        for (Reminder reminder : reminderList) {
            String date = reminder.getDate();
            if (date != null) remindersByDate.computeIfAbsent(date, k -> new ArrayList<>()).add(reminder);
        }
    }

    private void updateStats() {
        if (reminderList == null || currentCalendar == null) return;

        Calendar monthStart = (Calendar) currentCalendar.clone();
        monthStart.set(Calendar.DAY_OF_MONTH, 1);
        monthStart.set(Calendar.HOUR_OF_DAY, 0);
        monthStart.set(Calendar.MINUTE, 0);
        monthStart.set(Calendar.SECOND, 0);
        monthStart.set(Calendar.MILLISECOND, 0);

        Calendar monthEnd = (Calendar) monthStart.clone();
        monthEnd.set(Calendar.DAY_OF_MONTH, monthEnd.getActualMaximum(Calendar.DAY_OF_MONTH));

        Date monthStartDate = monthStart.getTime();
        Date monthEndDate = monthEnd.getTime();

        List<Reminder> filteredList = new ArrayList<>();
        for (Reminder r : reminderList) {
            Date startDate = DateUtils.parseFlexibleDate(r.getDate());
            if (startDate == null) continue;
            Date endDate = (r.getEndDate() != null && !r.getEndDate().isEmpty())
                    ? DateUtils.parseFlexibleDate(r.getEndDate())
                    : startDate;
            if (endDate == null || endDate.before(startDate)) {
                endDate = startDate;
            }
            if (!startDate.after(monthEndDate) && !endDate.before(monthStartDate)) {
                filteredList.add(r);
            }
        }

        int total = filteredList.size();
        int completed = (int) filteredList.stream()
                .filter(r -> r.isDone() || DateUtils.isEventPast(r))
                .count();
        int pending = total - completed;

        tvStats.setText(getString(R.string.stats_format, total, completed, pending));
    }

    public void launchAddTaskActivity() {
        if (bottomSheetBehavior != null) {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        }
        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(null, selectedDate);
        bottomSheet.setOnReminderSavedListener(this::onReminderSaved);
        bottomSheet.show(getChildFragmentManager(), "AddReminderBottomSheet");
    }

    private void launchEditTaskSheet(Reminder reminder) {
        if (bottomSheetBehavior != null) {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        }
        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(reminder, null);
        bottomSheet.setOnReminderSavedListener(this::onReminderSaved);
        bottomSheet.show(getChildFragmentManager(), "EditReminderBottomSheet");
    }

    private void onReminderSaved(@Nullable Reminder savedReminder) {
        if (bottomSheetBehavior != null) {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        }
        if (selectedDate != null) {
            if (sharedViewModel != null) {
                sharedViewModel.setSelectedDate(selectedDate);
            }
            if (monthAdapter != null) {
                monthAdapter.setSelectedDate(selectedDate);
            }
        }
        onResume();
    }

    public Calendar getSelectedDate() { return selectedDate; }
}
