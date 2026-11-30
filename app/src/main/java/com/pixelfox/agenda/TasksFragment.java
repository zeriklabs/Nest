package com.pixelfox.agenda;

import static android.app.Activity.RESULT_OK;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.Fade;
import androidx.transition.TransitionManager;

import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetSequence;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import com.pixelfox.agenda.utils.LocaleHelper;
import com.pixelfox.agenda.utils.DateUtils;
import com.pixelfox.agenda.utils.RecurringReminderHelper;

public class TasksFragment extends Fragment implements TaskAdapter.OnTaskCompletedListener, TaskAdapter.OnItemClickListener {

    private List<Reminder> taskList;
    private List<Reminder> filteredTasks;
    private TaskAdapter taskAdapter;
    private String currentFilter;
    private ImageButton btnDeleteCompleted;
    private ImageButton btnFilter;
    private RecyclerView rvTasks;
    private LinearLayout emptyState;
    private TextView tvEmptyMessage;
    private MaterialCardView cardUpcomingEvents;
    private TextView tvUpcomingEventsCount;
    private String currentSort = "default";
    private ListenerRegistration realTimeSync;
    private AlarmHelper alarmHelper;
    private SharedViewModel sharedViewModel;
    private View cardTaskDetailsPanel;
    private View emptyDetailState;
    private View contentTaskDetails;
    private Chip detailChipCategory;
    private TextView detailTextViewTitle;
    private TextView detailTextViewDate;
    private TextView detailTextViewTime;
    private TextView detailTextViewDesc;
    private MaterialButton btnDetailDone;
    private MaterialButton btnDetailDelete;
    private Reminder selectedReminder;
    private boolean isTourShowing = false;
    private Runnable tourRunnable;
    private final Handler tourHandler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver restoreReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("TasksFragment", "Restore broadcast received");
            loadData();
        }
    };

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
                        loadData();
                    }
                } else if (result.getResultCode() == RESULT_OK) {
                    loadData();
                }
            });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        currentFilter = getString(R.string.filter_all);
        if (getContext() != null) {
            ContextCompat.registerReceiver(
                    requireContext(),
                    restoreReceiver,
                    new IntentFilter(StorageHelper.ACTION_DATA_RESTORED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
            );
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_tasks, container, false);

        alarmHelper = new AlarmHelper(requireContext());
        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        rvTasks = view.findViewById(R.id.rvTasks);
        emptyState = view.findViewById(R.id.empty_state_tasks);
        tvEmptyMessage = view.findViewById(R.id.tv_empty_message);
        cardTaskDetailsPanel = view.findViewById(R.id.cardTaskDetailsPanel);
        emptyDetailState = view.findViewById(R.id.emptyDetailState);
        contentTaskDetails = view.findViewById(R.id.contentTaskDetails);
        detailChipCategory = view.findViewById(R.id.detailChipCategory);
        detailTextViewTitle = view.findViewById(R.id.detailTextViewTitle);
        detailTextViewDate = view.findViewById(R.id.detailTextViewDate);
        detailTextViewTime = view.findViewById(R.id.detailTextViewTime);
        detailTextViewDesc = view.findViewById(R.id.detailTextViewDesc);
        btnDetailDone = view.findViewById(R.id.btnDetailDone);
        btnDetailDelete = view.findViewById(R.id.btnDetailDelete);

        if (btnDetailDone != null) {
            btnDetailDone.setOnClickListener(v -> {
                if (selectedReminder != null) {
                    toggleReminderDone(selectedReminder);
                }
            });
        }
        if (btnDetailDelete != null) {
            btnDetailDelete.setOnClickListener(v -> {
                if (selectedReminder != null) {
                    deleteReminder(selectedReminder);
                }
            });
        }
        ImageButton btnCalendarView = view.findViewById(R.id.btn_calendar_view);
        ChipGroup chipGroupFilter = view.findViewById(R.id.chip_group_filter);
        btnDeleteCompleted = view.findViewById(R.id.btn_delete_completed);
        btnFilter = view.findViewById(R.id.btn_filter);
        cardUpcomingEvents = view.findViewById(R.id.card_upcoming_events);
        tvUpcomingEventsCount = view.findViewById(R.id.tv_upcoming_events_count);

        if (cardUpcomingEvents != null) {
            cardUpcomingEvents.setOnClickListener(v -> {
                if (chipGroupFilter != null) {
                    // Animación suave de desvanecimiento para el banner
                    ViewGroup root = (ViewGroup) getView();
                    if (root != null) {
                        TransitionManager.beginDelayedTransition(root, new Fade().setDuration(300));
                    }
                    
                    chipGroupFilter.check(R.id.chip_events);
                    
                    // Asegurar que el scroll se mueva hasta el chip seleccionado
                    View eventChip = view.findViewById(R.id.chip_events);
                    View scrollView = view.findViewById(R.id.scroll_filter);
                    if (eventChip != null && scrollView instanceof HorizontalScrollView) {
                        scrollView.postDelayed(() -> {
                            ((HorizontalScrollView) scrollView).smoothScrollTo(eventChip.getLeft() - 40, 0);
                        }, 100);
                    }
                }
            });
        }

        if (rvTasks != null) {
            rvTasks.setLayoutManager(new LinearLayoutManager(requireContext()));
        }
        
        // Carga inmediata de datos (sin view.post) para evitar parpadeos
        loadData();
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            realTimeSync = StorageHelper.startRealTimeSync(requireContext(), this::loadData);
        }

        sharedViewModel.getMainTourFinished().observe(getViewLifecycleOwner(), finished -> {
            if (finished != null) {
                if (finished) {
                    checkAndShowTour();
                } else {
                    isTourShowing = false;
                }
            }
        });

        btnCalendarView.setOnClickListener(v -> {
            requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE)
                    .edit().putString("last_tasks_view", "calendar").apply();
            NavHostFragment.findNavController(this).navigate(R.id.action_tasksFragment_to_calendarGridFragment);
        });

        chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_all) currentFilter = getString(R.string.filter_all);
            else if (id == R.id.chip_urgent) currentFilter = getString(R.string.filter_important);
            else if (id == R.id.chip_reminders) currentFilter = getString(R.string.reminder_text);
            else if (id == R.id.chip_tasks) currentFilter = getString(R.string.task_label);
            else if (id == R.id.chip_projects) currentFilter = getString(R.string.project_label);
            else if (id == R.id.chip_exams) currentFilter = getString(R.string.exams_label);
            else if (id == R.id.chip_events) currentFilter = getString(R.string.event_label);
            else if (id == R.id.chip_completed) currentFilter = getString(R.string.completed_label);
            else if (id == R.id.chip_uncompleted) currentFilter = getString(R.string.filter_uncompleted);
            
            applyFilterAndSort();
        });

        btnDeleteCompleted.setOnClickListener(v -> {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.empty_completed_title)
                    .setMessage(R.string.empty_completed_msg)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.delete_label, (dialog, which) -> {
                        for (Reminder r : taskList) {
                            if (r.isDone()) {
                                CalendarSyncHelper.deleteReminderFromCalendar(requireContext(), r);
                            }
                        }
                        taskList.removeIf(Reminder::isDone);
                        StorageHelper.saveTasks(requireContext(), taskList);
                        loadData();
                    })
                    .show();
        });

        btnFilter.setOnClickListener(this::showFilterMenu);
        
        if (getArguments() != null && getArguments().getBoolean("open_dialog", false)) {
            view.post(this::launchAddTaskActivity);
            getArguments().remove("open_dialog");
        }

        return view;
    }

    private void checkAndShowTour() {
        if (!isAdded() || isTourShowing) return;

        // Bloquear si ya hay un tour activo de otra pestaña
        if (sharedViewModel != null && Boolean.TRUE.equals(sharedViewModel.getIsAnyTourActive().getValue())) {
            return;
        }

        SharedPreferences prefs = requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        if (prefs.getBoolean("tour_shown", false) && !prefs.getBoolean("tour_tasks_shown", false)) {
            isTourShowing = true;
            showTasksTour();
        }
    }

    private void showTasksTour() {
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
            
            View calendarBtn = view.findViewById(R.id.btn_calendar_view);
            View filterTarget = view.findViewById(R.id.filter_row);
            
            List<TapTarget> targets = new ArrayList<>();

            if (calendarBtn != null) {
                targets.add(TapTarget.forView(calendarBtn, getString(R.string.calendar_view_title), getString(R.string.tour_tasks_calendar_desc))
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
                        .targetRadius(30)
                        .outerCircleAlpha(0.96f));
            }

            if (filterTarget != null) {
                targets.add(TapTarget.forView(filterTarget, getString(R.string.tour_tasks_filters_title), getString(R.string.tour_tasks_filters_desc))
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
                        .targetRadius(70)
                        .outerCircleAlpha(0.96f));
            }

            View fab = requireActivity().findViewById(R.id.fab_new_task);
            if (fab != null && fab.getVisibility() == View.VISIBLE) {
                targets.add(TapTarget.forView(fab, getString(R.string.tour_tasks_new_title), getString(R.string.tour_tasks_new_desc))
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
                                        .edit().putBoolean("tour_tasks_shown", true).apply();
                                StorageHelper.updateTourStatusInCloud(StorageHelper.TOUR_TASKS_SHOWN_KEY, true);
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

    public void loadData() {
        // Intentar usar caché de memoria primero para rapidez en UI
        taskList = StorageHelper.getMemoryTasks();
        
        if (taskList == null) {
            // Si no hay en memoria, cargar asíncronamente
            new Thread(() -> {
                List<Reminder> tasks = StorageHelper.loadTasks(requireContext());
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        taskList = tasks;
                        applyFilterAndSort();
                    });
                }
            }).start();
        } else {
            applyFilterAndSort();
        }
    }

    private void applyFilterAndSort() {
        Calendar todayMidnight = Calendar.getInstance();
        todayMidnight.set(Calendar.HOUR_OF_DAY, 0);
        todayMidnight.set(Calendar.MINUTE, 0);
        todayMidnight.set(Calendar.SECOND, 0);
        todayMidnight.set(Calendar.MILLISECOND, 0);
        Date today = todayMidnight.getTime();
        
        Calendar futureLimit = (Calendar) todayMidnight.clone();
        futureLimit.add(Calendar.DAY_OF_YEAR, 30); // Límite de 30 días para no saturar la vista "Todos"
        Date limitDate = futureLimit.getTime();

        Date now = new Date();

        if (taskList == null) {
            taskList = new ArrayList<>();
        }

        // Calcular eventos lejanos (más de 30 días) para el banner
        long distantEventsCount = taskList.stream().filter(r -> {
            if (r.isDone() || !Reminder.CATEGORY_EVENT.equals(r.getCategory())) return false;
            Date eventStartDate = parseFlexibleDate(r.getDate());
            return eventStartDate != null && eventStartDate.after(limitDate);
        }).count();

        updateUpcomingEventsBanner((int) distantEventsCount);

        filteredTasks = taskList.stream().filter(r -> {
            boolean isEvent = Reminder.CATEGORY_EVENT.equals(r.getCategory());
            boolean isPastResult = false;

            String dateToCheck = (r.getEndDate() != null && !r.getEndDate().isEmpty()) ? r.getEndDate() : r.getDate();
            if (isEvent) {
                if (r.isAllDay()) {
                    Date eventEndDate = parseFlexibleDate(dateToCheck);
                    if (eventEndDate != null && eventEndDate.before(today)) isPastResult = true;
                } else {
                    String time = (r.getEndTime() != null && !r.getEndTime().isEmpty()) ? r.getEndTime() : (r.getTime() != null ? r.getTime() : "23:59");
                    Date fullEndDate = parseFullDateTime(dateToCheck, time);
                    if (fullEndDate != null && fullEndDate.before(now)) isPastResult = true;
                }
            } else {
                Date dueDate = parseFlexibleDate(r.getDate());
                if (dueDate != null && dueDate.before(today)) isPastResult = true;
            }

            // 1. Identificar si el elemento está EFECTIVAMENTE TERMINADO
            // Para tareas/exámenes es si r.isDone().
            // Para eventos es si r.isDone() O si ya pasó su fecha/hora (isPastResult).
            boolean isEffectivelyDone = r.isDone() || (isEvent && isPastResult);

            if (isEffectivelyDone) {
                // Si está terminado, SOLO se muestra en la pestaña de "Completados"
                return currentFilter.equals(getString(R.string.completed_label));
            }

            // 2. Si NO está terminado, pero ya pasó la fecha (ATRASADO)
            // Esto solo aplica a tareas/exámenes, ya que los eventos pasados se manejan arriba como terminados.
            if (isPastResult && !isEvent) {
                // Solo se muestra en la pestaña de "Sin completar"
                return currentFilter.equals(getString(R.string.filter_uncompleted));
            }

            // 3. Filtrar lo PENDIENTE FUTURO según la categoría seleccionada
            if (currentFilter.equals(getString(R.string.filter_all))) {
                if (isEvent) {
                    Date eventStartDate = parseFlexibleDate(r.getDate());
                    // Regla de 30 días para no saturar la vista general con eventos lejanos
                    return eventStartDate != null && !eventStartDate.after(limitDate);
                }
                return true;
            }

            if (currentFilter.equals(getString(R.string.filter_important))) {
                return r.isUrgent();
            }

            if (currentFilter.equals(getString(R.string.event_label))) {
                return isEvent;
            }

            // Evitar que aparezcan en categorías específicas si estamos en la pestaña de "Completados" o "Sin completar"
            if (currentFilter.equals(getString(R.string.completed_label)) || 
                currentFilter.equals(getString(R.string.filter_uncompleted))) {
                return false;
            }

            String internalFilter = StorageHelper.getInternalCategory(requireContext(), currentFilter);
            return internalFilter.equalsIgnoreCase(r.getCategory());
        }).collect(Collectors.toList());

        sortList(filteredTasks);
        updateAdapter();
    }

    private void updateUpcomingEventsBanner(int count) {
        if (cardUpcomingEvents == null || tvUpcomingEventsCount == null) return;
        
        boolean shouldShow = count > 0 && currentFilter.equals(getString(R.string.filter_all));
        
        if (shouldShow && cardUpcomingEvents.getVisibility() == View.GONE) {
            ViewGroup root = (ViewGroup) getView();
            if (root != null) TransitionManager.beginDelayedTransition(root, new Fade().setDuration(200));
            cardUpcomingEvents.setVisibility(View.VISIBLE);
            tvUpcomingEventsCount.setText(getString(R.string.upcoming_events_format, count));
        } else if (!shouldShow && cardUpcomingEvents.getVisibility() == View.VISIBLE) {
            // Animación de salida se maneja en el click o aquí si es por cambio de filtro manual
            cardUpcomingEvents.setVisibility(View.GONE);
        } else if (shouldShow) {
            tvUpcomingEventsCount.setText(getString(R.string.upcoming_events_format, count));
        }
    }

    private void deleteTaskPermanently(Reminder reminder) {
        CalendarSyncHelper.deleteReminderFromCalendar(requireContext(), reminder);
        taskList.removeIf(r -> r.getId().equals(reminder.getId()));
        StorageHelper.saveTasks(requireContext(), taskList);
        alarmHelper.cancelAlarm(reminder);
        loadData();
        Toast.makeText(requireContext(), R.string.msg_reminder_deleted, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (getContext() != null) {
            try {
                getContext().unregisterReceiver(restoreReceiver);
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (tourRunnable != null) tourHandler.removeCallbacks(tourRunnable);
        if (isTourShowing && sharedViewModel != null) {
            sharedViewModel.setIsAnyTourActive(false);
        }
        if (realTimeSync != null) realTimeSync.remove();
        rvTasks = null;
        emptyState = null;
        tvEmptyMessage = null;
    }

    private void showFilterMenu(View v) {
        PopupMenu popup = new PopupMenu(requireContext(), v);
        popup.getMenu().add(0, 0, 0, R.string.sort_default);
        popup.getMenu().add(0, 1, 1, R.string.sort_date);
        popup.getMenu().add(0, 2, 2, R.string.sort_alpha);
        
        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 0: currentSort = "default"; break;
                case 1: currentSort = "date"; break;
                case 2: currentSort = "alpha"; break;
            }
            applyFilterAndSort();
            return true;
        });
        popup.show();
    }

    private void sortList(List<Reminder> list) {
        boolean isCompletedFilter = currentFilter.equals(getString(R.string.completed_label));

        if (currentSort.equals("alpha")) {
            list.sort(Comparator.comparing(Reminder::getTitle, String.CASE_INSENSITIVE_ORDER));
        } else if (currentSort.equals("date")) {
            list.sort((r1, r2) -> {
                Date d1 = parseFlexibleDate(r1.getDate());
                Date d2 = parseFlexibleDate(r2.getDate());
                if (d1 == null || d2 == null) return 0;
                
                // Para completados, ordenamos por fecha descendente (más recientes arriba)
                int dateCompare = isCompletedFilter ? d2.compareTo(d1) : d1.compareTo(d2);
                if (dateCompare != 0) return dateCompare;
                
                String t1 = r1.getTime() != null ? r1.getTime() : "";
                String t2 = r2.getTime() != null ? r2.getTime() : "";
                return isCompletedFilter ? t2.compareTo(t1) : t1.compareTo(t2);
            });
        } else {
            // "default" - Orden de prioridad: Eventos, Urgentes, Exámenes, Proyectos, Tareas, Recordatorios
            list.sort((r1, r2) -> {
                // En la pestaña de completados, ignoramos prioridad y vamos directo a fecha descendente
                if (isCompletedFilter) {
                    Date d1 = parseFlexibleDate(r1.getDate());
                    Date d2 = parseFlexibleDate(r2.getDate());
                    if (d1 != null && d2 != null) {
                        int dateCompare = d2.compareTo(d1);
                        if (dateCompare != 0) return dateCompare;
                    }
                    String t1 = r1.getTime() != null ? r1.getTime() : "";
                    String t2 = r2.getTime() != null ? r2.getTime() : "";
                    return t2.compareTo(t1);
                }

                int p1 = getPriorityRank(r1);
                int p2 = getPriorityRank(r2);
                if (p1 != p2) return Integer.compare(p1, p2);
                
                // Si tienen misma prioridad, por fecha
                Date d1 = parseFlexibleDate(r1.getDate());
                Date d2 = parseFlexibleDate(r2.getDate());
                if (d1 != null && d2 != null) {
                    int dateCompare = d1.compareTo(d2);
                    if (dateCompare != 0) return dateCompare;
                }
                
                String t1 = r1.getTime() != null ? r1.getTime() : "";
                String t2 = r2.getTime() != null ? r2.getTime() : "";
                return t1.compareTo(t2);
            });
        }
    }

    private int getPriorityRank(Reminder r) {
        String cat = r.getCategory() != null ? r.getCategory() : "";
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_EVENT)) return 0;
        if (r.isUrgent()) return 1;
        if (r.isExam()) return 2;
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_PROJECT)) return 3;
        if (cat.equalsIgnoreCase(Reminder.CATEGORY_TASK)) return 4;
        return 5; // Recordatorios y otros
    }

    private Date parseFlexibleDate(String dateStr) {
        return DateUtils.parseFlexibleDate(dateStr);
    }

    private boolean isFutureDate(String dateStr) {
        Date d = parseFlexibleDate(dateStr);
        if (d == null) return false;
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);
        return d.after(today.getTime());
    }

    private Date parseFullDateTime(String dateStr, String timeStr) {
        return DateUtils.parseFullDateTime(dateStr, timeStr);
    }

    private void updateAdapter() {
        List<Object> adapterItems = new ArrayList<>();
        
        if (currentSort.equals("alpha")) {
            // Modo alfabético plano para todas las categorías
            if (currentFilter.equals(getString(R.string.event_label)) || currentFilter.equals(getString(R.string.filter_uncompleted))) {
                String lastLetter = "";
                for (Reminder r : filteredTasks) {
                    String title = r.getTitle() != null ? r.getTitle().trim() : "";
                    if (!title.isEmpty()) {
                        String firstLetter = title.substring(0, 1).toUpperCase();
                        if (!firstLetter.equals(lastLetter)) {
                            adapterItems.add(firstLetter);
                            lastLetter = firstLetter;
                        }
                        adapterItems.add(r);
                    }
                }
            } else {
                adapterItems.addAll(filteredTasks);
            }
            taskAdapter = new TaskAdapter(adapterItems, this, this);
            taskAdapter.setBriefingMode(false);
        } else if (currentSort.equals("date")) {
            // NUEVA LÓGICA: Cuando se ordena por fecha, mostrar encabezados de meses
            groupTasksByMonth(adapterItems);
            taskAdapter = new TaskAdapter(adapterItems, this, this);
            taskAdapter.setBriefingMode(false);
        } else if (currentFilter.equals(getString(R.string.filter_uncompleted))) {
            // Estilo NowBrief para "Sin completar" (agrupado por categoría para dar toque único)
            groupUncompletedByType(adapterItems);
            taskAdapter = new TaskAdapter(adapterItems, this, this);
            taskAdapter.setBriefingMode(false); // No usar línea del tiempo en vistas mixtas
        } else if (currentFilter.equals(getString(R.string.event_label))) {
            // Lógica especial de línea del tiempo para Eventos (Ya existente)
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            Date todayDate = cal.getTime();
            
            cal.add(Calendar.DAY_OF_YEAR, 7);
            Date weekLimit = cal.getTime();
            
            cal.add(Calendar.DAY_OF_YEAR, 7);
            Date twoWeeksLimit = cal.getTime();
            
            List<Reminder> ongoingEvents = new ArrayList<>();
            List<Reminder> todayEvents = new ArrayList<>();
            List<Reminder> thisWeekEvents = new ArrayList<>();
            List<Reminder> nextTwoWeeksEvents = new ArrayList<>();
            LinkedHashMap<String, List<Reminder>> monthlyEvents = new LinkedHashMap<>();
            
            SimpleDateFormat monthFormat = new SimpleDateFormat("MMMM yyyy", Locale.getDefault());
            
            for (Reminder r : filteredTasks) {
                Date start = parseFlexibleDate(r.getDate());
                if (start == null) continue;

                Calendar startCal = Calendar.getInstance();
                startCal.setTime(start);
                startCal.set(Calendar.HOUR_OF_DAY, 0);
                startCal.set(Calendar.MINUTE, 0);
                startCal.set(Calendar.SECOND, 0);
                startCal.set(Calendar.MILLISECOND, 0);
                Date startDateOnly = startCal.getTime();

                Date end = (r.getEndDate() != null && !r.getEndDate().isEmpty()) ? parseFlexibleDate(r.getEndDate()) : start;
                Calendar endCal = Calendar.getInstance();
                endCal.setTime(end != null ? end : start);
                endCal.set(Calendar.HOUR_OF_DAY, 0);
                endCal.set(Calendar.MINUTE, 0);
                endCal.set(Calendar.SECOND, 0);
                endCal.set(Calendar.MILLISECOND, 0);
                Date endDateOnly = endCal.getTime();

                boolean isMultiDay = r.getEndDate() != null && !r.getEndDate().isEmpty() && !r.getEndDate().equals(r.getDate());

                if (isMultiDay && todayDate.getTime() >= startDateOnly.getTime() && todayDate.getTime() <= endDateOnly.getTime()) {
                    ongoingEvents.add(r);
                } else if (startDateOnly.equals(todayDate)) {
                    todayEvents.add(r);
                } else if (startDateOnly.after(todayDate) && !startDateOnly.after(weekLimit)) {
                    thisWeekEvents.add(r);
                } else if (startDateOnly.after(weekLimit) && !startDateOnly.after(twoWeeksLimit)) {
                    nextTwoWeeksEvents.add(r);
                } else if (startDateOnly.after(twoWeeksLimit)) {
                    String monthKey = monthFormat.format(start);
                    monthKey = monthKey.substring(0, 1).toUpperCase() + monthKey.substring(1);
                    monthlyEvents.computeIfAbsent(monthKey, k -> new ArrayList<>()).add(r);
                }
            }
            
            if (!ongoingEvents.isEmpty()) {
                adapterItems.add(getString(R.string.header_ongoing_events));
                adapterItems.addAll(ongoingEvents);
            }
            if (!todayEvents.isEmpty()) {
                adapterItems.add(getString(R.string.header_today_events));
                adapterItems.addAll(todayEvents);
            }
            if (!thisWeekEvents.isEmpty()) {
                adapterItems.add(getString(R.string.header_this_week));
                adapterItems.addAll(thisWeekEvents);
            }
            if (!nextTwoWeeksEvents.isEmpty()) {
                adapterItems.add(getString(R.string.header_next_two_weeks));
                adapterItems.addAll(nextTwoWeeksEvents);
            }
            for (Map.Entry<String, List<Reminder>> entry : monthlyEvents.entrySet()) {
                adapterItems.add(entry.getKey());
                adapterItems.addAll(entry.getValue());
            }
            taskAdapter = new TaskAdapter(adapterItems, this, this);
            taskAdapter.setBriefingMode(true);
        } else {
            // Lógica NowBrief para todas las demás categorías (Todos, Exámenes, Proyectos, etc.)
            groupTasksNowBrief(adapterItems);
            taskAdapter = new TaskAdapter(adapterItems, this, this);
            taskAdapter.setBriefingMode(false); // No usar línea del tiempo en vistas mixtas
        }

        if (btnDeleteCompleted != null) {
            btnDeleteCompleted.setVisibility(currentFilter.equals(getString(R.string.completed_label)) ? View.VISIBLE : View.GONE);
        }
        if (rvTasks != null) {
            rvTasks.setAdapter(taskAdapter);
        }

        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE && cardTaskDetailsPanel != null) {
            if (selectedReminder != null) {
                boolean found = false;
                for (Object obj : adapterItems) {
                    if (obj instanceof Reminder && ((Reminder) obj).getId() != null && ((Reminder) obj).getId().equals(selectedReminder.getId())) {
                        found = true;
                        showReminderDetailsInPanel((Reminder) obj);
                        break;
                    }
                }
                if (!found) {
                    selectedReminder = null;
                    if (emptyDetailState != null) emptyDetailState.setVisibility(View.VISIBLE);
                    if (contentTaskDetails != null) contentTaskDetails.setVisibility(View.GONE);
                }
            } else {
                if (emptyDetailState != null) emptyDetailState.setVisibility(View.VISIBLE);
                if (contentTaskDetails != null) contentTaskDetails.setVisibility(View.GONE);
            }
        }
        
        updateEmptyState();
    }

    private void groupTasksByMonth(List<Object> adapterItems) {
        if (filteredTasks == null) return;
        
        SimpleDateFormat monthFormat = new SimpleDateFormat("MMMM yyyy", Locale.getDefault());
        String lastMonth = "";
        
        for (Reminder r : filteredTasks) {
            Date d = parseFlexibleDate(r.getDate());
            if (d != null) {
                String currentMonth = monthFormat.format(d);
                currentMonth = currentMonth.substring(0, 1).toUpperCase() + currentMonth.substring(1);
                
                if (!currentMonth.equals(lastMonth)) {
                    adapterItems.add(currentMonth);
                    lastMonth = currentMonth;
                }
            }
            adapterItems.add(r);
        }
    }

    private void groupUncompletedByType(List<Object> adapterItems) {
        List<Reminder> exams = new ArrayList<>();
        List<Reminder> projects = new ArrayList<>();
        List<Reminder> tasks = new ArrayList<>();
        List<Reminder> reminders = new ArrayList<>();
        List<Reminder> events = new ArrayList<>();

        for (Reminder r : filteredTasks) {
            String cat = r.getCategory() != null ? r.getCategory() : "";
            if (cat.equalsIgnoreCase(Reminder.CATEGORY_EXAM)) exams.add(r);
            else if (cat.equalsIgnoreCase(Reminder.CATEGORY_PROJECT)) projects.add(r);
            else if (cat.equalsIgnoreCase(Reminder.CATEGORY_TASK)) tasks.add(r);
            else if (cat.equalsIgnoreCase(Reminder.CATEGORY_EVENT)) events.add(r);
            else reminders.add(r);
        }

        if (!exams.isEmpty()) {
            adapterItems.add(getString(R.string.header_exams_past));
            adapterItems.addAll(exams);
        }
        if (!projects.isEmpty()) {
            adapterItems.add(getString(R.string.header_projects_past));
            adapterItems.addAll(projects);
        }
        if (!tasks.isEmpty()) {
            adapterItems.add(getString(R.string.header_tasks_past));
            adapterItems.addAll(tasks);
        }
        if (!events.isEmpty()) {
            adapterItems.add(getString(R.string.header_past_due) + " (Eventos)");
            adapterItems.addAll(events);
        }
        if (!reminders.isEmpty()) {
            adapterItems.add(getString(R.string.header_reminders_past));
            adapterItems.addAll(reminders);
        }
    }

    private void groupTasksNowBrief(List<Object> adapterItems) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        Date today = cal.getTime();
        
        cal.add(Calendar.DAY_OF_YEAR, 1);
        Date tomorrow = cal.getTime();
        
        cal.add(Calendar.DAY_OF_YEAR, 6);
        Date weekLimit = cal.getTime();

        List<Reminder> todayList = new ArrayList<>();
        List<Reminder> tomorrowList = new ArrayList<>();
        List<Reminder> comingDaysList = new ArrayList<>();
        List<Reminder> laterList = new ArrayList<>();

        for (Reminder r : filteredTasks) {
            Date d = parseFlexibleDate(r.getDate());
            if (d == null || d.equals(today) || d.before(today)) {
                todayList.add(r);
            } else if (d.equals(tomorrow)) {
                tomorrowList.add(r);
            } else if (d.before(weekLimit) || d.equals(weekLimit)) {
                comingDaysList.add(r);
            } else {
                laterList.add(r);
            }
        }

        String headerToday, headerTomorrow, headerComing, headerLater;

        if (currentFilter.equals(getString(R.string.exams_label))) {
            headerToday = getString(R.string.header_exams_today);
            headerTomorrow = getString(R.string.header_exams_tomorrow);
            headerComing = getString(R.string.header_exams_coming);
            headerLater = getString(R.string.header_exams_later);
        } else if (currentFilter.equals(getString(R.string.project_label))) {
            headerToday = getString(R.string.header_projects_today);
            headerTomorrow = getString(R.string.header_projects_tomorrow);
            headerComing = getString(R.string.header_projects_in_progress);
            headerLater = "";
            
            if (!todayList.isEmpty()) {
                adapterItems.add(headerToday);
                adapterItems.addAll(todayList);
            }
            if (!tomorrowList.isEmpty()) {
                adapterItems.add(headerTomorrow);
                adapterItems.addAll(tomorrowList);
            }
            List<Reminder> inProgress = new ArrayList<>(comingDaysList);
            inProgress.addAll(laterList);
            if (!inProgress.isEmpty()) {
                adapterItems.add(headerComing);
                adapterItems.addAll(inProgress);
            }
            return;
        } else if (currentFilter.equals(getString(R.string.task_label))) {
            headerToday = getString(R.string.header_tasks_today);
            headerTomorrow = getString(R.string.header_tasks_tomorrow);
            headerComing = getString(R.string.header_tasks_coming);
            headerLater = getString(R.string.header_tasks_later);
        } else if (currentFilter.equals(getString(R.string.reminder_text))) {
            headerToday = getString(R.string.header_reminders_today);
            headerTomorrow = getString(R.string.header_reminders_tomorrow);
            headerComing = getString(R.string.header_reminders_coming);
            headerLater = getString(R.string.header_reminders_later);
        } else if (currentFilter.equals(getString(R.string.filter_important))) {
            headerToday = getString(R.string.header_urgent_today);
            headerTomorrow = getString(R.string.header_urgent_upcoming);
            
            if (!todayList.isEmpty()) {
                adapterItems.add(headerToday);
                adapterItems.addAll(todayList);
            }
            List<Reminder> upcomingUrgent = new ArrayList<>(tomorrowList);
            upcomingUrgent.addAll(comingDaysList);
            upcomingUrgent.addAll(laterList);
            if (!upcomingUrgent.isEmpty()) {
                adapterItems.add(headerTomorrow);
                adapterItems.addAll(upcomingUrgent);
            }
            return;
        } else if (currentFilter.equals(getString(R.string.completed_label))) {
            if (filteredTasks.isEmpty()) return;

            if (filteredTasks.size() <= 20) {
                adapterItems.add(getString(R.string.recent_completed_header));
                adapterItems.addAll(filteredTasks);
            } else {
                adapterItems.add(getString(R.string.recent_completed_header));
                adapterItems.addAll(filteredTasks.subList(0, 20));
                adapterItems.add(getString(R.string.old_completed_header));
                adapterItems.addAll(filteredTasks.subList(20, filteredTasks.size()));
            }
            return;
        } else {
            headerToday = getString(R.string.briefing_header_today);
            headerTomorrow = getString(R.string.briefing_header_tomorrow);
            headerComing = getString(R.string.briefing_header_coming_days);
            headerLater = getString(R.string.briefing_header_later);
        }

        if (!todayList.isEmpty()) {
            adapterItems.add(headerToday);
            adapterItems.addAll(todayList);
        }
        if (!tomorrowList.isEmpty()) {
            adapterItems.add(headerTomorrow);
            adapterItems.addAll(tomorrowList);
        }
        if (!comingDaysList.isEmpty()) {
            adapterItems.add(headerComing);
            adapterItems.addAll(comingDaysList);
        }
        if (!laterList.isEmpty()) {
            adapterItems.add(headerLater);
            adapterItems.addAll(laterList);
        }
    }

    private void updateEmptyState() {
        if (emptyState == null || tvEmptyMessage == null) return;
        
        if (filteredTasks == null || filteredTasks.isEmpty()) {
            emptyState.setVisibility(View.VISIBLE);
            rvTasks.setVisibility(View.GONE);
            
            String message;
            if (currentFilter.equals(getString(R.string.reminder_text))) message = getString(R.string.no_reminders_scheduled);
            else if (currentFilter.equals(getString(R.string.task_label))) message = getString(R.string.no_tasks_scheduled);
            else if (currentFilter.equals(getString(R.string.project_label))) message = getString(R.string.no_projects_scheduled);
            else if (currentFilter.equals(getString(R.string.exams_label))) message = getString(R.string.no_exams_scheduled);
            else if (currentFilter.equals(getString(R.string.event_label))) message = getString(R.string.no_events_scheduled);
            else if (currentFilter.equals(getString(R.string.completed_label))) message = getString(R.string.no_completed_tasks);
            else if (currentFilter.equals(getString(R.string.filter_uncompleted))) message = getString(R.string.all_up_to_date);
            else message = getString(R.string.no_pending_tasks);
            
            tvEmptyMessage.setText(message);
        } else {
            emptyState.setVisibility(View.GONE);
            rvTasks.setVisibility(View.VISIBLE);
        }
    }

    public void launchAddTaskActivity() {
        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(null, null);
        bottomSheet.setOnReminderSavedListener(r -> loadData());
        bottomSheet.show(getChildFragmentManager(), "AddReminderBottomSheet");
    }

    private void launchEditTaskSheet(Reminder reminder) {
        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(reminder, null);
        bottomSheet.setOnReminderSavedListener(r -> loadData());
        bottomSheet.show(getChildFragmentManager(), "EditReminderBottomSheet");
    }

    @Override
    public void onTaskCompleted(Reminder reminder) {
        Reminder current = null;
        for (Reminder r : taskList) {
            if (r.getId().equals(reminder.getId())) {
                current = r;
                break;
            }
        }
        if (current == null) return;

        boolean isRecurring = RecurringReminderHelper.isRecurring(current);
        if (isRecurring && !current.isDone() && isFutureDate(current.getDate())) {
            Toast.makeText(requireContext(), getString(R.string.error_task_not_yet_format, current.getDate()), Toast.LENGTH_SHORT).show();
            loadData();
            return;
        }

        // Para recordatorios repetidos solo se completa la ocurrencia actual y el original avanza
        RecurringReminderHelper.Result result =
                RecurringReminderHelper.toggleCompletion(taskList, current.getId(), current.getDate());
        if (result == null) return;

        RecurringReminderHelper.updateAlarms(alarmHelper, result);
        if (result.master != null) {
            if (result.master.isDone()) {
                CalendarSyncHelper.deleteReminderFromCalendar(requireContext(), result.master);
            } else {
                long eventId = CalendarSyncHelper.syncReminderToCalendar(requireContext(), result.master);
                if (eventId != -1) result.master.setGoogleCalendarEventId(eventId);
            }
        }
        if (isRecurring && result.nowDone && result.master != null && !result.master.isDone()) {
            Toast.makeText(requireContext(), R.string.msg_task_updated_next, Toast.LENGTH_SHORT).show();
        }

        boolean examFinished = result.isExam && result.nowDone;
        boolean examUnfinished = result.isExam && !result.nowDone;
        StorageHelper.saveTasks(requireContext(), taskList);
        
        if (examFinished) {
            triggerPostExamGreeting(true);
        } else if (examUnfinished) {
            triggerPostExamGreeting(false);
        }
        
        loadData();
    }

    private void triggerPostExamGreeting(boolean justFinished) {
        SharedPreferences prefs = requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        String fullName = prefs.getString("username", "Usuario");
        String firstName = (fullName != null && fullName.contains(" ")) ? fullName.split(" ")[0] : fullName;

        Calendar todayCal = Calendar.getInstance();
        long todayTaskCount = taskList.stream().filter(r -> !r.isDone() && DateUtils.isReminderOnDay(r, todayCal)).count();
        boolean hasMoreExams = taskList.stream().filter(r -> !r.isDone() && DateUtils.isReminderOnDay(r, todayCal) && r.isExam()).findFirst().isPresent();

        String greeting = GreetingManager.getRandomGreeting(requireContext(), firstName, (int) todayTaskCount, hasMoreExams, justFinished);
        sharedViewModel.setCurrentGreeting(greeting);
        String currentLocale = getResources().getConfiguration().getLocales().get(0).toLanguageTag();
        sharedViewModel.setLastLocaleTag(currentLocale);
    }

    @Override
    public void onItemClick(Reminder reminder) {
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE && cardTaskDetailsPanel != null) {
            showReminderDetailsInPanel(reminder);
        } else {
            Intent intent = new Intent(requireContext(), ReminderDetailActivity.class);
            intent.putExtra(ReminderDetailActivity.EXTRA_REMINDER, reminder);
            detailLauncher.launch(intent);
        }
    }

    private void showReminderDetailsInPanel(Reminder r) {
        if (contentTaskDetails == null || emptyDetailState == null) return;
        selectedReminder = r;
        emptyDetailState.setVisibility(View.GONE);
        contentTaskDetails.setVisibility(View.VISIBLE);

        if (detailTextViewTitle != null) detailTextViewTitle.setText(r.getTitle() != null ? r.getTitle() : getString(R.string.reminder_text));
        if (detailTextViewDate != null) detailTextViewDate.setText(r.getDate() != null && !r.getDate().isEmpty() ? r.getDate() : "-");
        if (detailTextViewTime != null) {
            if (r.getTime() != null && !r.getTime().isEmpty()) {
                detailTextViewTime.setVisibility(View.VISIBLE);
                detailTextViewTime.setText(r.getTime());
            } else {
                detailTextViewTime.setVisibility(View.GONE);
            }
        }
        if (detailTextViewDesc != null) {
            String desc = r.getDescription();
            if (desc != null && !desc.isEmpty()) {
                detailTextViewDesc.setVisibility(View.VISIBLE);
                detailTextViewDesc.setText(desc);
            } else {
                detailTextViewDesc.setVisibility(View.GONE);
            }
        }
        if (detailChipCategory != null) {
            String category = r.getCategory();
            if (category == null || category.isEmpty()) category = "Recordatorio";
            detailChipCategory.setText(category);
        }
        if (btnDetailDone != null) {
            boolean isEvent = Reminder.CATEGORY_EVENT.equals(r.getCategory());
            if (isEvent) {
                btnDetailDone.setVisibility(View.GONE);
            } else {
                btnDetailDone.setVisibility(View.VISIBLE);
                btnDetailDone.setText(r.isDone() ? R.string.action_mark_undone : R.string.action_mark_done);
            }
        }
    }

    private void toggleReminderDone(Reminder r) {
        List<Reminder> allTasks = StorageHelper.loadTasks(requireContext());
        RecurringReminderHelper.Result result =
                RecurringReminderHelper.toggleCompletion(allTasks, r.getId(), r.getDate());
        RecurringReminderHelper.updateAlarms(alarmHelper, result);
        StorageHelper.saveTasks(requireContext(), allTasks);
        loadData();
        showReminderDetailsInPanel(result != null && result.master != null ? result.master : r);
    }

    private void deleteReminder(Reminder r) {
        List<Reminder> allTasks = StorageHelper.loadTasks(requireContext());
        allTasks.removeIf(item -> item.getId() != null && item.getId().equals(r.getId()));
        StorageHelper.saveTasks(requireContext(), allTasks);
        selectedReminder = null;
        if (emptyDetailState != null) emptyDetailState.setVisibility(View.VISIBLE);
        if (contentTaskDetails != null) contentTaskDetails.setVisibility(View.GONE);
        loadData();
    }
}
