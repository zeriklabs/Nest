package com.pixelfox.agenda;



import static android.app.Activity.RESULT_OK;



import android.Manifest;

import android.annotation.SuppressLint;

import android.content.BroadcastReceiver;

import android.content.Context;

import android.content.Intent;

import android.content.IntentFilter;

import android.content.SharedPreferences;

import android.content.pm.PackageManager;

import android.content.res.Configuration;
import android.net.ConnectivityManager;

import android.net.Network;

import android.net.NetworkCapabilities;

import android.net.NetworkInfo;
import android.net.NetworkRequest;

import android.graphics.Typeface;
import android.os.Bundle;

import android.os.Handler;

import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.messaging.FirebaseMessaging;
import com.pixelfox.agenda.utils.SyncManager;

import android.view.LayoutInflater;

import android.view.View;

import android.view.ViewGroup;

import android.view.animation.LinearInterpolator;

import android.widget.ImageButton;

import android.widget.ImageView;

import android.widget.LinearLayout;

import android.widget.PopupMenu;

import android.widget.TextView;
import android.widget.Toast;

import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetSequence;

import androidx.core.widget.NestedScrollView;
import androidx.core.widget.TextViewCompat;
import androidx.constraintlayout.motion.widget.MotionLayout;
import android.content.res.ColorStateList;
import com.google.android.material.color.MaterialColors;



import androidx.activity.result.ActivityResultLauncher;

import androidx.activity.result.contract.ActivityResultContracts;

import androidx.annotation.NonNull;

import androidx.annotation.Nullable;

import androidx.core.content.ContextCompat;

import androidx.fragment.app.Fragment;

import androidx.lifecycle.ViewModelProvider;

import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import androidx.recyclerview.widget.RecyclerView;

import androidx.recyclerview.widget.StaggeredGridLayoutManager;



import com.bumptech.glide.Glide;

import com.bumptech.glide.load.engine.DiskCacheStrategy;

import com.google.android.gms.location.FusedLocationProviderClient;

import com.google.android.gms.location.LocationServices;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

import com.google.android.material.card.MaterialCardView;

import com.google.android.material.datepicker.CalendarConstraints;

import com.google.android.material.datepicker.DateValidatorPointForward;

import com.google.android.material.datepicker.MaterialDatePicker;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.auth.FirebaseAuth;

import com.google.firebase.auth.FirebaseUser;

import com.google.firebase.firestore.FirebaseFirestore;

import com.google.firebase.firestore.ListenerRegistration;

import com.google.firebase.firestore.Query;



import java.io.File;

import java.text.ParseException;

import java.text.SimpleDateFormat;

import java.util.ArrayList;

import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.pixelfox.agenda.utils.LocaleHelper;
import com.pixelfox.agenda.utils.DateUtils;
import com.pixelfox.agenda.utils.RecurringReminderHelper;
import com.pixelfox.agenda.utils.AvatarHelper;
import com.pixelfox.agenda.utils.SchedulePatternHelper;



public class HomeFragment extends Fragment implements TodayTasksAdapter.OnTaskInteractionListener, RecentNotesAdapter.OnNoteInteractionListener {



    private TextView tvGreeting, tvDayOfWeek, tvDateShort, tvPillCurrentClass, tvTasksSummary;

    private TextView tvStickyPillTitle, tvStickyPillSub;

    private ImageView ivProfile, ivSeasonIcon, ivSeasonIconShort;

    private RecyclerView rvTodayTasks, rvRecentNotes, rvSuggestions;

    private LinearLayout llEmptyTasks, llEmptyNotes, llDate, llDateShort;

    private MaterialCardView cvSuggestionsContainer;

    private TextView tvCurrentClassName, tvCurrentClassTime, tvNextClassName, tvNextClassTime, tvClassProgressLabel;
    private TextView tvCurrentClassTeacher, tvCurrentClassLocation, tvNextClassTeacher, tvNextClassLocation;
    private LinearProgressIndicator pbClassProgress;
    private MaterialButton btnDiscardTodayLand, btnDiscardTomorrowLand, btnPauseScheduleLand, btnFullScheduleLand, btnDiscardCurrentClass, btnDiscardNextLand;
    private ClassItem currentClassItem;
    private View clTasksHeader, clNotesHeader;

    private View clStickyTasks, clStickyNotes;

    private NestedScrollView nsvContent;



    private RecyclerView rvFullSchedulePreview;

    private ImageView ivScheduleExpandArrow;



    private SharedViewModel sharedViewModel;

    private FusedLocationProviderClient fusedLocationClient;

    private AlarmHelper alarmHelper;

    private ListenerRegistration realTimeSync;
    private long lastSyncUptime = 0;



    private final Map<String, ListenerRegistration> activeGroupListeners = new HashMap<>();

    private final List<ListenerRegistration> groupsListeners = new ArrayList<>();
    private boolean isBanned = false;



    private static final String PREFS_NAME = "AgendaPrefs";

    private static final String USERNAME_KEY = "username";

    private static final String PROFILE_IMAGE_URI_KEY = "profile_image_uri";

    private static final String PHOTO_URL_KEY = "photoUrl";
    private static final String LAST_TASKS_VIEW_KEY = "last_tasks_view";
    private static final String LAST_VIEWED_PREFIX = "last_viewed_group_";

    private static final String SCHEDULE_EXPANDED_KEY = "schedule_expanded_land";



    private SharedPreferences.OnSharedPreferenceChangeListener prefsListener;



    private ConnectivityManager connectivityManager;

    private ConnectivityManager.NetworkCallback networkCallback;

    private final Handler statusHandler = new Handler(Looper.getMainLooper());
    private final Handler dotsHandler = new Handler(Looper.getMainLooper());
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (isAdded() && currentClassItem != null && getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
                loadScheduleStatus();
                progressHandler.postDelayed(this, 60000);
            }
        }
    };
    private final Handler greetingHandler = new Handler(Looper.getMainLooper());

    private Runnable greetingRunnable;

    private boolean isShowingStatus = false;

    private int dotCount = 0;

    private final List<Reminder> todayEvents = new ArrayList<>();

    private int todayTaskCount = 0;
    private boolean hasExamToday = false;
    private long lastLoadTime = 0;
    private static final long LOAD_DEBOUNCE_MS = 400;
    private long lastCalendarCalcTime = 0;

    // Caché de datos para evitar parpadeos al navegar
    private List<Reminder> cachedTasks;
    private List<Note> cachedNotes;
    private List<ClassItem> cachedClassList;
    private TodayTasksAdapter tasksAdapter;
    private RecentNotesAdapter notesAdapter;
    private TodayTasksAdapter suggestionsAdapter;
    private ClassPreviewAdapter classPreviewAdapter;

    private MotionLayout motionLayout;
    private FirebaseAnalytics mFirebaseAnalytics;

    private final BroadcastReceiver restoreReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (StorageHelper.ACTION_DATA_RESTORED.equals(intent.getAction())) {
                loadData();
            } else if (StorageHelper.ACTION_NOTIFICATION_ADDED.equals(intent.getAction())) {
                checkUnreadNotifications();
            }
        }
    };

    private final BroadcastReceiver dateChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isAdded() && Intent.ACTION_DATE_CHANGED.equals(intent.getAction())) {
                requireActivity().runOnUiThread(() -> {
                    updateDateDisplay();
                    loadScheduleStatus();
                });
            }
        }
    };



    private final ActivityResultLauncher<Intent> detailLauncher = registerForActivityResult(

            new ActivityResultContracts.StartActivityForResult(),

            result -> {

                if (result.getResultCode() == RESULT_OK && result.getData() != null) {

                    String action = result.getData().getStringExtra(ReminderDetailActivity.RESULT_ACTION);

                    Reminder reminder = (Reminder) result.getData().getSerializableExtra(ReminderDetailActivity.EXTRA_REMINDER);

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
        mFirebaseAnalytics = FirebaseAnalytics.getInstance(requireContext());
        if (getContext() != null) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(StorageHelper.ACTION_DATA_RESTORED);
            filter.addAction(StorageHelper.ACTION_NOTIFICATION_ADDED);
            ContextCompat.registerReceiver(
                    requireContext(),
                    restoreReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
            );

            requireContext().registerReceiver(
                    dateChangeReceiver,
                    new IntentFilter(Intent.ACTION_DATE_CHANGED)
            );

            requireContext().registerReceiver(
                    dateChangeReceiver,
                    new IntentFilter(Intent.ACTION_DATE_CHANGED)
            );
        }
    }


    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        
        // Restaurar caché desde el ViewModel para evitar parpadeos
        if (sharedViewModel != null) {
            cachedTasks = sharedViewModel.getCachedTasks().getValue();
            cachedNotes = sharedViewModel.getCachedNotes().getValue();
            cachedClassList = sharedViewModel.getCachedClasses().getValue();
            
            // Si el ViewModel está vacío (Cold Start), intentar cargar solo si ya está en memoria
            if (cachedTasks == null) {
                cachedTasks = StorageHelper.getMemoryTasks();
                if (cachedTasks != null) sharedViewModel.setCachedTasks(cachedTasks);
            }
            if (cachedNotes == null) {
                cachedNotes = StorageHelper.getMemoryNotes();
                if (cachedNotes != null) sharedViewModel.setCachedNotes(cachedNotes);
            }
            if (cachedClassList == null) {
                cachedClassList = StorageHelper.getMemoryClasses();
                if (cachedClassList != null) sharedViewModel.setCachedClasses(cachedClassList);
            }
        }
        
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity());
        alarmHelper = new AlarmHelper(requireContext());

        initializeViews(view);
        setupConnectivity();

        setupListeners(view);
        setupScrollBehavior();
        setupMotionLayout();
        setupBottomSheet(view);

        // Aplicar datos de caché inmediatamente si existen para evitar pantalla vacía
        if (cachedTasks != null) {
            loadTodayTasks(cachedTasks);
            loadSuggestions(cachedTasks);
        }
        setGreeting(); // Cargar saludo inmediatamente con los datos disponibles
        if (cachedNotes != null) loadRecentNotes(cachedNotes);
        if (cachedClassList != null) loadScheduleStatus(cachedClassList);

        // Intentar carga inmediata si ya hay datos en memoria para eliminar el "parpadeo"
        // Llamamos a loadData SIN el view.post para que sea lo primero que ocurra.
        loadData();
        loadProfileImage();

        // Carga diferida de componentes pesados y sincronización en tiempo real
        view.post(() -> {
            if (!isAdded()) return;
            
            setupRealTimeSync();
            setupTourObserver();
        });
    }

    private void initializeViews(View view) {
        tvGreeting = view.findViewById(R.id.tvGreeting);
        tvDayOfWeek = view.findViewById(R.id.tvDayOfWeek);
        tvDateShort = view.findViewById(R.id.tvDateShort);
        tvPillCurrentClass = view.findViewById(R.id.tvPillCurrentClass);
        tvStickyPillTitle = view.findViewById(R.id.tvStickyPillTitle);
        tvStickyPillSub = view.findViewById(R.id.tvStickyPillSub);
        ivProfile = view.findViewById(R.id.ivProfile);
        ivSeasonIcon = view.findViewById(R.id.ivSeasonIcon);
        ivSeasonIconShort = view.findViewById(R.id.ivSeasonIconShort);
        rvTodayTasks = view.findViewById(R.id.rvTodayTasks);
        rvSuggestions = view.findViewById(R.id.rvSuggestions);
        rvRecentNotes = view.findViewById(R.id.rvRecentNotes);
        llEmptyTasks = view.findViewById(R.id.llEmptyTasks);
        llEmptyNotes = view.findViewById(R.id.llEmptyNotes);
        cvSuggestionsContainer = view.findViewById(R.id.cvSuggestionsContainer);
        tvTasksSummary = view.findViewById(R.id.tvTasksSummary);
        llDate = view.findViewById(R.id.llDate);
        llDateShort = view.findViewById(R.id.llDateShort);
        tvCurrentClassName = view.findViewById(R.id.tvCurrentClassName);
        tvCurrentClassTime = view.findViewById(R.id.tvCurrentClassTime);
        tvCurrentClassTeacher = view.findViewById(R.id.tvCurrentClassTeacher);
        tvCurrentClassLocation = view.findViewById(R.id.tvCurrentClassLocation);
        pbClassProgress = view.findViewById(R.id.pbClassProgress);
        tvClassProgressLabel = view.findViewById(R.id.tvClassProgressLabel);
        tvNextClassName = view.findViewById(R.id.tvNextClassName);
        tvNextClassTime = view.findViewById(R.id.tvNextClassTime);
        tvNextClassTeacher = view.findViewById(R.id.tvNextClassTeacher);
        tvNextClassLocation = view.findViewById(R.id.tvNextClassLocation);
        btnDiscardTodayLand = view.findViewById(R.id.btnDiscardTodayLand);
        btnDiscardTomorrowLand = view.findViewById(R.id.btnDiscardTomorrowLand);
        btnPauseScheduleLand = view.findViewById(R.id.btnPauseScheduleLand);
        btnFullScheduleLand = view.findViewById(R.id.btnFullScheduleLand);
        btnDiscardCurrentClass = view.findViewById(R.id.btnDiscardCurrentClass);
        btnDiscardNextLand = view.findViewById(R.id.btnDiscardNextLand);
        clTasksHeader = view.findViewById(R.id.clTasksHeader);
        clNotesHeader = view.findViewById(R.id.clNotesHeader);
        clStickyTasks = view.findViewById(R.id.clStickyTasks);
        clStickyNotes = view.findViewById(R.id.clStickyNotes);
        nsvContent = view.findViewById(R.id.nsvContent);

        if (rvTodayTasks != null) rvTodayTasks.setLayoutManager(new LinearLayoutManager(requireContext()));
        if (rvSuggestions != null) rvSuggestions.setLayoutManager(new LinearLayoutManager(requireContext()));
        if (rvRecentNotes != null) {
            int spans = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 3 : 2;
            StaggeredGridLayoutManager staggeredManager = new StaggeredGridLayoutManager(spans, StaggeredGridLayoutManager.VERTICAL);
            staggeredManager.setGapStrategy(StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS);
            rvRecentNotes.setLayoutManager(staggeredManager);
        }
    }

    private void setupListeners(View view) {
        MaterialCardView cvStickyPill = view.findViewById(R.id.cvStickyPill);
        if (cvStickyPill != null) cvStickyPill.setOnClickListener(v -> showExtendedScheduleDialog());

        View cvScheduleStatus = view.findViewById(R.id.cvScheduleBottomSheet);
        if (cvScheduleStatus != null) {
            cvScheduleStatus.setOnClickListener(v -> showExtendedScheduleDialog());
        }

        TextView tvScheduleTitle = view.findViewById(R.id.tvScheduleTitle);
        if (tvScheduleTitle != null) {
            tvScheduleTitle.setOnClickListener(v -> showExtendedScheduleDialog());
        }

        View cvCurrentClassCard = view.findViewById(R.id.cvCurrentClassCard);
        if (cvCurrentClassCard != null) {
            cvCurrentClassCard.setOnClickListener(v -> showExtendedScheduleDialog());
        }

        View cvNextClassCard = view.findViewById(R.id.cvNextClassCard);
        if (cvNextClassCard != null) {
            cvNextClassCard.setOnClickListener(v -> showExtendedScheduleDialog());
        }

        if (llDate != null) llDate.setOnClickListener(v -> navigateToNotifications());
        if (llDateShort != null) llDateShort.setOnClickListener(v -> navigateToNotifications());

        if (btnDiscardCurrentClass != null) btnDiscardCurrentClass.setOnClickListener(v -> {});
        if (btnDiscardTodayLand != null) btnDiscardTodayLand.setOnClickListener(v -> quickDiscard(0));
        if (btnDiscardTomorrowLand != null) btnDiscardTomorrowLand.setOnClickListener(v -> quickDiscard(1));
        if (btnPauseScheduleLand != null) btnPauseScheduleLand.setOnClickListener(v -> {
            if (StorageHelper.getPauseUntil(requireContext()) != null) {
                StorageHelper.savePauseUntil(requireContext(), null);
                loadScheduleStatus();
            } else {
                showPauseDatePickerInDialog(null, StorageHelper.loadClasses(requireContext()));
            }
        });
        if (btnFullScheduleLand != null) btnFullScheduleLand.setOnClickListener(v -> showExtendedScheduleDialog());

        ImageButton btnStickyTasksCreate = view.findViewById(R.id.btnStickyTasksCreate);
        ImageButton btnStickyNotesCreate = view.findViewById(R.id.btnStickyNotesCreate);
        if (btnStickyTasksCreate != null) btnStickyTasksCreate.setOnClickListener(v -> showReminderBottomSheet());
        if (btnStickyNotesCreate != null) btnStickyNotesCreate.setOnClickListener(v -> showNoteBottomSheet(null));

        // Navegación desde encabezados
        if (clTasksHeader != null) clTasksHeader.setOnClickListener(v -> navigateToTasks());
        if (clStickyTasks != null) clStickyTasks.setOnClickListener(v -> navigateToTasks());
        if (clNotesHeader != null) clNotesHeader.setOnClickListener(v -> navigateToNotes());
        if (clStickyNotes != null) clStickyNotes.setOnClickListener(v -> navigateToNotes());

        View clSuggestionsHeader = view.findViewById(R.id.clSuggestionsHeader);
        ImageView ivSuggestionsExpand = view.findViewById(R.id.ivSuggestionsExpand);
        if (clSuggestionsHeader != null && rvSuggestions != null && ivSuggestionsExpand != null) {
            clSuggestionsHeader.setOnClickListener(v -> {
                boolean isExpanded = rvSuggestions.getVisibility() == View.VISIBLE;
                rvSuggestions.setVisibility(isExpanded ? View.GONE : View.VISIBLE);
                ivSuggestionsExpand.animate().rotation(isExpanded ? 0 : 90).setDuration(200).start();
            });
        }

        View btnAddReminder = view.findViewById(R.id.btnCreateReminder);
        if (btnAddReminder != null) btnAddReminder.setOnClickListener(v -> {
            mFirebaseAnalytics.logEvent("click_create_reminder_home", null);
            showReminderBottomSheet();
        });

        View btnAddNote = view.findViewById(R.id.btnCreateNote);
        if (btnAddNote != null) btnAddNote.setOnClickListener(v -> {
            mFirebaseAnalytics.logEvent("click_create_note_home", null);
            showNoteBottomSheet(null);
        });

        if (ivProfile != null) {
            ivProfile.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), SettingsActivity.class);
                startActivity(intent);
                requireActivity().overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
            });
        }
    }

    private void setupScrollBehavior() {
        if (nsvContent != null && clTasksHeader != null && clNotesHeader != null) {
            nsvContent.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                int tasksHeaderTop = clTasksHeader.getTop();
                int notesHeaderTop = clNotesHeader.getTop();
                int stickyHeight = clStickyTasks != null ? clStickyTasks.getHeight() : 0;

                if (clStickyTasks != null) {
                    if (scrollY >= tasksHeaderTop) {
                        if (scrollY + stickyHeight >= notesHeaderTop) {
                            clStickyTasks.setTranslationY(notesHeaderTop - (scrollY + stickyHeight));
                        } else {
                            clStickyTasks.setTranslationY(0);
                        }
                        clStickyTasks.setVisibility(View.VISIBLE);
                    } else {
                        clStickyTasks.setVisibility(View.GONE);
                    }
                }

                if (clStickyNotes != null) {
                    if (scrollY >= notesHeaderTop) {
                        clStickyNotes.setVisibility(View.VISIBLE);
                    } else {
                        clStickyNotes.setVisibility(View.GONE);
                    }
                }
            });
        }
    }

    private void setupMotionLayout() {
        View view = getView();
        if (view == null) return;
        View mlView = view.findViewById(R.id.motionLayout);
        if (mlView instanceof MotionLayout) {
            motionLayout = (MotionLayout) mlView;
            motionLayout.setProgress(sharedViewModel.getHomeMotionProgress());
            motionLayout.setTransitionListener(new MotionLayout.TransitionListener() {
                @Override public void onTransitionStarted(MotionLayout motionLayout, int startId, int endId) {}
                @Override public void onTransitionChange(MotionLayout motionLayout, int startId, int endId, float progress) {}
                @Override public void onTransitionTrigger(MotionLayout motionLayout, int triggerId, boolean positive, float progress) {}
                @Override
                public void onTransitionCompleted(MotionLayout motionLayout, int currentId) {
                    if (currentId == motionLayout.getEndState() && nsvContent != null) {
                        nsvContent.stopNestedScroll();
                        nsvContent.smoothScrollBy(0, 0);
                    }
                }
            });
        }
    }

    private void setupBottomSheet(View view) {
        View cvScheduleBottomSheet = view.findViewById(R.id.cvScheduleBottomSheet);
        if (cvScheduleBottomSheet == null) return;
        try {
            BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(cvScheduleBottomSheet);
            if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
                behavior.setPeekHeight(Integer.MAX_VALUE);
                behavior.setHideable(false);
                behavior.setDraggable(false);
                cvScheduleBottomSheet.setOnClickListener(null);
                cvScheduleBottomSheet.setClickable(false);
                rvFullSchedulePreview = view.findViewById(R.id.rvFullSchedulePreview);
                if (rvFullSchedulePreview != null) rvFullSchedulePreview.setLayoutManager(new LinearLayoutManager(requireContext()));
            } else {
                rvFullSchedulePreview = view.findViewById(R.id.rvFullSchedulePreview);
                ivScheduleExpandArrow = view.findViewById(R.id.ivScheduleExpandArrow);
                if (rvFullSchedulePreview != null) rvFullSchedulePreview.setLayoutManager(new LinearLayoutManager(requireContext()));

                SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                boolean isExpanded = prefs.getBoolean(SCHEDULE_EXPANDED_KEY, false);
                behavior.setState(isExpanded ? BottomSheetBehavior.STATE_EXPANDED : BottomSheetBehavior.STATE_COLLAPSED);
                if (ivScheduleExpandArrow != null) ivScheduleExpandArrow.setRotation(isExpanded ? 90 : -90);

                behavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
                    @Override
                    public void onStateChanged(@NonNull View bottomSheet, int newState) {
                        if (ivScheduleExpandArrow != null) {
                            if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                                ivScheduleExpandArrow.animate().rotation(90).setDuration(300).start();
                                saveScheduleState(true);
                            } else if (newState == BottomSheetBehavior.STATE_COLLAPSED) {
                                ivScheduleExpandArrow.animate().rotation(-90).setDuration(300).start();
                                saveScheduleState(false);
                            }
                        }
                    }
                    @Override public void onSlide(@NonNull View bottomSheet, float slideOffset) {}
                });
            }
        } catch (Exception e) {
            rvFullSchedulePreview = view.findViewById(R.id.rvFullSchedulePreview);
            if (rvFullSchedulePreview != null) rvFullSchedulePreview.setLayoutManager(new LinearLayoutManager(requireContext()));
        }
    }

    private void setupConnectivity() {
        if (!isAdded()) return;
        if (connectivityManager == null) {
            connectivityManager = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        }
        boolean netAvailable = isNetworkAvailable();
        if (netAvailable) {
            SyncManager.setOfflineMode(false);
            isShowingStatus = false;
        }
        boolean currentNet = netAvailable && !SyncManager.isOfflineModeActive();
        sharedViewModel.setLastNetworkAvailable(currentNet);
        if (!currentNet) {
            isShowingStatus = true;
            if (tvDayOfWeek != null) tvDayOfWeek.setText(R.string.status_offline);
            if (tvDateShort != null) tvDateShort.setText(R.string.status_offline);
            if (ivSeasonIcon != null) {
                ivSeasonIcon.setImageResource(R.drawable.ic_offline);
                ivSeasonIcon.setVisibility(View.VISIBLE);
                if (tvDayOfWeek != null) ivSeasonIcon.setColorFilter(tvDayOfWeek.getCurrentTextColor());
            }
            if (ivSeasonIconShort != null) {
                ivSeasonIconShort.setImageResource(R.drawable.ic_offline);
                ivSeasonIconShort.setVisibility(View.VISIBLE);
                if (tvDayOfWeek != null) ivSeasonIconShort.setColorFilter(tvDayOfWeek.getCurrentTextColor());
            }
        }
        setupPrefsListener();
        setupNetworkListener();
    }

    private void setupRealTimeSync() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            if (sharedViewModel != null && !sharedViewModel.isInitialSyncShown() && isNetworkAvailable()) {
                lastSyncUptime = System.currentTimeMillis();
                showStatusMessage(getString(R.string.status_syncing), R.drawable.ic_update, 0);
                sharedViewModel.setInitialSyncShown(true);
            }
            final boolean[] isFirstSnapshot = {true};
            realTimeSync = StorageHelper.startRealTimeSync(requireContext(), () -> {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        if (isFirstSnapshot[0]) {
                            isFirstSnapshot[0] = false;
                            loadData(true);
                            return;
                        }
                        if (isVisible()) {
                            // "Sincronizando" lo dejamos como un toast visual rápido, pero la
                            // verdadera confirmación vendrá después del loadData() -> applyData().
                            lastSyncUptime = System.currentTimeMillis();
                            showStatusMessage(getString(R.string.status_syncing), R.drawable.ic_update, 0);
                        }
                        loadData(true);
                    });
                }
            });
            setupGroupsSyncListener(user.getUid());
            checkBannedStatus(user.getUid());
        }
    }

    private void setupTourObserver() {
        if (sharedViewModel != null) {
            sharedViewModel.getMainTourFinished().observe(getViewLifecycleOwner(), finished -> {
                if (finished != null) {
                    if (finished) checkAndShowTour();
                    else isTourShowing = false;
                }
            });
        }
    }

    private boolean isTourShowing = false;
    private Runnable tourRunnable;
    private final Handler tourHandler = new Handler(Looper.getMainLooper());

    private void checkAndShowTour() {
        if (!isAdded() || isTourShowing) return;

        // Bloquear si ya hay un tour activo de otra pestaña
        if (sharedViewModel != null && Boolean.TRUE.equals(sharedViewModel.getIsAnyTourActive().getValue())) {
            return;
        }

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean("tour_shown", false) && !prefs.getBoolean("tour_home_shown", false)) {
            isTourShowing = true;
            showHomeTour();
        }
    }

    private void showHomeTour() {
        if (!isAdded() || getView() == null) {
            isTourShowing = false;
            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
            return;
        }

        View root = getView();
        // Bloqueamos el foco de los hijos para evitar que los RecyclerViews desplacen el scroll al cargar
        final NestedScrollView nsv = root.findViewById(R.id.nsvContent);
        if (nsv != null) {
            nsv.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            nsv.scrollTo(0, 0);
        }

        // Aseguramos que el MotionLayout esté en su estado inicial (cabecera expandida)
        if (root instanceof MotionLayout) {
            ((MotionLayout) root).setProgress(0);
        }

        tourRunnable = () -> {
            if (!isAdded()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(true);

            // Forzamos el foco a la foto de perfil para asegurar que estamos arriba
            if (ivProfile != null) {
                ivProfile.setFocusableInTouchMode(true);
                ivProfile.requestFocus();
            }
            
            List<TapTarget> targets = new ArrayList<>();
            boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;

            if (!isLandscape) {
                View profileView = ivProfile;
                if (profileView != null) {targets.add(TapTarget.forView(profileView, getString(R.string.tour_profile_title_home), getString(R.string.tap_photo_desc))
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
            }

            View scheduleTarget = isLandscape ? getView().findViewById(R.id.tvScheduleTitle) : getView().findViewById(R.id.cvScheduleBottomSheet);
            
            if (scheduleTarget != null) {
                targets.add(TapTarget.forView(scheduleTarget, getString(R.string.tour_schedule_today_title), getString(R.string.tour_schedule_today_desc))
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
                        .targetRadius(isLandscape ? 60 : 55)
                        .outerCircleAlpha(0.96f));
            }

            if (targets.isEmpty()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            // Iniciamos la secuencia usando la Actividad para que se dibuje en el nivel más alto posible
            new TapTargetSequence(requireActivity())
                    .targets(targets)
                    .listener(new TapTargetSequence.Listener() {
                        @Override
                        public void onSequenceFinish() {
                            if (isAdded()) {
                                requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                        .edit().putBoolean("tour_home_shown", true).apply();
                                StorageHelper.updateTourStatusInCloud(StorageHelper.TOUR_HOME_SHOWN_KEY, true);
                                
                                // Devolvemos la capacidad de foco a los elementos hijos
                                View root = getView();
                                if (root != null) {
                                    NestedScrollView nsv = root.findViewById(R.id.nsvContent);
                                    if (nsv != null) {
                                        nsv.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                                    }
                                }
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
        tourHandler.postDelayed(tourRunnable, 1200);
    }



    private void checkBannedStatus(String userId) {
        FirebaseFirestore.getInstance().collection("users").document(userId)
                .addSnapshotListener((doc, e) -> {
                    if (e != null || doc == null || !doc.exists()) return;
                    Boolean banned = doc.getBoolean("isBanned");
                    this.isBanned = banned != null && banned;
                });
    }

    private void setupGroupsSyncListener(String userId) {

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        ListenerRegistration mainRegistration = db.collection("groups")

                .whereArrayContains("memberIds", userId)

                .addSnapshotListener((snapshots, e) -> {

                    if (e != null || snapshots == null) return;

                    for (DocumentChange dc : snapshots.getDocumentChanges()) {
                        Group group = dc.getDocument().toObject(Group.class);
                        group.setId(dc.getDocument().getId());
                        if (dc.getType() == DocumentChange.Type.ADDED ||
                                dc.getType() == DocumentChange.Type.MODIFIED) {
                            
                            // Asegurar que estamos suscritos al tema del grupo para FCM
                            FirebaseMessaging.getInstance()
                                    .subscribeToTopic("group_" + group.getId());

                            listenToGroupPosts(group);
                        } else if (dc.getType() == DocumentChange.Type.REMOVED) {
                            ListenerRegistration reg = activeGroupListeners.remove(group.getId());
                            if (reg != null) reg.remove();
                        }
                    }

                });

        groupsListeners.add(mainRegistration);

    }



    private void listenToGroupPosts(Group group) {
        if (activeGroupListeners.containsKey(group.getId())) return;

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String myUid = user.getUid();

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        // 1. Intentar obtener de la subcolección nueva
        db.collection("users").document(myUid).collection("lastViewed").document(group.getId()).get()
            .addOnSuccessListener(doc -> {
                if (!isAdded()) return;
                long cloudTs = 0;
                if (doc.exists()) {
                    Long val = doc.getLong("timestamp");
                    if (val != null) cloudTs = val;
                }
                
                if (cloudTs == 0) {
                    // Fallback al campo antiguo (sin usar .contains que falla con puntos)
                    db.collection("users").document(myUid).get().addOnSuccessListener(userDoc -> {
                        long legacyTs = 0;
                        if (userDoc.exists()) {
                            Object nested = userDoc.get("lastViewed");
                            if (nested instanceof Map) {
                                Map<String, Object> lvMap = (Map<String, Object>) nested;
                                Object val = lvMap.get(group.getId());
                                if (val instanceof Number) legacyTs = ((Number) val).longValue();
                            }
                        }
                        startGroupListener(group, legacyTs, myUid);
                    }).addOnFailureListener(e -> startGroupListener(group, 0, myUid));
                } else {
                    startGroupListener(group, cloudTs, myUid);
                }
            })
            .addOnFailureListener(e -> {
                if (isAdded()) startGroupListener(group, 0, myUid);
            });
    }

    private void startGroupListener(Group group, long cloudTs, String myUid) {
        if (!isAdded()) return;

        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long localTs = prefs.getLong(LAST_VIEWED_PREFIX + group.getId(), 0);

        // Si es un usuario nuevo o sin registro, recuperamos mensajes de los últimos 7 días.
        long finalTs = Math.max(cloudTs, localTs);
        if (finalTs == 0) {
            finalTs = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000); 
        }

        Log.d("HomeFragment", "Listening for [" + group.getName() + "] since TS: " + finalTs);

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        final boolean[] isInitialSnapshot = {true};

        ListenerRegistration reg = db.collection("groups").document(group.getId()).collection("posts")
                .whereGreaterThan("timestamp", finalTs)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null || !isAdded()) return;
                    if (snapshots.getMetadata().hasPendingWrites()) return;

                    List<AppNotification> newNotifs = new ArrayList<>();

                    for (DocumentChange dc : snapshots.getDocumentChanges()) {
                        if (dc.getType() == DocumentChange.Type.ADDED) {
                            GroupPost post = dc.getDocument().toObject(GroupPost.class);
                            if (post == null) continue;
                            post.setId(dc.getDocument().getId());

                            // Filtrar posts propios
                            if (post.getAuthorId() != null && !post.getAuthorId().equals(myUid) && 
                                !StorageHelper.isPostLocallySent(post.getId()) && !isBanned) {

                                String title;
                                String body;
                                
                                // Identificar tipo con más precisión
                                if (post.getType() == GroupPost.Type.TASK) {
                                    title = getString(R.string.notif_new_task_group, group.getName());
                                    body = getString(R.string.notif_task_body, post.getAuthorName(), (post.getTitle() != null ? post.getTitle() : getString(R.string.reminder_text)));
                                } else if (post.getType() == GroupPost.Type.NOTE) {
                                    title = getString(R.string.notif_shared_note_group, group.getName());
                                    body = getString(R.string.notif_shared_note_body, post.getAuthorName());
                                } else if (post.getType() == GroupPost.Type.POLL) {
                                    title = getString(R.string.notif_new_poll_group, group.getName());
                                    body = getString(R.string.notif_new_poll_body, post.getAuthorName());
                                } else {
                                    title = getString(R.string.notif_new_post_group, group.getName());
                                    body = getString(R.string.notif_new_post_body, post.getAuthorName());
                                }

                                // Popup solo si llega en tiempo real (app abierta)
                                if (!isInitialSnapshot[0] && isVisible()) {
                                    showStatusMessage(title, R.drawable.ic_bell, 3000);
                                }

                                // Añadir al panel siempre
                                AppNotification n = new AppNotification(title, body, AppNotification.Type.GROUP_POST);
                                n.setId(post.getId()); 
                                n.setExtraData(group.getId());
                                n.setTimestamp(post.getTimestamp()); 
                                newNotifs.add(n);
                            }
                        }
                    }

                    if (!newNotifs.isEmpty()) {
                        StorageHelper.addNotifications(getContext(), newNotifs);
                    }
                    isInitialSnapshot[0] = false;
                });

        activeGroupListeners.put(group.getId(), reg);
    }



    private void saveScheduleState(boolean isExpanded) {

        if (!isAdded()) return;

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        prefs.edit().putBoolean(SCHEDULE_EXPANDED_KEY, isExpanded).apply();

    }



    private void setupPrefsListener() {

        SharedPreferences sharedPreferences = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        prefsListener = (prefs, key) -> {

            if (isAdded() && (USERNAME_KEY.equals(key) || PROFILE_IMAGE_URI_KEY.equals(key) || PHOTO_URL_KEY.equals(key))) {

                requireActivity().runOnUiThread(() -> {

                    if (USERNAME_KEY.equals(key)) sharedViewModel.setCurrentGreeting(null); // Forzar regeneración si cambia el nombre

                    setGreeting();

                    loadProfileImage();

                });

            }

        };

        sharedPreferences.registerOnSharedPreferenceChangeListener(prefsListener);

    }



    private void setupNetworkListener() {

        connectivityManager = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);

        networkCallback = new ConnectivityManager.NetworkCallback() {

            @Override
            public void onAvailable(@NonNull Network network) {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        statusHandler.removeCallbacksAndMessages("network_check");
                        SyncManager.setOfflineMode(false);
                        if (sharedViewModel.getLastNetworkAvailable() != null && !sharedViewModel.getLastNetworkAvailable()) {
                            if (isVisible()) {
                                showStatusMessage(getString(R.string.status_connected), R.drawable.ic_online, 2000);
                            }
                        }
                        sharedViewModel.setLastNetworkAvailable(true);
                        updateSeasonIcon(true);
                    });
                }
            }



            @Override

            public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities capabilities) {

                if (isAdded()) {

                    requireActivity().runOnUiThread(() -> updateSeasonIcon(true));

                }

            }



            @Override

            public void onLost(@NonNull Network network) {

                if (isAdded()) {

                    statusHandler.postAtTime(() -> {

                        if (isAdded() && !isNetworkAvailable()) {

                            requireActivity().runOnUiThread(() -> {

                                if (sharedViewModel.getLastNetworkAvailable() != null && sharedViewModel.getLastNetworkAvailable()) {

                                    if (isVisible()) showStatusMessage(getString(R.string.status_offline), R.drawable.ic_offline, 0);

                                }

                                sharedViewModel.setLastNetworkAvailable(false);

                                updateSeasonIcon(true);

                            });

                        }

                    }, "network_check", SystemClock.uptimeMillis() + 1500);

                }

            }

        };



        NetworkRequest networkRequest = new NetworkRequest.Builder()

                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

                .build();

        connectivityManager.registerNetworkCallback(networkRequest, networkCallback);

    }



    @SuppressWarnings("deprecation")
    private boolean isNetworkAvailable() {
        if (!isAdded()) return false;
        if (connectivityManager == null) {
            Context ctx = getContext();
            if (ctx == null) return false;
            connectivityManager = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        }
        if (connectivityManager == null) return false;
        try {
            Network activeNetwork = connectivityManager.getActiveNetwork();
            if (activeNetwork != null) {
                NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
                if (capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    return true;
                }
            }
            NetworkInfo activeNetworkInfo = connectivityManager.getActiveNetworkInfo();
            return activeNetworkInfo != null && activeNetworkInfo.isConnected();
        } catch (Exception e) {
            return false;
        }
    }



    private void showStatusMessage(String message, int iconRes, int durationMs) {

        if (!isAdded() || tvDayOfWeek == null || !isVisible()) return;

        if (message.equals(tvDayOfWeek.getText().toString())) {
            isShowingStatus = true;
            tvDayOfWeek.setAlpha(1.0f);
            if (tvDateShort != null) {
                tvDateShort.setText(message);
                tvDateShort.setAlpha(1.0f);
            }
            if (iconRes != 0) {
                if (ivSeasonIcon != null) {
                    ivSeasonIcon.setImageResource(iconRes);
                    if (tvDayOfWeek != null) ivSeasonIcon.setColorFilter(tvDayOfWeek.getCurrentTextColor());
                    ivSeasonIcon.setVisibility(View.VISIBLE);
                    ivSeasonIcon.setAlpha(1.0f);
                }
                if (ivSeasonIconShort != null) {
                    ivSeasonIconShort.setImageResource(iconRes);
                    if (tvDayOfWeek != null) ivSeasonIconShort.setColorFilter(tvDayOfWeek.getCurrentTextColor());
                    ivSeasonIconShort.setVisibility(View.VISIBLE);
                    ivSeasonIconShort.setAlpha(1.0f);
                }
            }
            return;
        }

        isShowingStatus = true;

        statusHandler.removeCallbacksAndMessages(null);

        dotsHandler.removeCallbacksAndMessages(null);



        if (ivSeasonIcon != null) { ivSeasonIcon.animate().cancel(); ivSeasonIcon.setAlpha(1.0f); }

        if (ivSeasonIconShort != null) { ivSeasonIconShort.animate().cancel(); ivSeasonIconShort.setAlpha(1.0f); }

        tvDayOfWeek.animate().cancel();

        tvDayOfWeek.setAlpha(1.0f);

        if (tvDateShort != null) { tvDateShort.animate().cancel(); tvDateShort.setAlpha(1.0f); }



        if (ivSeasonIcon != null) ivSeasonIcon.animate().alpha(0f).setDuration(250).start();

        if (ivSeasonIconShort != null) ivSeasonIconShort.animate().alpha(0f).setDuration(250).start();

        if (tvDateShort != null) tvDateShort.animate().alpha(0f).setDuration(250).start();



        tvDayOfWeek.animate().alpha(0f).setDuration(250).withEndAction(() -> {

            if (!isAdded() || tvDayOfWeek == null) return;



            tvDayOfWeek.setText(message);

            if (tvDateShort != null) tvDateShort.setText(message);



            if (iconRes != 0) {

                if (ivSeasonIcon != null) {

                    ivSeasonIcon.setImageResource(iconRes);

                    ivSeasonIcon.setColorFilter(tvDayOfWeek.getCurrentTextColor());

                    ivSeasonIcon.setVisibility(View.VISIBLE);

                    ivSeasonIcon.setAlpha(0f);

                    ivSeasonIcon.animate().alpha(1f).setDuration(250).start();

                }

                if (ivSeasonIconShort != null) {

                    ivSeasonIconShort.setImageResource(iconRes);

                    ivSeasonIconShort.setColorFilter(tvDayOfWeek.getCurrentTextColor());

                    ivSeasonIconShort.setVisibility(View.VISIBLE);

                    ivSeasonIconShort.setAlpha(0f);

                    ivSeasonIconShort.animate().alpha(1f).setDuration(250).start();

                }



                if (iconRes == R.drawable.ic_update) {

                    startRotationAnimation();

                } else {

                    if (ivSeasonIcon != null) ivSeasonIcon.setRotation(0);

                    if (ivSeasonIconShort != null) ivSeasonIconShort.setRotation(0);

                }

            } else {

                if (ivSeasonIcon != null) ivSeasonIcon.setVisibility(View.GONE);

                if (ivSeasonIconShort != null) ivSeasonIconShort.setVisibility(View.GONE);

            }



            if (message.contains("...")) {

                int index = message.indexOf("...");

                startDotsAnimation(message.substring(0, index));

            }



            tvDayOfWeek.animate().alpha(1f).setDuration(250).start();

            if (tvDateShort != null) tvDateShort.animate().alpha(1f).setDuration(250).start();



            if (durationMs > 0) {

                statusHandler.postDelayed(() -> {

                    if (isAdded() && tvDayOfWeek != null) {

                        dotsHandler.removeCallbacksAndMessages(null);

                        if (ivSeasonIcon != null) ivSeasonIcon.animate().cancel();

                        if (ivSeasonIconShort != null) ivSeasonIconShort.animate().cancel();



                        if (tvDateShort != null) tvDateShort.animate().alpha(0f).setDuration(250).start();

                        if (ivSeasonIcon != null) ivSeasonIcon.animate().alpha(0f).setDuration(250).start();

                        if (ivSeasonIconShort != null) ivSeasonIconShort.animate().alpha(0f).setDuration(250).start();



                        tvDayOfWeek.animate().alpha(0f).setDuration(250).withEndAction(() -> {

                            if (!isAdded() || tvDayOfWeek == null) return;



                            isShowingStatus = false;
                            updateDateDisplay();
                            loadScheduleStatus();
                            updateSeasonIcon(true);

                            if (hasUnreadUpdateNotification()) {
                                showStatusMessage(getString(R.string.update_available_title), R.drawable.ic_update, 0);
                                return;
                            }

                            if (ivSeasonIcon != null) {

                                ivSeasonIcon.setVisibility(View.VISIBLE);

                                ivSeasonIcon.setAlpha(0f);

                                ivSeasonIcon.animate().alpha(1f).setDuration(250).start();

                            }

                            if (ivSeasonIconShort != null) {

                                ivSeasonIconShort.setVisibility(View.VISIBLE);

                                ivSeasonIconShort.setAlpha(0f);

                                ivSeasonIconShort.animate().alpha(1f).setDuration(250).start();

                            }



                            tvDayOfWeek.animate().alpha(1f).setDuration(250).start();

                            if (tvDateShort != null) tvDateShort.animate().alpha(1f).setDuration(250).start();

                        }).start();

                    }

                }, durationMs);

            }

        }).start();

    }



    private void startRotationAnimation() {

        if (!isShowingStatus) return;

        if (ivSeasonIcon != null) {

            ivSeasonIcon.animate()

                    .rotationBy(360)

                    .setDuration(1000)

                    .setInterpolator(new LinearInterpolator())

                    .withEndAction(null)

                    .start();

        }

        if (ivSeasonIconShort != null) {

            ivSeasonIconShort.animate()

                    .rotationBy(360)

                    .setDuration(1000)

                    .setInterpolator(new LinearInterpolator())

                    .withEndAction(this::startRotationAnimation)

                    .start();

        } else if (ivSeasonIcon != null) {

            ivSeasonIcon.animate().withEndAction(this::startRotationAnimation);

        }

    }



    private void startDotsAnimation(String baseText) {

        Runnable dotsRunnable = new Runnable() {

            @Override

            public void run() {

                if (!isAdded() || !isShowingStatus || tvDayOfWeek == null) return;

                dotCount = (dotCount + 1) % 4;

                StringBuilder dots = new StringBuilder();

                for (int i = 0; i < dotCount; i++) dots.append(".");

                String fullText = baseText + dots;

                tvDayOfWeek.setText(fullText);

                if (tvDateShort != null) tvDateShort.setText(fullText);

                dotsHandler.postDelayed(this, 500);

            }

        };

        dotCount = 0;

        dotsHandler.post(dotsRunnable);

    }



    private void updateDateDisplay() {
        if (!isAdded() || tvDayOfWeek == null || isShowingStatus || !isNetworkAvailable() || SyncManager.isOfflineModeActive() || hasUnreadUpdateNotification()) return;

        Date now = new Date();
        Locale appLocale = LocaleHelper.getAppLocale(requireContext());

        if (!todayEvents.isEmpty()) {
            // Formato especial cuando hay evento hoy: "sep 7 • Nombre del evento"
            SimpleDateFormat sdfEventDate = new SimpleDateFormat("MMM d", appLocale);
            String dateStr = sdfEventDate.format(now).replace(".", "");

            String eventSuffix;
            if (todayEvents.size() == 1) {
                eventSuffix = truncateSubjectName(todayEvents.get(0).getTitle(), 20);
            } else {
                eventSuffix = getResources().getQuantityString(R.plurals.events_count, todayEvents.size(), todayEvents.size());
            }

            String eventText = dateStr + " • " + eventSuffix;

            setTextIfDifferent(tvDayOfWeek, eventText);
            if (tvDateShort != null) {
                setTextIfDifferent(tvDateShort, eventText);
            }
        } else {
            // Formato normal de fecha cuando no hay eventos hoy
            SimpleDateFormat sdfFull = new SimpleDateFormat(getString(R.string.date_format_full), appLocale);
            String formattedDateFull = sdfFull.format(now);
            if (!formattedDateFull.isEmpty()) {
                formattedDateFull = formattedDateFull.substring(0, 1).toUpperCase(appLocale) + formattedDateFull.substring(1);
            }

            setTextIfDifferent(tvDayOfWeek, formattedDateFull);
            if (tvDateShort != null) {
                SimpleDateFormat sdfShort = new SimpleDateFormat(getString(R.string.date_format_short), appLocale);
                setTextIfDifferent(tvDateShort, sdfShort.format(now));
            }
        }
    }



    @Override

    public void onDestroy() {

        super.onDestroy();

        if (getContext() != null) {

            try {

                getContext().unregisterReceiver(restoreReceiver);

            } catch (Exception ignored) {}

            try {
                getContext().unregisterReceiver(dateChangeReceiver);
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
        if (prefsListener != null) {
            requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .unregisterOnSharedPreferenceChangeListener(prefsListener);
        }
        if (realTimeSync != null) {
            realTimeSync.remove();
        }
        for (ListenerRegistration lr : groupsListeners) {
            lr.remove();
        }
        groupsListeners.clear();
        for (ListenerRegistration lr : activeGroupListeners.values()) {
            lr.remove();
        }
        activeGroupListeners.clear();
        if (connectivityManager != null && networkCallback != null) {
            connectivityManager.unregisterNetworkCallback(networkCallback);
        }
        statusHandler.removeCallbacksAndMessages(null);
        dotsHandler.removeCallbacksAndMessages(null);
        stopGreetingUpdates();
        isShowingStatus = false;

        // Limpiar referencias a vistas y adaptadores para evitar fugas y errores al recrear la vista
        tasksAdapter = null;
        notesAdapter = null;
        suggestionsAdapter = null;
        classPreviewAdapter = null;
        rvTodayTasks = null;
        rvRecentNotes = null;
        rvSuggestions = null;
        rvFullSchedulePreview = null;
        nsvContent = null;
        motionLayout = null;
        tvGreeting = null;
        tvDayOfWeek = null;
        tvDateShort = null;
        tvPillCurrentClass = null;
        tvStickyPillTitle = null;
        tvStickyPillSub = null;
        ivProfile = null;
        ivSeasonIcon = null;
        ivSeasonIconShort = null;
        llEmptyTasks = null;
        llEmptyNotes = null;
        llDate = null;
        llDateShort = null;
        cvSuggestionsContainer = null;
        tvCurrentClassName = null;
        tvCurrentClassTime = null;
        tvNextClassName = null;
        tvNextClassTime = null;
        tvClassProgressLabel = null;
        btnDiscardNextLand = null;
        lastLoadTime = 0; // Resetear el debounce al destruir la vista para que cargue al volver
    }



    @Override
    public void onResume() {
        super.onResume();
        isShowingStatus = false;
        updateDateDisplay();
        checkUnreadNotifications();
        loadProfileImage();

        loadData();

        startGreetingUpdates();

        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            progressHandler.removeCallbacks(progressRunnable);
            progressHandler.postDelayed(progressRunnable, 60000);
        }



        if (!isNetworkAvailable() || SyncManager.isOfflineModeActive()) {
            isShowingStatus = true;
            if (tvDayOfWeek != null) {
                tvDayOfWeek.setText(R.string.status_offline_label);
                tvDayOfWeek.setAlpha(1.0f);
            }
            if (tvDateShort != null) {
                tvDateShort.setText(R.string.status_offline_label);
                tvDateShort.setAlpha(1.0f);
            }
            if (ivSeasonIcon != null) {
                ivSeasonIcon.setImageResource(R.drawable.ic_offline);
                ivSeasonIcon.setVisibility(View.VISIBLE);
                ivSeasonIcon.setAlpha(1.0f);
                if (tvDayOfWeek != null) ivSeasonIcon.setColorFilter(tvDayOfWeek.getCurrentTextColor());
            }
            if (ivSeasonIconShort != null) {
                ivSeasonIconShort.setImageResource(R.drawable.ic_offline);
                ivSeasonIconShort.setVisibility(View.VISIBLE);
                ivSeasonIconShort.setAlpha(1.0f);
                if (tvDayOfWeek != null) ivSeasonIconShort.setColorFilter(tvDayOfWeek.getCurrentTextColor());
            }
        } else {
            if (isShowingStatus && (getString(R.string.status_offline_label).equals(tvDayOfWeek.getText().toString()) || getString(R.string.update_available_title).equals(tvDayOfWeek.getText().toString()))) {
                isShowingStatus = false;
            }
            updateDateDisplay();
            updateSeasonIcon(true); // Asegurar que el icono sea el correcto al volver
            if (hasUnreadUpdateNotification() && !isShowingStatus) {
                showStatusMessage(getString(R.string.update_available_title), R.drawable.ic_update, 0);
            }
        }
    }



    @Override

    public void onPause() {

        super.onPause();

        if (motionLayout != null) {

            sharedViewModel.setHomeMotionProgress(motionLayout.getProgress());

        }

        stopGreetingUpdates();
        progressHandler.removeCallbacks(progressRunnable);

    }



    private void startGreetingUpdates() {

        if (greetingRunnable == null) {

            greetingRunnable = new Runnable() {

                @Override

                public void run() {

                    setGreeting();

                    greetingHandler.postDelayed(this, 30 * 60 * 1000);

                }

            };

        }

        greetingHandler.removeCallbacks(greetingRunnable);

        greetingHandler.postDelayed(greetingRunnable, 30 * 60 * 1000);

    }



    private void stopGreetingUpdates() {

        if (greetingRunnable != null) {

            greetingHandler.removeCallbacks(greetingRunnable);

        }

    }



    private void setGreeting() {
        if (!isAdded()) return;

        Calendar cal = Calendar.getInstance();
        int dayOfYear = cal.get(Calendar.DAY_OF_YEAR);
        String currentGreeting = sharedViewModel.getCurrentGreeting();
        String currentLocale = getResources().getConfiguration().getLocales().get(0).toLanguageTag();

        if (currentGreeting == null || sharedViewModel.getGreetingDay() != dayOfYear || 
            !currentLocale.equals(sharedViewModel.getLastLocaleTag())) {

            SharedPreferences sharedPreferences = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String fullName = sharedPreferences.getString(USERNAME_KEY, getString(R.string.default_username));
            String firstName = (fullName.contains(" ")) ? fullName.split(" ")[0] : fullName;
            if (firstName == null || firstName.isEmpty()) firstName = getString(R.string.default_username);

            currentGreeting = GreetingManager.getRandomGreeting(requireContext(), firstName, todayTaskCount, hasExamToday);
            sharedViewModel.setCurrentGreeting(currentGreeting);
            sharedViewModel.setGreetingDay(dayOfYear);
            sharedViewModel.setLastLocaleTag(currentLocale);
        }

        final String finalGreeting = currentGreeting;
        String currentText = tvGreeting.getText().toString();

        // No animar si es la primera vez que se pone el texto o si el texto es idéntico
        if (currentText.isEmpty() || currentText.equals(finalGreeting)) {
            tvGreeting.setText(finalGreeting);
            tvGreeting.setAlpha(1f);
            return;
        }

        // Solo animar si el fragmento está visible y el texto realmente cambió
        if (isVisible()) {
            tvGreeting.animate().alpha(0f).setDuration(200).withEndAction(() -> {
                if (isAdded()) {
                    tvGreeting.setText(finalGreeting);
                    tvGreeting.animate().alpha(1f).setDuration(200).start();
                }
            }).start();
        } else {
            tvGreeting.setText(finalGreeting);
            tvGreeting.setAlpha(1f);
        }
    }



    private void loadProfileImage() {

        if (!isAdded() || ivProfile == null) return;

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        String localImagePath = prefs.getString(PROFILE_IMAGE_URI_KEY, null);

        String photoUrl = prefs.getString(PHOTO_URL_KEY, null);

        SharedPreferences sharedPreferences = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String username = sharedPreferences.getString(USERNAME_KEY, getString(R.string.default_username));

        if (localImagePath != null && new File(localImagePath).exists()) {
            Glide.with(this).load(new File(localImagePath))
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(256, 256)
                    .centerCrop()
                    .placeholder(ivProfile.getDrawable())
                    .dontAnimate()
                    .into(ivProfile);
        } else if (photoUrl != null && !photoUrl.isEmpty()) {
            Glide.with(this).load(photoUrl)
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(256, 256)
                    .centerCrop()
                    .placeholder(ivProfile.getDrawable())
                    .dontAnimate()
                    .into(ivProfile);
        } else if (user != null && user.getPhotoUrl() != null) {
            Glide.with(this).load(user.getPhotoUrl())
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(256, 256)
                    .centerCrop()
                    .placeholder(ivProfile.getDrawable())
                    .dontAnimate()
                    .into(ivProfile);
        } else {
            ivProfile.setImageDrawable(AvatarHelper.getInitialAvatar(requireContext(), username));
        }

    }



    private void loadData() {
        loadData(false);
    }

    private void loadData(boolean force) {
        if (!isAdded()) return;

        // Debounce para evitar cargas múltiples seguidas
        long now = System.currentTimeMillis();
        if (!force && now - lastLoadTime < LOAD_DEBOUNCE_MS) return;
        lastLoadTime = now;

        // Optimización: Si los datos ya están en la memoria caché estática, los aplicamos sincrónicamente
        // para evitar el parpadeo de una lista vacía mientras se inicia el hilo.
        List<Reminder> memTasks = StorageHelper.getMemoryTasks();
        if (memTasks != null) {
            applyData(memTasks, StorageHelper.getMemoryNotes(), StorageHelper.getMemoryClasses());
            return; // Ya cargamos de memoria, no es necesario lanzar otro hilo que duplique el proceso
        }

        new Thread(() -> {
            Context context = getContext();
            if (context == null) return;

            // Carga de disco
            List<Reminder> allTasks = StorageHelper.loadTasks(context);
            List<Note> noteList = StorageHelper.loadNotes(context);
            List<ClassItem> classList = StorageHelper.loadClasses(context);

            if (isAdded()) {
                requireActivity().runOnUiThread(() -> applyData(allTasks, noteList, classList));
            }
        }).start();
    }

    private void applyData(List<Reminder> allTasks, List<Note> noteList, List<ClassItem> classList) {
        if (!isAdded()) return;
        
        cachedTasks = allTasks;
        cachedNotes = noteList;
        cachedClassList = classList;

        if (sharedViewModel != null) {
            sharedViewModel.setCachedTasks(allTasks);
            sharedViewModel.setCachedNotes(noteList);
            sharedViewModel.setCachedClasses(classList);
            
            final Context context = getContext();
            if (context == null) return;

            // Debounce para el cálculo del calendario (evita que múltiples hilos parpadeen y calculen a la vez)
            long nowCalc = System.currentTimeMillis();
            if (nowCalc - lastCalendarCalcTime < 1500) {
                // Si la solicitud llegó demasiado rápido, dejamos que el hilo anterior termine su trabajo.
                // Sin embargo, si habíamos mostrado un mensaje de "Sincronizando...", debemos limpiarlo.
                if (lastSyncUptime > 0) {
                    long timeSinceSyncStarted = System.currentTimeMillis() - lastSyncUptime;
                    long minimumSyncDuration = 1200; 
                    long delay = minimumSyncDuration - timeSinceSyncStarted;
                    if (delay < 0) delay = 0;
                    
                    lastSyncUptime = 0;
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (isAdded()) {
                            showStatusMessage(getString(R.string.status_synced), R.drawable.ic_check, 1500);
                        }
                    }, delay);
                }
                return;
            }
            lastCalendarCalcTime = nowCalc;

            // --- OPTIMIZACIÓN: Pre-calcular ventana de 3 meses (Prev, Actual, Next) ---
            new Thread(() -> {
                try {
                    // Validar si el caché actual sigue siendo el mismo que el persistido
                    final boolean needsStatusUpdate = !CalendarCacheHelper.isCacheValid(context);
                    
                    // Solo recalculamos si el caché es inválido o si la memoria está vacía
                    if (needsStatusUpdate || sharedViewModel.getFullCalendarCache().size() == 0) {
                        long startTime = System.currentTimeMillis();

                        if (needsStatusUpdate && isAdded() && isVisible()) {
                            requireActivity().runOnUiThread(() -> 
                                showStatusMessage(getString(R.string.status_organizing_calendar), R.drawable.ic_update, 0));
                        }

                        int center = 500;
                        Calendar cal = Calendar.getInstance();
                        
                        // Mes Actual
                        sharedViewModel.setMonthInCache(center, CalendarPrecalculator.generateDaysForMonth(cal, allTasks));
                        
                        // Mes Anterior
                        Calendar prev = (Calendar) cal.clone();
                        prev.add(Calendar.MONTH, -1);
                        sharedViewModel.setMonthInCache(center - 1, CalendarPrecalculator.generateDaysForMonth(prev, allTasks));
                        
                        // Mes Siguiente
                        Calendar next = (Calendar) cal.clone();
                        next.add(Calendar.MONTH, 1);
                        sharedViewModel.setMonthInCache(center + 1, CalendarPrecalculator.generateDaysForMonth(next, allTasks));

                        // --- PERSISTENCIA: Guardar caché calculada en disco ---
                        if (isAdded()) {
                            CalendarCacheHelper.saveCacheToDisk(context, sharedViewModel.getFullCalendarCache());
                        }

                        if (needsStatusUpdate) {
                            long timeTaken = System.currentTimeMillis() - startTime;
                            long minimumDuration = 1200; // Garantizar al menos 1.2 segundos de animación
                            if (timeTaken < minimumDuration) {
                                try {
                                    Thread.sleep(minimumDuration - timeTaken);
                                } catch (InterruptedException ignored) {}
                            }
                        }
                    }

                    // Confirmación final de sincronización
                    if (isAdded()) {
                        // Solo mostramos 'Sincronizado' si realmente mostramos un mensaje previo de carga
                        boolean shouldShowSynced = needsStatusUpdate || lastSyncUptime > 0;
                        
                        if (shouldShowSynced) {
                            if (!needsStatusUpdate) {
                                long timeSinceSyncStarted = System.currentTimeMillis() - lastSyncUptime;
                                long minimumSyncDuration = 1200; 
                                if (lastSyncUptime > 0 && timeSinceSyncStarted < minimumSyncDuration) {
                                    try { Thread.sleep(minimumSyncDuration - timeSinceSyncStarted); } catch (InterruptedException ignored) {}
                                }
                            }
                            lastSyncUptime = 0; // Resetear siempre tras confirmar
                            
                            requireActivity().runOnUiThread(() -> {
                                if (isAdded()) {
                                    showStatusMessage(getString(R.string.status_synced), R.drawable.ic_check, 1500);
                                }
                            });
                        } else {
                            if (hasUnreadUpdateNotification()) {
                                requireActivity().runOnUiThread(() -> {
                                    if (isAdded()) {
                                        showStatusMessage(getString(R.string.update_available_title), R.drawable.ic_update, 0);
                                    }
                                });
                            }
                        }
                    }
                } catch (Exception e) {
                    Log.e("HomeFragment", "Error refrescando caché de calendario", e);
                }
            }).start();
        }

        loadTodayTasks(allTasks);
        loadSuggestions(allTasks);
        setGreeting();
        loadRecentNotes(noteList);
        loadScheduleStatus(classList);
    }

    private void loadSuggestions(List<Reminder> allTasks) {
        List<Reminder> suggestions = new ArrayList<>();



        Calendar calNow = Calendar.getInstance();



        // Configurar el rango: desde mañana hasta fin de mes

        Calendar calStart = (Calendar) calNow.clone();

        calStart.add(Calendar.DAY_OF_YEAR, 1);



        Calendar calEnd = (Calendar) calNow.clone();

        calEnd.set(Calendar.DAY_OF_MONTH, calEnd.getActualMaximum(Calendar.DAY_OF_MONTH));



        // Si ya es casi fin de mes, extender 15 días más para que siempre haya sugerencias

        if (calEnd.get(Calendar.DAY_OF_MONTH) - calNow.get(Calendar.DAY_OF_MONTH) < 7) {

            calEnd.add(Calendar.DAY_OF_YEAR, 15);

        }



        SimpleDateFormat sdfStandard = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

        SimpleDateFormat sdfAlt = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());



        for (Reminder task : allTasks) {

            String taskDateStr = task.getDate();

            if (taskDateStr == null || task.isDone()) continue;



            try {

                Date taskDate;

                try {

                    taskDate = sdfStandard.parse(taskDateStr);

                } catch (Exception e) {

                    taskDate = sdfAlt.parse(taskDateStr);

                }



                if (taskDate != null) {

                    // Solo sugerir si la fecha es después de hoy y antes o igual al límite (fin de mes/extensión)

                    if (taskDate.after(calNow.getTime()) && !taskDate.after(calEnd.getTime())) {

                        String category = task.getCategory();

                        if (category != null && (category.equalsIgnoreCase("Tarea") ||

                                category.equalsIgnoreCase("Proyecto") ||

                                category.equalsIgnoreCase("Examen"))) {



                            // Si es mañana y es Tarea/Proyecto, ya está en la lista principal, no duplicar en sugerencias

                            boolean isTomorrow = isSameDay(taskDate, calStart.getTime());

                            if (isTomorrow && (category.equalsIgnoreCase("Tarea") || category.equalsIgnoreCase("Proyecto"))) {

                                continue;

                            }

                            suggestions.add(task);

                        }

                    }

                }

            } catch (Exception ignored) {}

        }



        // Si hay tareas hoy/mañana, solo mostrar sugerencias de exámenes

        if (todayTaskCount > 0) {

            suggestions.removeIf(task -> !Reminder.CATEGORY_EXAM.equalsIgnoreCase(task.getCategory()));

        }



        if (suggestions.isEmpty()) {
            if (cvSuggestionsContainer != null) cvSuggestionsContainer.setVisibility(View.GONE);
        } else {
            if (cvSuggestionsContainer != null) {
                cvSuggestionsContainer.setVisibility(View.VISIBLE);
            }

            // 1. Ordenar primero para identificar los 3 más próximos/importantes
            suggestions.sort((t1, t2) -> {
                int dateComp = compareTaskDates(t1.getDate(), t2.getDate());
                if (dateComp != 0) return dateComp;
                return Integer.compare(getTaskPriority(t1), getTaskPriority(t2));
            });

            // 2. Limitar a los 3 más próximos
            List<Reminder> limitedSuggestions = suggestions.size() > 3
                    ? new ArrayList<>(suggestions.subList(0, 3))
                    : suggestions;

            // 3. Análisis de contenido sobre los 3 mostrados para el encabezado
            int taskCount = 0;
            int projectCount = 0;
            int examCount = 0;
            boolean showCriticalAlert = false;

            for (Reminder r : limitedSuggestions) {
                String cat = r.getCategory();
                if ("Tarea".equalsIgnoreCase(cat)) taskCount++;
                else if ("Proyecto".equalsIgnoreCase(cat)) projectCount++;
                else if ("Examen".equalsIgnoreCase(cat)) {
                    examCount++;
                    try {
                        Date examDate;
                        try { examDate = sdfStandard.parse(r.getDate()); } catch (Exception e) { examDate = sdfAlt.parse(r.getDate()); }
                        if (examDate != null) {
                            long diff = examDate.getTime() - calNow.getTimeInMillis();
                            long days = diff / (24 * 60 * 60 * 1000);
                            if (days < 4) showCriticalAlert = true;
                        }
                    } catch (Exception ignored) {}
                }
            }

            if (cvSuggestionsContainer != null) {
                TextView tvHeader = cvSuggestionsContainer.findViewById(R.id.tvSuggestionsHeader);
                if (tvHeader != null) {
                    if (showCriticalAlert) {
                        tvHeader.setText(examCount > 1 ? R.string.suggest_study_exams : R.string.suggest_study_exam);
                        applySuggestionTheme(true);
                    } else {
                        applySuggestionTheme(false);
                        if (examCount > 0 && taskCount == 0 && projectCount == 0) {
                            tvHeader.setText(examCount > 1 ? R.string.suggest_study_exams_multiple : R.string.suggest_study_exam_single);
                        } else if (projectCount > 0 && taskCount == 0 && examCount == 0) {
                            tvHeader.setText(projectCount > 1 ? R.string.suggest_ahead_projects_multiple : R.string.suggest_ahead_project_single);
                        } else if (taskCount > 0 && projectCount == 0 && examCount == 0) {
                            tvHeader.setText(taskCount > 1 ? R.string.suggest_ahead_tasks_multiple : R.string.suggest_ahead_task);
                        } else {
                            tvHeader.setText(R.string.suggestion_ahead_work);
                        }
                    }
                }
            }

            if (rvSuggestions != null) {
                if (suggestionsAdapter == null) {
                    suggestionsAdapter = new TodayTasksAdapter(limitedSuggestions, true, this);
                    rvSuggestions.setAdapter(suggestionsAdapter);
                } else {
                    suggestionsAdapter.updateList(limitedSuggestions);
                }
            }
        }

    }



    private boolean isSameDay(Date d1, Date d2) {

        Calendar cal1 = Calendar.getInstance();

        cal1.setTime(d1);

        Calendar cal2 = Calendar.getInstance();

        cal2.setTime(d2);

        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&

                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR);

    }



    private void applySuggestionTheme(boolean critical) {
        if (cvSuggestionsContainer == null) return;
        TypedValue typedValue = new TypedValue();
        int bgColorAttr = critical ? R.attr.colorErrorContainer : R.attr.colorTertiaryContainer;
        int textColorAttr = critical ? R.attr.colorOnErrorContainer : R.attr.colorOnTertiaryContainer;

        Context context = getContext();
        if (context == null) return;
        context.getTheme().resolveAttribute(bgColorAttr, typedValue, true);
        cvSuggestionsContainer.setCardBackgroundColor(typedValue.data);

        context.getTheme().resolveAttribute(textColorAttr, typedValue, true);
        TextView tvHeader = cvSuggestionsContainer.findViewById(R.id.tvSuggestionsHeader);
        if (tvHeader != null) {
            tvHeader.setTextColor(typedValue.data);
        }

        ImageView ivExpand = cvSuggestionsContainer.findViewById(R.id.ivSuggestionsExpand);
        if (ivExpand != null) {
            ivExpand.setColorFilter(typedValue.data);
        }
    }



    private void loadTodayTasks() {
        if (isAdded()) {
            List<Reminder> allTasks = StorageHelper.loadTasks(requireContext());
            if (sharedViewModel != null) {
                sharedViewModel.setCachedTasks(allTasks);
                sharedViewModel.clearCalendarCache();
            }
            loadTodayTasks(allTasks);
        }
    }

    private void loadTodayTasks(List<Reminder> allTasks) {
        List<Reminder> todayTasks = new ArrayList<>();
        todayEvents.clear();

        Calendar todayCal = Calendar.getInstance();
        Calendar tomorrowCal = (Calendar) todayCal.clone();
        tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);

        hasExamToday = false;
        int totalTodayPending = 0;
        int totalTomorrowPending = 0;

        java.util.Set<String> completedOccurrences = RecurringReminderHelper.buildCompletedOccurrenceKeys(allTasks);

        for (Reminder task : allTasks) {
            if (task.getDate() != null && !task.isDone()) {
                boolean isToday = DateUtils.isReminderOnDay(task, todayCal)
                        && !RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, task, todayCal);
                boolean isTomorrow = DateUtils.isReminderOnDay(task, tomorrowCal)
                        && !RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, task, tomorrowCal);

                if (isToday) {
                    if (Reminder.CATEGORY_EVENT.equalsIgnoreCase(task.getCategory())) {
                        todayEvents.add(task);
                    } else {
                        todayTasks.add(task);
                        totalTodayPending++;
                        if (task.isExam()) {
                            hasExamToday = true;
                        }
                    }
                } else if (isTomorrow) {
                    // Incluir tareas y proyectos de mañana en la lista principal
                    String category = task.getCategory();
                    if (category != null && (category.equalsIgnoreCase(Reminder.CATEGORY_TASK) || category.equalsIgnoreCase(Reminder.CATEGORY_PROJECT))) {
                        todayTasks.add(task);
                        totalTomorrowPending++;
                    }
                }
            }
        }

        todayTaskCount = todayTasks.size();

        // Ordenar: Primero por fecha, luego Urgentes y Examenes, luego tiempo
        todayTasks.sort((t1, t2) -> {
            int dateComp = compareTaskDates(t1.getDate(), t2.getDate());
            if (dateComp != 0) return dateComp;

            int p1 = getTaskPriority(t1);
            int p2 = getTaskPriority(t2);
            if (p1 != p2) return Integer.compare(p1, p2);

            String time1 = t1.getTime() != null ? t1.getTime() : (t1.getStartTime() != null ? t1.getStartTime() : "23:59");
            String time2 = t2.getTime() != null ? t2.getTime() : (t2.getStartTime() != null ? t2.getStartTime() : "23:59");
            return time1.compareTo(time2);
        });

        List<Reminder> displayedTasks = todayTasks;
        if (todayTasks.size() > 4) {
            displayedTasks = new ArrayList<>(todayTasks.subList(0, 4));
            
            // Calcular lo que no se alcanzó a mostrar
            int shownToday = 0;
            int shownTomorrow = 0;
            for (Reminder r : displayedTasks) {
                if (DateUtils.isReminderOnDay(r, todayCal)) shownToday++;
                else if (DateUtils.isReminderOnDay(r, tomorrowCal)) shownTomorrow++;
            }
            
            int remainingToday = totalTodayPending - shownToday;
            int remainingTomorrow = totalTomorrowPending - shownTomorrow;
            
            if (tvTasksSummary != null) {
                StringBuilder summary = new StringBuilder();
                if (remainingToday > 0 && remainingTomorrow > 0) {
                    summary.append(getResources().getQuantityString(R.plurals.tasks_summary_today_part, remainingToday, remainingToday));
                    summary.append(", ");
                    summary.append(getResources().getQuantityString(R.plurals.tasks_summary_tomorrow_part, remainingTomorrow, remainingTomorrow));
                    summary.append(".");
                } else if (remainingToday > 0) {
                    summary.append(getResources().getQuantityString(R.plurals.tasks_summary_today_part, remainingToday, remainingToday));
                    summary.append(".");
                } else if (remainingTomorrow > 0) {
                    summary.append(getResources().getQuantityString(R.plurals.tasks_summary_tomorrow_standalone, remainingTomorrow, remainingTomorrow));
                    summary.append(".");
                }
                
                if (summary.length() > 0) {
                    tvTasksSummary.setText(summary.toString());
                    tvTasksSummary.setVisibility(View.VISIBLE);
                } else {
                    tvTasksSummary.setVisibility(View.GONE);
                }
            }
        } else if (tvTasksSummary != null) {
            tvTasksSummary.setVisibility(View.GONE);
        }

        if (displayedTasks.isEmpty()) {
            if (rvTodayTasks != null) rvTodayTasks.setVisibility(View.GONE);
            if (llEmptyTasks != null) llEmptyTasks.setVisibility(View.VISIBLE);
        } else {
            if (rvTodayTasks != null) {
                rvTodayTasks.setVisibility(View.VISIBLE);
                if (tasksAdapter == null) {
                    tasksAdapter = new TodayTasksAdapter(displayedTasks, true, this);
                    rvTodayTasks.setAdapter(tasksAdapter);
                } else {
                    tasksAdapter.updateList(displayedTasks);
                }
            }
            if (llEmptyTasks != null) llEmptyTasks.setVisibility(View.GONE);
        }

        updateDateDisplay();
    }



    private int compareTaskDates(String d1, String d2) {
        if (d1 == null || d2 == null) return 0;
        if (d1.equals(d2)) return 0;

        Date date1 = DateUtils.parseFlexibleDate(d1);
        Date date2 = DateUtils.parseFlexibleDate(d2);

        if (date1 == null || date2 == null) return d1.compareTo(d2);
        return date1.compareTo(date2);
    }



    private int getTaskPriority(Reminder task) {

        if (task.isUrgent()) return 0;

        if (task.isExam()) return 1;

        return 2;

    }



    private void loadRecentNotes() {
        if (isAdded()) loadRecentNotes(StorageHelper.loadNotes(requireContext()));
    }

    private void loadRecentNotes(List<Note> noteList) {
        if (noteList == null || noteList.isEmpty()) {
            if (rvRecentNotes != null) {
                rvRecentNotes.setVisibility(View.GONE);
                rvRecentNotes.setAdapter(null);
            }
            if (llEmptyNotes != null) llEmptyNotes.setVisibility(View.VISIBLE);
            return;
        }

        if (rvRecentNotes != null) {
            rvRecentNotes.setVisibility(View.VISIBLE);
        }
        if (llEmptyNotes != null) llEmptyNotes.setVisibility(View.GONE);

        List<Note> recentNotes = new ArrayList<>(noteList);
        // Ordenar por fecha de edición (timestamp) de forma descendente
        recentNotes.sort((n1, n2) -> Long.compare(n2.getTimestamp(), n1.getTimestamp()));

        if (recentNotes.size() > 10) {
            recentNotes = recentNotes.subList(0, 10);
        }
        
        if (rvRecentNotes != null) {
            if (notesAdapter == null) {
                notesAdapter = new RecentNotesAdapter(recentNotes, this);
                rvRecentNotes.setAdapter(notesAdapter);
            } else {
                notesAdapter.updateList(recentNotes);
            }
        }

    }



    @Override

    public void onTaskClick(Reminder reminder) {

        Intent intent = new Intent(requireContext(), ReminderDetailActivity.class);

        intent.putExtra(ReminderDetailActivity.EXTRA_REMINDER, reminder);

        detailLauncher.launch(intent);

    }



    @Override

    public void onTaskCheck(Reminder reminder) {

        List<Reminder> allTasks = StorageHelper.loadTasks(requireContext());

        boolean examFinished = false;

        boolean examUnfinished = false;

        // En Inicio se muestran las ocurrencias de hoy y mañana: solo se completa esa ocurrencia
        Calendar todayCal = Calendar.getInstance();
        Calendar tomorrowCal = (Calendar) todayCal.clone();
        tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);
        String occurrenceDate = RecurringReminderHelper.resolveOccurrenceDate(reminder, todayCal, tomorrowCal);

        RecurringReminderHelper.Result result =
                RecurringReminderHelper.toggleCompletion(allTasks, reminder.getId(), occurrenceDate);

        if (result != null) {
            RecurringReminderHelper.updateAlarms(alarmHelper, result);
            if (result.isExam) {
                if (result.nowDone) examFinished = true;
                else examUnfinished = true;
            }
            if (result.nowDone) {
                Bundle bundle = new Bundle();
                bundle.putString(FirebaseAnalytics.Param.ITEM_CATEGORY, reminder.getCategory());
                mFirebaseAnalytics.logEvent("task_completed", bundle);
            }
        }

        StorageHelper.saveTasks(requireContext(), allTasks);



        if (examFinished) {

            triggerPostExamGreeting(true);

        } else if (examUnfinished) {

            triggerPostExamGreeting(false);

        } else {

            loadData();

        }

    }



    private void triggerPostExamGreeting(boolean justFinished) {
        // Cargar datos actuales de forma asíncrona para actualizar conteos
        new Thread(() -> {
            Context context = getContext();
            if (context == null) return;
            
            List<Reminder> allTasks = StorageHelper.loadTasks(context);
            List<Note> noteList = StorageHelper.loadNotes(context);
            List<ClassItem> classList = StorageHelper.loadClasses(context);

            if (isAdded()) {
                requireActivity().runOnUiThread(() -> {
                    cachedTasks = allTasks;
                    cachedNotes = noteList;
                    cachedClassList = classList;

                    loadTodayTasks(allTasks);

                    SharedPreferences sharedPreferences = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    String fullName = sharedPreferences.getString(USERNAME_KEY, getString(R.string.default_username));
                    String firstName = (fullName != null && fullName.contains(" ")) ? fullName.split(" ")[0] : fullName;
                    if (firstName == null || firstName.isEmpty()) firstName = getString(R.string.default_username);

                    String greeting = GreetingManager.getRandomGreeting(requireContext(), firstName, todayTaskCount, hasExamToday, justFinished);
                    sharedViewModel.setCurrentGreeting(greeting);
                    setGreeting();
                    loadRecentNotes(noteList);
                    loadScheduleStatus(classList);
                });
            }
        }).start();
    }



    private void deleteTaskPermanently(Reminder reminder) {

        List<Reminder> allTasks = StorageHelper.loadTasks(requireContext());

        allTasks.removeIf(r -> r.getId().equals(reminder.getId()));

        StorageHelper.saveTasks(requireContext(), allTasks);

        loadData();

        Toast.makeText(requireContext(), R.string.msg_reminder_deleted, Toast.LENGTH_SHORT).show();

    }



    @Override
    public void onNoteClick(Note note) { showNoteBottomSheet(note); }

    private void showReminderBottomSheet() {
        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(null, null);
        bottomSheet.setOnReminderSavedListener(r -> loadTodayTasks());
        bottomSheet.show(getChildFragmentManager(), "AddReminderBottomSheet");
    }

    private void launchEditTaskSheet(Reminder reminder) {
        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(reminder, null);
        bottomSheet.setOnReminderSavedListener(r -> loadTodayTasks());
        bottomSheet.show(getChildFragmentManager(), "EditReminderBottomSheet");
    }

    private void updateSeasonIcon(boolean isNorthernHemisphere) {

        if (ivSeasonIcon == null || isShowingStatus) return;

        ivSeasonIcon.clearColorFilter();
        ivSeasonIcon.setRotation(0);

        if (ivSeasonIconShort != null) {
            ivSeasonIconShort.clearColorFilter();
            ivSeasonIconShort.setRotation(0);
        }

        // Si hay notificaciones no leídas, mostrar campana en lugar de estación
        if (hasUnreadNotifications()) {
            ivSeasonIcon.setImageResource(R.drawable.ic_bell);
            if (ivSeasonIconShort != null) ivSeasonIconShort.setImageResource(R.drawable.ic_bell);
            int primaryColor = ContextCompat.getColor(requireContext(), R.color.md_theme_light_primary);
            ivSeasonIcon.setColorFilter(primaryColor);
            if (ivSeasonIconShort != null) ivSeasonIconShort.setColorFilter(primaryColor);
            return;
        }

        // Verificar si se están usando datos móviles (red medida)

        if (connectivityManager != null && connectivityManager.isActiveNetworkMetered()) {

            ivSeasonIcon.setImageResource(R.drawable.ic_mobile_data);

            if (ivSeasonIconShort != null) ivSeasonIconShort.setImageResource(R.drawable.ic_mobile_data);

            return;

        }



        Calendar cal = Calendar.getInstance();

        int month = cal.get(Calendar.MONTH);

        String season;

        if (isNorthernHemisphere) {

            if (month >= Calendar.MARCH && month <= Calendar.MAY) season = "spring";

            else if (month >= Calendar.JUNE && month <= Calendar.AUGUST) season = "summer";

            else if (month >= Calendar.SEPTEMBER && month <= Calendar.NOVEMBER) season = "autumn";

            else season = "winter";

        } else {

            if (month >= Calendar.SEPTEMBER && month <= Calendar.NOVEMBER) season = "spring";

            else if (month >= Calendar.DECEMBER || month <= Calendar.FEBRUARY) season = "summer";

            else if (month >= Calendar.MARCH && month <= Calendar.MAY) season = "autumn";

            else season = "winter";

        }

        int iconRes;

        iconRes = switch (season) {
            case "spring" -> R.drawable.ic_spring;
            case "summer" -> R.drawable.ic_summer;
            case "autumn" -> R.drawable.ic_autumn;
            default -> R.drawable.ic_winter;
        };

        ivSeasonIcon.setImageResource(iconRes);

        if (ivSeasonIconShort != null) ivSeasonIconShort.setImageResource(iconRes);

    }

    private void navigateToNotifications() {
        NavOptions navOptions = new NavOptions.Builder()
                .setEnterAnim(R.anim.nav_enter_right)
                .setExitAnim(R.anim.nav_exit_left)
                .setPopEnterAnim(R.anim.nav_enter_left)
                .setPopExitAnim(R.anim.nav_exit_right)
                .build();
        Navigation.findNavController(requireView()).navigate(R.id.nav_notifications, null, navOptions);
    }

    private void navigateToTasks() {
        if (getView() == null) return;
        if (getActivity() instanceof MainMenu) {
            ((MainMenu) getActivity()).selectTab(R.id.nav_tasks);
        } else {
            SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String lastView = prefs.getString(LAST_TASKS_VIEW_KEY, "list");
            int actionId = "calendar".equals(lastView) ? R.id.action_homeFragment_to_calendarGridFragment : R.id.action_homeFragment_to_tasksFragment;
            Navigation.findNavController(requireView()).navigate(actionId);
        }
    }

    private void navigateToNotes() {
        if (getView() == null) return;
        if (getActivity() instanceof MainMenu) {
            ((MainMenu) getActivity()).selectTab(R.id.nav_notes);
        } else {
            Navigation.findNavController(requireView()).navigate(R.id.action_homeFragment_to_notesFragment);
        }
    }

    private void checkUnreadNotifications() {
        if (ivSeasonIcon == null || !isAdded()) return;
        Log.d("HomeFragment", "Checking unread notifications...");
        // Forzamos actualización del icono basado en si hay no leídas
        boolean isNorthern = TimeZone.getDefault().getRawOffset() >= 0; 
        updateSeasonIcon(isNorthern);

        if (isShowingStatus && getString(R.string.update_available_title).equals(tvDayOfWeek.getText().toString())) {
            isShowingStatus = false;
            updateDateDisplay();
        }
    }

    private boolean hasUnreadUpdateNotification() {
        Context context = getContext();
        if (context == null || !isAdded()) return false;
        List<AppNotification> list = StorageHelper.loadNotifications(context);
        for (AppNotification n : list) {
            if (!n.isRead() && n.getType() == AppNotification.Type.APP_UPDATE) {
                return true;
            }
        }
        return false;
    }

    private boolean hasUnreadNotifications() {
        Context context = getContext();
        if (context == null || !isAdded()) return false;
        List<AppNotification> list = StorageHelper.loadNotifications(context);
        for (AppNotification n : list) {
            if (!n.isRead()) {
                Log.d("HomeFragment", "Unread notification found: " + n.getTitle());
                return true;
            }
        }
        return false;
    }



    private void quickDiscard(int daysOffset) {
        List<ClassItem> allItems = StorageHelper.loadClasses(requireContext());
        Calendar cal = Calendar.getInstance();
        if (daysOffset > 0) cal.add(Calendar.DAY_OF_YEAR, daysOffset);
        
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        String date = sdf.format(cal.getTime());
        String dayName = StorageHelper.getDayName(cal);
        
        for (ClassItem subject : allItems) {
            for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) {
                    session.addDiscardedDate(date);
                }
            }
        }
        StorageHelper.saveClasses(requireContext(), allItems);
        loadScheduleStatus();
        Toast.makeText(requireContext(), R.string.msg_day_discarded, Toast.LENGTH_SHORT).show();
    }

    private void showExtendedScheduleDialog() {
        Intent intent = new Intent(requireContext(), ScheduleManagementActivity.class);
        startActivity(intent);
        if (getActivity() != null) {
            getActivity().overridePendingTransition(R.anim.slide_in_bottom, R.anim.stay);
        }
    }



    private void showGlobalScheduleActions(View v, RecyclerView rv, List<ClassItem> allItems) {

        PopupMenu popup = new PopupMenu(requireContext(), v);

        popup.getMenu().add(0, 0, 0, R.string.action_discard_today_classes);

        popup.getMenu().add(0, 1, 0, R.string.action_discard_tomorrow_classes);

        popup.getMenu().add(0, 2, 0, R.string.action_discard_rest_week);

        popup.getMenu().add(0, 3, 0, R.string.action_pause_until);

        String pauseUntil = StorageHelper.getPauseUntil(requireContext());

        if (pauseUntil != null) {

            popup.getMenu().add(0, 4, 0, R.string.action_resume_schedule);

        }

        popup.setOnMenuItemClickListener(item -> {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            Calendar cal = Calendar.getInstance();
            int id = item.getItemId();

            switch (id) {
                case 0: { // Descartar hoy
                    String date = sdf.format(cal.getTime());
                    String dayName = StorageHelper.getDayName(cal);
                    for (ClassItem subject : allItems) {
                        for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                            if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) session.addDiscardedDate(date);
                        }
                    }
                    StorageHelper.saveClasses(requireContext(), allItems);
                    break;
                }
                case 1: { // Descartar mañana
                    cal.add(Calendar.DAY_OF_YEAR, 1);
                    String date = sdf.format(cal.getTime());
                    String dayName = StorageHelper.getDayName(cal);
                    for (ClassItem subject : allItems) {
                        for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                            if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName)) session.addDiscardedDate(date);
                        }
                    }
                    StorageHelper.saveClasses(requireContext(), allItems);
                    break;
                }
                case 2: { // Descartar resto semana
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
                    break;
                }
                case 3:
                    showPauseDatePickerInDialog(rv, allItems);
                    break;
                case 4:
                    StorageHelper.savePauseUntil(requireContext(), null);
                    break;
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

            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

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
        SimpleDateFormat sdfDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        SimpleDateFormat sdfLabel = new SimpleDateFormat(getString(R.string.date_format_extended_header), Locale.getDefault());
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
        loadScheduleStatus();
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



    @SuppressLint("MissingPermission")
    private void loadScheduleStatus() {
        if (isAdded()) loadScheduleStatus(StorageHelper.loadClasses(requireContext()));
    }

    private String truncateSubjectName(String name, int maxLen) {
        if (name == null) return "";
        if (name.length() > maxLen) {
            return name.substring(0, maxLen - 1).trim() + "…";
        }
        return name;
    }

    @SuppressLint("MissingPermission")
    private void loadScheduleStatus(List<ClassItem> all) {
        if (!isAdded()) return;
        updateDateDisplay();
        updateSeasonIcon(true);
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
                if (location != null) updateSeasonIcon(location.getLatitude() >= 0);
            });
        }
        String pauseUntil = StorageHelper.getPauseUntil(requireContext());
        boolean isPaused = false;
        if (pauseUntil != null) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
                Date pauseDate = sdf.parse(pauseUntil);
                if (pauseDate != null && new Date().before(pauseDate)) {
                    isPaused = true;
                    if (btnPauseScheduleLand != null) {
                        btnPauseScheduleLand.setText(R.string.action_resume_schedule);
                        btnPauseScheduleLand.setIconResource(R.drawable.ic_update);
                    }
                } else {
                    if (btnPauseScheduleLand != null) {
                        btnPauseScheduleLand.setText(R.string.action_pause_schedule);
                        btnPauseScheduleLand.setIconResource(R.drawable.ic_schedule);
                    }
                    StorageHelper.savePauseUntil(requireContext(), null);
                    pauseUntil = null;
                }
            } catch (ParseException e) {
                if (btnPauseScheduleLand != null) {
                    btnPauseScheduleLand.setText(R.string.action_pause_schedule);
                    btnPauseScheduleLand.setIconResource(R.drawable.ic_schedule);
                }
                StorageHelper.savePauseUntil(requireContext(), null);
                pauseUntil = null;
            }
        } else {
            if (btnPauseScheduleLand != null) {
                btnPauseScheduleLand.setText(R.string.action_pause_schedule);
                btnPauseScheduleLand.setIconResource(R.drawable.ic_schedule);
            }
        }

        Calendar nowCal = Calendar.getInstance();
        String todayDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(nowCal.getTime());
        String dayName = StorageHelper.getDayName(nowCal);

        List<ClassItem.SessionInfo> todaySessions = new ArrayList<>();
        if (!isPaused) {
            for (ClassItem subject : all) {
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(dayName) && !session.isDiscarded(todayDate)) {
                        todaySessions.add(new ClassItem.SessionInfo(subject, session));
                    }
                }
            }
            todaySessions.sort(Comparator.comparing(s -> {
                String time = s.session.getStartTimeForDate(todayDate);
                return time != null ? time : "00:00";
            }));
        }

        String currentName = getString(R.string.free_time);
        String currentTime = "";
        String nextName = getString(R.string.no_upcoming_classes);
        String nextTime = "";
        String pillText = getString(R.string.free_time);
        String stickyPillTitle = getString(R.string.free_time);
        String stickyPillSub = "";
        SimpleDateFormat parser = new SimpleDateFormat("HH:mm", Locale.getDefault());
        String nowStr = parser.format(nowCal.getTime());
        boolean foundCurrent = false;
        boolean foundNext = false;

        ClassItem currentSubject = null;
        ClassItem.ScheduleSession currentSession = null;
        ClassItem nextSubject = null;
        ClassItem.ScheduleSession nextSession = null;
        String nextSessionDate = null;

        if (isPaused) {
            currentClassItem = null;
            currentName = getString(R.string.schedule_paused_label);
            currentTime = getString(R.string.until_date_format, pauseUntil);
            nextName = "-";
            nextTime = "";
            pillText = getString(R.string.schedule_paused_label);
            stickyPillTitle = getString(R.string.schedule_paused_label);
            stickyPillSub = getString(R.string.until_date_format, pauseUntil);
            if (rvFullSchedulePreview != null) rvFullSchedulePreview.setAdapter(null);
        } else if (all.isEmpty()) {
            currentClassItem = null;
            currentName = getString(R.string.no_classes_added_yet);
            stickyPillTitle = getString(R.string.no_schedule_pill);
            stickyPillSub = getString(R.string.no_classes_added_yet);
        } else if (!todaySessions.isEmpty()) {
            for (int i = 0; i < todaySessions.size(); i++) {
                ClassItem.SessionInfo info = todaySessions.get(i);
                String start = info.session.getStartTimeForDate(todayDate);
                String end = info.session.getEndTimeForDate(todayDate);

                if (start == null || end == null) continue;

                if (nowStr.compareTo(start) >= 0 && nowStr.compareTo(end) < 0) {
                    currentSubject = info.subject;
                    currentSession = info.session;
                    currentClassItem = info.subject;
                    currentName = info.subject.getSubject();
                    String shortCurrentName = truncateSubjectName(currentName, 16);
                    currentTime = start + " - " + end;
                    pillText = getString(R.string.pill_actual_label, shortCurrentName, start);
                    stickyPillTitle = getString(R.string.pill_now_label, shortCurrentName);
                    stickyPillSub = getString(R.string.pill_until_label, end);
                    foundCurrent = true;
                    if (i + 1 < todaySessions.size()) {
                        ClassItem.SessionInfo nextReal = todaySessions.get(i + 1);
                        nextSubject = nextReal.subject;
                        nextSession = nextReal.session;
                        nextSessionDate = todayDate;
                        String nStart = nextReal.session.getStartTimeForDate(todayDate);
                        nextName = nextReal.subject.getSubject();
                        if (!end.equals(nStart)) {
                            nextTime = getString(R.string.pill_until_label, nStart);
                        } else {
                            nextTime = getString(R.string.at_time_format, nStart);
                        }
                        foundNext = true;
                    }
                    break;
                } else if (nowStr.compareTo(start) < 0) {
                    if (i == 0) {
                        currentName = getString(R.string.free_time);
                        pillText = getString(R.string.pill_free_until_label, start);
                        stickyPillTitle = getString(R.string.free_time);
                        stickyPillSub = getString(R.string.pill_until_label, start);
                    } else {
                        ClassItem.SessionInfo prev = todaySessions.get(i - 1);
                        String pEnd = prev.session.getEndTimeForDate(todayDate);
                        currentName = getString(R.string.free_time);
                        currentTime = (pEnd != null ? pEnd : "") + " - " + start;
                        pillText = getString(R.string.pill_free_between_label, (pEnd != null ? pEnd : ""), start);
                        stickyPillTitle = getString(R.string.free_time);
                        String shortNextName = truncateSubjectName(info.subject.getSubject(), 16);
                        stickyPillSub = getString(R.string.next_label) + shortNextName;
                    }
                    nextSubject = info.subject;
                    nextSession = info.session;
                    nextSessionDate = todayDate;
                    nextName = info.subject.getSubject();
                    nextTime = getString(R.string.at_time_format, start);
                    foundCurrent = true;
                    foundNext = true;
                    break;
                }
            }
            if (!foundCurrent) {
                currentName = getString(R.string.day_finished);
                currentTime = "";
                pillText = getString(R.string.day_finished);
                stickyPillTitle = getString(R.string.day_finished);
                stickyPillSub = getString(R.string.rest_time);
            }
        } else {
            currentClassItem = null;
            currentName = getString(R.string.free_time);
            currentTime = getString(R.string.enjoy_day); // reuse
            pillText = getString(R.string.no_classes_today);
            stickyPillTitle = getString(R.string.no_classes_today);
            stickyPillSub = getString(R.string.enjoy_day);
        }

        if (!isPaused && !foundNext) {
            Calendar searchCal = (Calendar) nowCal.clone();
            for (int d = 1; d <= 7; d++) {
                searchCal.add(Calendar.DAY_OF_YEAR, 1);
                String sDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(searchCal.getTime());
                String sDayName = StorageHelper.getDayName(searchCal);
                
                List<ClassItem.SessionInfo> nextDaySessions = new ArrayList<>();
                for (ClassItem subject : all) {
                    for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                        if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(sDayName) && !session.isDiscarded(sDate)) {
                            nextDaySessions.add(new ClassItem.SessionInfo(subject, session));
                        }
                    }
                }
                nextDaySessions.sort(Comparator.comparing(s -> {
                    String time = s.session.getStartTimeForDate(sDate);
                    return time != null ? time : "00:00";
                }));

                if (!nextDaySessions.isEmpty()) {
                    ClassItem.SessionInfo first = nextDaySessions.get(0);
                    nextSubject = first.subject;
                    nextSession = first.session;
                    nextSessionDate = sDate;
                    String fStart = first.session.getStartTimeForDate(sDate);
                    nextName = first.subject.getSubject();
                    String sDayNameForDisplay = StorageHelper.getLocalizedDayName(requireContext(), searchCal);
                    if (fStart != null) {
                        if (d == 1) {
                            nextTime = getString(R.string.tomorrow_at_format, fStart);
                        } else {
                            nextTime = getString(R.string.day_at_format, sDayNameForDisplay, fStart);
                        }
                    } else {
                        if (d == 1) nextTime = getString(R.string.tomorrow_label);
                        else nextTime = getString(R.string.on_day_label, sDayNameForDisplay);
                    }
                    break;
                }
            }
        }

        if (tvCurrentClassName != null) {
            setTextIfDifferent(tvCurrentClassName, currentName);

            // Populate teacher and location for current class
            if (tvCurrentClassTeacher != null) {
                String teacher = currentSubject != null ? currentSubject.getTeacher() : null;
                if (teacher != null && !teacher.isEmpty()) {
                    setTextIfDifferent(tvCurrentClassTeacher, teacher);
                    setVisibilityIfDifferent(tvCurrentClassTeacher, View.VISIBLE);
                } else {
                    setVisibilityIfDifferent(tvCurrentClassTeacher, View.GONE);
                }
            }

            if (tvCurrentClassLocation != null) {
                String location = currentSession != null ? currentSession.getClassroom() : null;
                if (location == null || location.isEmpty()) {
                    location = currentSubject != null ? currentSubject.getBuilding() : null;
                }
                if (location != null && !location.isEmpty()) {
                    setTextIfDifferent(tvCurrentClassLocation, location);
                    setVisibilityIfDifferent(tvCurrentClassLocation, View.VISIBLE);
                } else {
                    setVisibilityIfDifferent(tvCurrentClassLocation, View.GONE);
                }
            }

            // Progress bar logic
            if (pbClassProgress != null) {
                if (currentSubject != null && currentSession != null) {
                    String start = currentSession.getStartTimeForDate(todayDate);
                    String end = currentSession.getEndTimeForDate(todayDate);
                    if (start != null && end != null) {
                        try {
                            Date startDate = parser.parse(start);
                            Date endDate = parser.parse(end);
                            Date nowDate = parser.parse(nowStr);
                            if (startDate != null && endDate != null && nowDate != null) {
                                long startMillis = startDate.getTime();
                                long endMillis = endDate.getTime();
                                long nowMillis = nowDate.getTime();
                                if (nowMillis >= startMillis && nowMillis < endMillis) {
                                    int progress = (int) (((float) (nowMillis - startMillis) / (endMillis - startMillis)) * 100);
                                    if (pbClassProgress.getProgress() != progress) pbClassProgress.setProgress(progress);
                                    setVisibilityIfDifferent(pbClassProgress, View.VISIBLE);

                                    if (tvClassProgressLabel != null) {
                                        long remainingMillis = endMillis - nowMillis;
                                        int remainingMinutes = (int) (remainingMillis / (60 * 1000));
                                        String label;
                                        if (remainingMinutes > 0) {
                                            label = getString(R.string.progress_remaining_format, progress, remainingMinutes);
                                        } else {
                                            label = getString(R.string.progress_less_than_minute);
                                        }
                                        setTextIfDifferent(tvClassProgressLabel, label);
                                        setVisibilityIfDifferent(tvClassProgressLabel, View.VISIBLE);
                                    }
                                } else {
                                    setVisibilityIfDifferent(pbClassProgress, View.GONE);
                                    setVisibilityIfDifferent(tvClassProgressLabel, View.GONE);
                                }
                            } else {
                                setVisibilityIfDifferent(pbClassProgress, View.GONE);
                                setVisibilityIfDifferent(tvClassProgressLabel, View.GONE);
                            }
                        } catch (Exception e) {
                            setVisibilityIfDifferent(pbClassProgress, View.GONE);
                            setVisibilityIfDifferent(tvClassProgressLabel, View.GONE);
                        }
                    } else {
                        setVisibilityIfDifferent(pbClassProgress, View.GONE);
                        setVisibilityIfDifferent(tvClassProgressLabel, View.GONE);
                    }
                } else {
                    setVisibilityIfDifferent(pbClassProgress, View.GONE);
                    setVisibilityIfDifferent(tvClassProgressLabel, View.GONE);
                }
            }

            if (all.isEmpty() || isPaused) {
                tvCurrentClassName.setCompoundDrawablesWithIntrinsicBounds(
                        isPaused ? R.drawable.ic_schedule : R.drawable.ic_schedule_outline, 0, 0, 0);
                tvCurrentClassName.setCompoundDrawablePadding(16);

                // Aplicar tinte al icono para que coincida con el color de acento de Material 3
                int color = MaterialColors.getColor(tvCurrentClassName, R.attr.colorPrimary);
                TextViewCompat.setCompoundDrawableTintList(tvCurrentClassName, ColorStateList.valueOf(color));
            } else {
                tvCurrentClassName.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
                TextViewCompat.setCompoundDrawableTintList(tvCurrentClassName, null);
            }
        }

        // Manejo de visibilidad para estado vacío o pausado
        View vCurrentClassLabel = getView() != null ? getView().findViewById(R.id.tvCurrentClassLabel) : null;
        if (vCurrentClassLabel == null && getView() != null) vCurrentClassLabel = getView().findViewById(R.id.tvNowLabel);
        View vDividerSchedule = getView() != null ? getView().findViewById(R.id.dividerSchedule) : null;
        View vNextClassLabel = getView() != null ? getView().findViewById(R.id.tvNextClassLabel) : null;
        View vNextSectionLand = getView() != null ? getView().findViewById(R.id.llNextClassSmall) : null;

        if (all.isEmpty() || isPaused) {
            setVisibilityIfDifferent(vCurrentClassLabel, View.GONE);
            setVisibilityIfDifferent(vDividerSchedule, View.GONE);
            setVisibilityIfDifferent(vNextClassLabel, View.GONE);
            setVisibilityIfDifferent(vNextSectionLand, View.GONE);
            setVisibilityIfDifferent(tvCurrentClassTime, View.VISIBLE);
            setVisibilityIfDifferent(tvNextClassName, View.GONE);
            setVisibilityIfDifferent(tvNextClassTime, View.GONE);
        } else {
            setVisibilityIfDifferent(vCurrentClassLabel, View.VISIBLE);
            setVisibilityIfDifferent(vDividerSchedule, View.VISIBLE);
            setVisibilityIfDifferent(vNextClassLabel, View.VISIBLE);
            setVisibilityIfDifferent(vNextSectionLand, View.VISIBLE);
            setVisibilityIfDifferent(tvCurrentClassTime, View.VISIBLE);
            setVisibilityIfDifferent(tvNextClassName, View.VISIBLE);
            setVisibilityIfDifferent(tvNextClassTime, View.VISIBLE);
        }

        setTextIfDifferent(tvCurrentClassTime, currentTime);
        if (btnDiscardCurrentClass != null) {
            setVisibilityIfDifferent(btnDiscardCurrentClass, currentClassItem != null && currentSession != null ? View.VISIBLE : View.GONE);
            if (currentSession != null) {
                final ClassItem.SessionInfo finalCurrentInfo = new ClassItem.SessionInfo(currentSubject, currentSession);
                btnDiscardCurrentClass.setOnClickListener(v -> {
                    finalCurrentInfo.session.addDiscardedDate(todayDate);
                    StorageHelper.saveClasses(requireContext(), all);
                    loadScheduleStatus();
                    showStatusMessage(getString(R.string.msg_class_discarded_today), R.drawable.ic_check_circle, 2000);
                });
            }
        }

        if (btnDiscardNextLand != null) {
            setVisibilityIfDifferent(btnDiscardNextLand, nextSession != null ? View.VISIBLE : View.GONE);
            if (nextSession != null) {
                final ClassItem.ScheduleSession finalNextSession = nextSession;
                final String finalNextDate = nextSessionDate;
                final String finalNextName = nextName;
                btnDiscardNextLand.setOnClickListener(v -> {
                    finalNextSession.addDiscardedDate(finalNextDate);
                    StorageHelper.saveClasses(requireContext(), all);
                    loadScheduleStatus();
                    showStatusMessage(getString(R.string.msg_class_discarded_format, finalNextName), R.drawable.ic_check_circle, 2000);
                });
            }
        }

        if (tvNextClassName != null) {
            setTextIfDifferent(tvNextClassName, nextName);
            if (tvNextClassTeacher != null) {
                String teacher = nextSubject != null ? nextSubject.getTeacher() : null;
                if (teacher != null && !teacher.isEmpty()) {
                    setTextIfDifferent(tvNextClassTeacher, teacher);
                    setVisibilityIfDifferent(tvNextClassTeacher, View.VISIBLE);
                } else {
                    setVisibilityIfDifferent(tvNextClassTeacher, View.GONE);
                }
            }
            if (tvNextClassLocation != null) {
                String location = nextSession != null ? nextSession.getClassroom() : null;
                if (location == null || location.isEmpty()) {
                    location = nextSubject != null ? nextSubject.getBuilding() : null;
                }
                if (location != null && !location.isEmpty()) {
                    setTextIfDifferent(tvNextClassLocation, location);
                    setVisibilityIfDifferent(tvNextClassLocation, View.VISIBLE);
                } else {
                    setVisibilityIfDifferent(tvNextClassLocation, View.GONE);
                }
            }
        }
        setTextIfDifferent(tvNextClassTime, nextTime);
        setTextIfDifferent(tvPillCurrentClass, pillText);
        setTextIfDifferent(tvStickyPillTitle, stickyPillTitle);
        setTextIfDifferent(tvStickyPillSub, stickyPillSub);
        if (rvFullSchedulePreview != null) {
            List<ClassPreviewAdapter.PreviewInfo> previewList = todaySessions.stream()
                    .map(s -> new ClassPreviewAdapter.PreviewInfo(s.subject, s.session, todayDate))
                    .collect(Collectors.toList());

            if (classPreviewAdapter == null) {
                classPreviewAdapter = new ClassPreviewAdapter(previewList);
                rvFullSchedulePreview.setAdapter(classPreviewAdapter);
            } else {
                classPreviewAdapter.updateList(previewList);
            }
        }
    }



    private void showNoteBottomSheet(@Nullable final Note noteToEdit) {

        AddNoteBottomSheet bottomSheet = AddNoteBottomSheet.newInstance(noteToEdit);

        bottomSheet.setOnNoteSavedListener(this::loadRecentNotes);

        bottomSheet.show(getChildFragmentManager(), "AddNoteBottomSheet");

    }

    private void setTextIfDifferent(TextView tv, String text) {
        if (tv != null && !tv.getText().toString().equals(text != null ? text : "")) {
            tv.setText(text);
        }
    }

    private void setVisibilityIfDifferent(View v, int visibility) {
        if (v != null && v.getVisibility() != visibility) {
            v.setVisibility(visibility);
        }
    }

}