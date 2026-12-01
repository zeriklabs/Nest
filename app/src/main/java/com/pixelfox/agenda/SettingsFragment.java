package com.pixelfox.agenda;

import static android.app.Activity.RESULT_OK;

import android.Manifest;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.firebase.firestore.DocumentReference;
import com.pixelfox.agenda.utils.LocaleHelper;
import com.pixelfox.agenda.databinding.FragmentSettingsBinding;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

public class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;
    private SharedViewModel sharedViewModel;
    private SharedPreferences.OnSharedPreferenceChangeListener prefsListener;
    private FirebaseAuth mAuth;
    private GoogleSignInClient mGoogleSignInClient;
    private Dialog syncDialog;
    private LinearProgressIndicator syncProgressBar;
    private TextView tvSyncStatus;

    private static final String PREFS_NAME = "AgendaPrefs";
    private static final String USERNAME_KEY = "username";
    private static final String PROFILE_IMAGE_URI_KEY = "profile_image_uri";
    private static final String PHOTO_URL_KEY = "photoUrl";
    public static final String GOOGLE_CALENDAR_SYNC_KEY = "google_calendar_sync";
    public static final String DYNAMIC_COLORS_KEY = "dynamic_colors";
    public static final String APP_THEME_KEY = "app_theme";
    public static final String APP_LOCK_KEY = "app_lock";
    public static final String USE_BIOMETRIC_KEY = "use_biometric";
    public static final String CLASS_REMINDER_KEY = "class_reminder_enabled";
    public static final String CLASS_REMINDER_TIME_KEY = "class_reminder_time";

    private String backupJson = "";
    private int versionClickCount = 0;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickMedia =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    saveImage(uri);
                }
            });

    private final ActivityResultLauncher<String[]> importScheduleLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri != null) {
                    importScheduleFromUri(uri);
                }
            });

    private final ActivityResultLauncher<String> createDocumentLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"),
            uri -> {
                if (uri != null) {
                    writeBackupToFile(uri);
                }
            });

    private final ActivityResultLauncher<String[]> openDocumentLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            this::restoreBackup
    );

    private final ActivityResultLauncher<String[]> requestCalendarPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean readGranted = result.getOrDefault(Manifest.permission.READ_CALENDAR, false);
                Boolean writeGranted = result.getOrDefault(Manifest.permission.WRITE_CALENDAR, false);
                if (readGranted && writeGranted) {
                    setGoogleSyncEnabled(true);
                    updateCalendarSelectionUI();
                    showCalendarSelectionDialog();
                } else {
                    binding.switchGoogleSync.setChecked(false);
                    Toast.makeText(requireContext(), R.string.msg_calendar_permission_needed, Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Intent> googleSignInLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                // Rehabilitar botón
                if (binding != null) binding.btnGoogleLogin.setEnabled(true);

                if (result.getResultCode() == RESULT_OK) {
                    Intent data = result.getData();
                    Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
                    try {
                        GoogleSignInAccount account = task.getResult(ApiException.class);
                        // Mostrar diálogo después de elegir cuenta
                        showSyncDialog();
                        updateSyncStatus(getString(R.string.status_preparing_app), 10);
                        firebaseAuthWithGoogle(account.getIdToken());
                    } catch (ApiException e) {
                        if (syncDialog != null) syncDialog.dismiss();
                        Log.w("SettingsFragment", "Google sign in failed", e);
                        int statusCode = e.getStatusCode();
                        String message = getString(R.string.error_google_sign_in);
                        if (statusCode == 7) {
                            message = getString(R.string.error_network_sign_in);
                        }
                        new MaterialAlertDialogBuilder(requireContext())
                                .setTitle(R.string.offline_warning_title)
                                .setMessage(message)
                                .setPositiveButton(R.string.btn_ok, (dialog, which) -> dialog.dismiss())
                                .show();
                    }
                } else {
                    if (syncDialog != null) syncDialog.dismiss();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super. onViewCreated(view, savedInstanceState);

        mAuth = FirebaseAuth.getInstance();
        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        setupGoogleSignIn();
        updateUI(mAuth.getCurrentUser());

        setupPrefsListener();

        binding.btnEditUsername.setOnClickListener(v -> showEditNameDialog());
        binding.btnGoogleLogin.setOnClickListener(v -> {
            if (!isNetworkAvailable()) {
                Toast.makeText(requireContext(), R.string.error_no_internet, Toast.LENGTH_SHORT).show();
                return;
            }
            signInWithGoogle();
        });
        binding.btnLogout.setOnClickListener(v -> showLogoutConfirmation());
        
        binding.btnImportSchedule.setOnClickListener(v -> {
            importScheduleLauncher.launch(new String[]{"application/json"});
        });

        binding.btnBackup.setOnClickListener(v -> createBackup());
        binding.btnRestore.setOnClickListener(v -> openDocumentLauncher.launch(new String[]{"application/json"}));

        binding.btnAppInfo.setOnClickListener(v -> showAppInfoDialog());
        binding.btnShareApp.setOnClickListener(v -> shareAppInvite());
        binding.btnTips.setOnClickListener(v -> startActivity(new Intent(requireContext(), TipsActivity.class)));

        setupPersonalization();
        setupSecurity();
        setupNotificationSettings();
        setupThemeSelection();
        setupLanguageSelection();
        setupGoogleSyncSwitch();
        updateCalendarSelectionUI();
        
        binding.btnSelectCalendar.setOnClickListener(v -> showCalendarSelectionDialog());
    }

    private void setupNotificationSettings() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean isEnabled = prefs.getBoolean(SettingsActivity.CLASS_REMINDER_KEY, true);
        int reminderTime = prefs.getInt(SettingsActivity.CLASS_REMINDER_TIME_KEY, 15);

        binding.switchClassReminder.setChecked(isEnabled);
        updateReminderTimeUI(isEnabled, reminderTime);

        binding.switchClassReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(SettingsActivity.CLASS_REMINDER_KEY, isChecked).apply();
            updateReminderTimeUI(isChecked, prefs.getInt(SettingsActivity.CLASS_REMINDER_TIME_KEY, 15));
            new ScheduleAlarmHelper(requireContext()).scheduleAllClassAlarms();
        });

        binding.btnReminderTime.setOnClickListener(v -> showReminderTimeDialog());
        setupFullScreenAlarmsOption();
    }

    private void setupFullScreenAlarmsOption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            binding.dividerFullScreenAlarms.setVisibility(View.VISIBLE);
            binding.btnFullScreenAlarms.setVisibility(View.VISIBLE);
            binding.btnFullScreenAlarms.setOnClickListener(v ->
                    NotificationHelper.openFullScreenIntentSettings(requireContext()));
            updateFullScreenAlarmsUI();
        }
    }

    private void updateFullScreenAlarmsUI() {
        if (binding != null && isAdded() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            boolean granted = NotificationHelper.canUseFullScreenIntent(requireContext());
            binding.tvFullScreenAlarmsDesc.setText(granted
                    ? R.string.settings_full_screen_alarms_enabled
                    : R.string.settings_full_screen_alarms_disabled);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateFullScreenAlarmsUI();
    }

    private void updateReminderTimeUI(boolean isEnabled, int minutes) {
        binding.dividerReminderTime.setVisibility(isEnabled ? View.VISIBLE : View.GONE);
        binding.btnReminderTime.setVisibility(isEnabled ? View.VISIBLE : View.GONE);
        binding.tvReminderTimeDesc.setText(getString(R.string.settings_reminder_time_desc, minutes));
    }

    private void showReminderTimeDialog() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int currentTime = prefs.getInt(SettingsActivity.CLASS_REMINDER_TIME_KEY, 15);

        Integer[] values = {5, 10, 15, 20, 30};
        String[] options = new String[values.length];
        int checkedItem = 2; // Default 15

        for (int i = 0; i < values.length; i++) {
            options[i] = getString(R.string.minutes_format, values[i]);
            if (values[i] == currentTime) checkedItem = i;
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_reminder_time)
                .setSingleChoiceItems(options, checkedItem, (dialog, which) -> {
                    int selectedTime = values[which];
                    prefs.edit().putInt(SettingsActivity.CLASS_REMINDER_TIME_KEY, selectedTime).apply();
                    updateReminderTimeUI(true, selectedTime);
                    new ScheduleAlarmHelper(requireContext()).scheduleAllClassAlarms();
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void setupSecurity() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        
        boolean isLockEnabled = prefs.getBoolean(APP_LOCK_KEY, false);
        binding.switchAppLock.setChecked(isLockEnabled);
        
        updateBiometricVisibility(isLockEnabled);

        binding.switchAppLock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(APP_LOCK_KEY, isChecked).apply();
            updateBiometricVisibility(isChecked);
        });

        binding.switchBiometric.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(USE_BIOMETRIC_KEY, isChecked).apply();
        });
    }

    private void updateBiometricVisibility(boolean isLockEnabled) {
        if (!isLockEnabled) {
            binding.dividerBiometric.setVisibility(View.GONE);
            binding.layoutBiometric.setVisibility(View.GONE);
            return;
        }

        BiometricManager biometricManager = BiometricManager.from(requireContext());
        int canAuthenticate = biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        
        if (canAuthenticate == BiometricManager.BIOMETRIC_SUCCESS) {
            binding.dividerBiometric.setVisibility(View.VISIBLE);
            binding.layoutBiometric.setVisibility(View.VISIBLE);
            
            SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            binding.switchBiometric.setChecked(prefs.getBoolean(USE_BIOMETRIC_KEY, true));
        } else {
            binding.dividerBiometric.setVisibility(View.GONE);
            binding.layoutBiometric.setVisibility(View.GONE);
            // Si no hay biometría, nos aseguramos que esté desactivado en prefs
            SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(USE_BIOMETRIC_KEY, false).apply();
        }
    }

    private void setupLanguageSelection() {
        binding.btnSelectLanguage.setOnClickListener(v -> showLanguageSelectionDialog());
    }

    private void setupThemeSelection() {
        binding.btnSelectTheme.setOnClickListener(v -> showThemeSelectionDialog());
    }

    private void updateThemeUI() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int themeMode = prefs.getInt(APP_THEME_KEY, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        
        String themeText;
        if (themeMode == AppCompatDelegate.MODE_NIGHT_NO) {
            themeText = getString(R.string.theme_light);
        } else if (themeMode == AppCompatDelegate.MODE_NIGHT_YES) {
            themeText = getString(R.string.theme_dark);
        } else {
            themeText = getString(R.string.theme_system);
        }
        binding.tvSelectedTheme.setText(themeText);
    }

    private void showThemeSelectionDialog() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int currentTheme = prefs.getInt(APP_THEME_KEY, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        
        String[] options = {
            getString(R.string.theme_system),
            getString(R.string.theme_light),
            getString(R.string.theme_dark)
        };
        
        int checkedItem;
        if (currentTheme == AppCompatDelegate.MODE_NIGHT_NO) checkedItem = 1;
        else if (currentTheme == AppCompatDelegate.MODE_NIGHT_YES) checkedItem = 2;
        else checkedItem = 0;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_theme)
                .setSingleChoiceItems(options, checkedItem, (dialog, which) -> {
                    int selectedMode;
                    if (which == 1) selectedMode = AppCompatDelegate.MODE_NIGHT_NO;
                    else if (which == 2) selectedMode = AppCompatDelegate.MODE_NIGHT_YES;
                    else selectedMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
                    
                    if (selectedMode != currentTheme) {
                        prefs.edit().putInt(APP_THEME_KEY, selectedMode).apply();
                        AppCompatDelegate.setDefaultNightMode(selectedMode);
                        updateThemeUI();
                    }
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void updateLanguageUI() {
        LocaleListCompat currentLocales = AppCompatDelegate.getApplicationLocales();
        if (currentLocales.isEmpty()) {
            binding.tvSelectedLanguage.setText(R.string.language_system);
        } else {
            String tag = currentLocales.toLanguageTags();
            if (tag.startsWith("es")) {
                binding.tvSelectedLanguage.setText(R.string.language_es);
            } else if (tag.startsWith("en")) {
                binding.tvSelectedLanguage.setText(R.string.language_en);
            } else {
                binding.tvSelectedLanguage.setText(R.string.language_system);
            }
        }
    }

    private void showLanguageSelectionDialog() {
        String[] languages = {
                getString(R.string.language_system),
                getString(R.string.language_es),
                getString(R.string.language_en)
        };

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_select_language_title)
                .setItems(languages, (dialog, which) -> {
                    LocaleListCompat appLocale;
                    switch (which) {
                        case 1: // ES
                            appLocale = LocaleListCompat.forLanguageTags("es");
                            break;
                        case 2: // EN
                            appLocale = LocaleListCompat.forLanguageTags("en");
                            break;
                        default: // System
                            appLocale = LocaleListCompat.getEmptyLocaleList();
                            break;
                    }
                    AppCompatDelegate.setApplicationLocales(appLocale);
                    // Forzar actualización del Locale default para SimpleDateFormat
                    Locale.setDefault(LocaleHelper.getAppLocale(requireContext()));
                    updateLanguageUI();
                })
                .show();
    }

    private void setupPersonalization() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        
        updateLanguageUI();
        updateThemeUI();
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            boolean isDynamicEnabled = prefs.getBoolean(DYNAMIC_COLORS_KEY, true);
            binding.switchDynamicColors.setChecked(isDynamicEnabled);
            binding.switchDynamicColors.setEnabled(true);

            binding.switchDynamicColors.setOnCheckedChangeListener((buttonView, isChecked) -> {
                prefs.edit().putBoolean(DYNAMIC_COLORS_KEY, isChecked).apply();
                
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.settings_restart_title)
                        .setMessage(R.string.settings_restart_msg)
                        .setPositiveButton(R.string.btn_restart_now, (dialog, which) -> {
                            Intent intent = requireContext().getPackageManager().getLaunchIntentForPackage(requireContext().getPackageName());
                            if (intent != null) {
                                startActivity(Intent.makeRestartActivityTask(intent.getComponent()));
                                Runtime.getRuntime().exit(0);
                            }
                        })
                        .setNegativeButton("Más tarde", null)
                        .show();
            });
        } else {
            // Android < 12: Bloqueo total del switch
            binding.switchDynamicColors.setChecked(false);
            binding.switchDynamicColors.setEnabled(false);
            prefs.edit().putBoolean(DYNAMIC_COLORS_KEY, false).apply();
            
            // Opcional: Ocultar la descripción o cambiarla para informar al usuario
            binding.switchDynamicColors.setAlpha(0.5f);
        }
    }

    private void resetTour() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Reiniciar Recorrido")
                .setMessage("¿Quieres volver a ver los mensajes de ayuda en cada sección de la app?")
                .setPositiveButton("Reiniciar", (dialog, which) -> {
                    SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    prefs.edit()
                            .putBoolean("tour_shown", false)
                            .putBoolean("tour_home_shown", false)
                            .putBoolean("tour_tasks_shown", false)
                            .putBoolean("tour_schedule_shown", false)
                            .putBoolean("tour_notes_shown", false)
                            .putBoolean("tour_groups_shown", false)
                            .apply();
                    
                    Toast.makeText(requireContext(), "Recorrido reiniciado. Reiniciando app...", Toast.LENGTH_SHORT).show();
                    
                    // Reiniciar la app para que el tour empiece desde el principio
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (isAdded()) {
                            Intent intent = requireContext().getPackageManager().getLaunchIntentForPackage(requireContext().getPackageName());
                            if (intent != null) {
                                startActivity(Intent.makeRestartActivityTask(intent.getComponent()));
                                Runtime.getRuntime().exit(0);
                            }
                        }
                    }, 500);
                })
                .setNegativeButton("Ahora no", null)
                .show();
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager connectivityManager = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo activeNetworkInfo = connectivityManager.getActiveNetworkInfo();
        return activeNetworkInfo != null && activeNetworkInfo.isConnected();
    }

    private void showSyncDialog() {
        syncDialog = new Dialog(requireContext());
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_restore_progress, null);
        syncDialog.setContentView(view);
        syncDialog.setCancelable(false);
        if (syncDialog.getWindow() != null) {
            syncDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        
        syncProgressBar = view.findViewById(R.id.restore_progress_bar);
        tvSyncStatus = view.findViewById(R.id.tv_restore_status);
        TextView tvTitle = view.findViewById(R.id.tv_restore_title);
        if (tvTitle != null) tvTitle.setText(R.string.status_syncing_account);
        
        StorageHelper.startJumpingDots(view);
        
        syncDialog.show();
    }

    private void updateSyncStatus(String status, int progress) {
        if (tvSyncStatus != null) tvSyncStatus.setText(status);
        if (syncProgressBar != null) syncProgressBar.setProgress(progress);
    }

    private void setupGoogleSyncSwitch() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean isEnabled = prefs.getBoolean(GOOGLE_CALENDAR_SYNC_KEY, false);
        binding.switchGoogleSync.setChecked(isEnabled);

        binding.switchGoogleSync.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                if (checkCalendarPermissions()) {
                    setGoogleSyncEnabled(true);
                    updateCalendarSelectionUI();
                    showCalendarSelectionDialog();
                } else {
                    requestCalendarPermissionsLauncher.launch(new String[]{
                            Manifest.permission.READ_CALENDAR,
                            Manifest.permission.WRITE_CALENDAR
                    });
                }
            } else {
                setGoogleSyncEnabled(false);
                updateCalendarSelectionUI();
            }
        });
    }

    private boolean checkCalendarPermissions() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
               ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    private void setGoogleSyncEnabled(boolean enabled) {
        SharedPreferences.Editor editor = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putBoolean(GOOGLE_CALENDAR_SYNC_KEY, enabled);
        editor.apply();
    }

    private void updateCalendarSelectionUI() {
        if (binding == null) return;
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean isEnabled = prefs.getBoolean(GOOGLE_CALENDAR_SYNC_KEY, false);

        binding.cardCalendarSelection.setVisibility(isEnabled ? View.VISIBLE : View.GONE);

        if (isEnabled) {
            long selectedId = prefs.getLong(CalendarSyncHelper.SELECTED_CALENDAR_ID_KEY, -1);
            String name = null;
            if (selectedId != -1) {
                name = CalendarSyncHelper.getCalendarName(requireContext(), selectedId);
            }

            if (name == null) {
                binding.tvSelectedCalendarName.setText(R.string.calendar_default);
            } else {
                binding.tvSelectedCalendarName.setText(name);
            }
        }
    }

    private void showCalendarSelectionDialog() {
        List<CalendarSyncHelper.CalendarInfo> calendars = CalendarSyncHelper.getAvailableCalendars(requireContext());
        if (calendars.isEmpty()) {
            Toast.makeText(requireContext(), "No se encontraron calendarios", Toast.LENGTH_SHORT).show();
            return;
        }

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long currentSelectedId = prefs.getLong(CalendarSyncHelper.SELECTED_CALENDAR_ID_KEY, -1);
        
        CalendarSelectorAdapter adapter = new CalendarSelectorAdapter(requireContext(), calendars, currentSelectedId);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_select_calendar_title)
                .setAdapter(adapter, (dialog, which) -> {
                    CalendarSyncHelper.CalendarInfo selected = adapter.getCalendarInfo(which);
                    if (selected != null) {
                        prefs.edit().putLong(CalendarSyncHelper.SELECTED_CALENDAR_ID_KEY, selected.id).apply();
                        updateCalendarSelectionUI();

                        String syncMessage = (selected.name != null && !selected.name.trim().isEmpty())
                                ? getString(R.string.msg_sync_enabled_format, selected.name)
                                : getString(R.string.msg_sync_enabled);
                        Toast.makeText(requireContext(), syncMessage, Toast.LENGTH_SHORT).show();

                        // Re-sincronizar recordatorios al cambiar de calendario
                        resyncAllReminders();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void resyncAllReminders() {
        List<Reminder> reminders = StorageHelper.loadTasks(requireContext());
        int count = 0;
        for (Reminder r : reminders) {
            if (!r.isCompleted()) {
                // Eliminar del calendario anterior si existe
                if (r.getGoogleCalendarEventId() != null) {
                    CalendarSyncHelper.deleteReminderFromCalendar(requireContext(), r);
                    r.setGoogleCalendarEventId(null);
                }
                // Sincronizar en el nuevo calendario
                long eventId = CalendarSyncHelper.syncReminderToCalendar(requireContext(), r);
                if (eventId != -1) {
                    r.setGoogleCalendarEventId(eventId);
                    count++;
                }
            }
        }
        if (count > 0) {
            StorageHelper.saveTasks(requireContext(), reminders);
            Toast.makeText(requireContext(), getString(R.string.msg_reminders_synced_format, count), Toast.LENGTH_SHORT).show();
        }
    }

    private void setupGoogleSignIn() {
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .build();

        mGoogleSignInClient = GoogleSignIn.getClient(requireContext().getApplicationContext(), gso);
        mGoogleSignInClient.silentSignIn();
    }

    private void signInWithGoogle() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(StorageHelper.TOUR_SHOWN_KEY, false)) {
            Toast.makeText(requireContext(), R.string.error_complete_tour, Toast.LENGTH_LONG).show();
            return;
        }

        if (!isNetworkAvailable()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.offline_warning_title)
                    .setMessage(R.string.error_no_internet_sign_in)
                    .setPositiveButton(R.string.btn_ok, (dialog, which) -> dialog.dismiss())
                    .show();
            return;
        }

        // Feedback visual inmediato (solo deshabilitar botón)
        binding.btnGoogleLogin.setEnabled(false);

        Intent signInIntent = mGoogleSignInClient.getSignInIntent();
        googleSignInLauncher.launch(signInIntent);
    }

    private void firebaseAuthWithGoogle(String idToken) {
        showSyncDialog();
        updateSyncStatus(getString(R.string.status_authenticating), 20);

        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        mAuth.signInWithCredential(credential)
                .addOnCompleteListener(requireActivity(), task -> {
                    if (task.isSuccessful()) {
                        FirebaseUser user = mAuth.getCurrentUser();
                        if (user != null) {
                            // Crear el documento base INMEDIATAMENTE para evitar cuentas fantasma
                            String name = user.getDisplayName() != null ? user.getDisplayName() : "Zerik";
                            String photoUrl = user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : "";
                            StorageHelper.updateUserProfileInCloud(name, user.getEmail(), photoUrl);
                            
                            checkCloudDataAndReconcile(user);
                        }
                    } else {
                        if (syncDialog != null) syncDialog.dismiss();
                        Toast.makeText(requireContext(), R.string.error_auth_failed, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void checkCloudDataAndReconcile(FirebaseUser user) {
        updateSyncStatus(getString(R.string.status_searching_cloud_data), 40);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userDoc = db.collection("users").document(user.getUid());

        Task<DocumentSnapshot> userTask = userDoc.get();
        Task<QuerySnapshot> remindersTask = userDoc.collection("reminders").limit(1).get();
        Task<QuerySnapshot> notesTask = userDoc.collection("notes").limit(1).get();
        Task<QuerySnapshot> scheduleTask = userDoc.collection("schedule").limit(1).get();

        Tasks.whenAllComplete(userTask, remindersTask, notesTask, scheduleTask).addOnCompleteListener(requireActivity(), all -> {
            if (userTask.isSuccessful()) {
                DocumentSnapshot document = userTask.getResult();
                boolean hasLegacyData = document != null && document.exists() &&
                                     (document.contains("reminders") || document.contains("notes") || document.contains("schedule"));
                
                boolean hasReminders = remindersTask.isSuccessful() && remindersTask.getResult() != null && !remindersTask.getResult().isEmpty();
                boolean hasNotes = notesTask.isSuccessful() && notesTask.getResult() != null && !notesTask.getResult().isEmpty();
                boolean hasSchedule = scheduleTask.isSuccessful() && scheduleTask.getResult() != null && !scheduleTask.getResult().isEmpty();

                boolean hasSubData = hasReminders || hasNotes || hasSchedule;
                boolean hasCloudData = hasLegacyData || hasSubData;
                boolean hasLocalData = StorageHelper.hasLocalData(requireContext());

                if (hasCloudData && hasLocalData) {
                    showSyncDialog();
                    mergeDataAndSync(user, document);
                } else if (hasCloudData) {
                    downloadCloudData(document, user);
                } else if (hasLocalData) {
                    uploadLocalData(user);
                } else {
                    finishSync(user, null);
                }
            } else {
                finishSync(user, null);
            }
        });
    }


    private void downloadCloudData(DocumentSnapshot doc, FirebaseUser user) {
        updateSyncStatus(getString(R.string.status_downloading), 70);
        StorageHelper.isRestoring = true;

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userDoc = db.collection("users").document(user.getUid());

        Task<DocumentSnapshot> toursTask = userDoc.collection("tours").document("status").get();
        Task<QuerySnapshot> remindersTask = userDoc.collection("reminders").get();
        Task<QuerySnapshot> notesTask = userDoc.collection("notes").get();
        Task<QuerySnapshot> scheduleTask = userDoc.collection("schedule").get();

        Tasks.whenAllComplete(toursTask, remindersTask, notesTask, scheduleTask).addOnCompleteListener(requireActivity(), all -> {
            if (toursTask.isSuccessful() && toursTask.getResult() != null && toursTask.getResult().exists()) {
                StorageHelper.syncTourStatusFromCloud(requireContext(), toursTask.getResult());
            } else {
                StorageHelper.syncTourStatusFromCloud(requireContext(), doc);
            }

            Map<String, Object> data = doc.getData();
            if (data != null) {
                try {
                    Gson gson = new Gson();
                    if (data.containsKey("reminders") && data.get("reminders") instanceof List) {
                        List<Reminder> cloudTasks = gson.fromJson(gson.toJson(data.get("reminders")), new TypeToken<ArrayList<Reminder>>(){}.getType());
                        StorageHelper.saveTasksLocally(requireContext(), cloudTasks);
                    }
                    if (data.containsKey("notes") && data.get("notes") instanceof List) {
                        List<Note> cloudNotes = gson.fromJson(gson.toJson(data.get("notes")), new TypeToken<ArrayList<Note>>(){}.getType());
                        StorageHelper.saveNotesLocally(requireContext(), cloudNotes);
                    }
                    if (data.containsKey("schedule") && data.get("schedule") instanceof List) {
                        List<ClassItem> cloudClasses = gson.fromJson(gson.toJson(data.get("schedule")), new TypeToken<ArrayList<ClassItem>>(){}.getType());
                        StorageHelper.saveClassesLocally(requireContext(), cloudClasses);
                    }
                } catch (Exception e) {
                    Log.e("SettingsFragment", "Legacy parse error", e);
                }
            }

            if (remindersTask.isSuccessful() && remindersTask.getResult() != null && !remindersTask.getResult().isEmpty()) {
                StorageHelper.saveTasksLocally(requireContext(), remindersTask.getResult().toObjects(Reminder.class));
            }
            if (notesTask.isSuccessful() && notesTask.getResult() != null && !notesTask.getResult().isEmpty()) {
                StorageHelper.saveNotesLocally(requireContext(), notesTask.getResult().toObjects(Note.class));
            }
            if (scheduleTask.isSuccessful() && scheduleTask.getResult() != null && !scheduleTask.getResult().isEmpty()) {
                StorageHelper.saveClassesLocally(requireContext(), scheduleTask.getResult().toObjects(ClassItem.class));
            }
            StorageHelper.isRestoring = false;
            String cloudName = doc.getString("username");
            finishSync(user, cloudName);
        });
    }

    private void uploadLocalData(FirebaseUser user) {
        updateSyncStatus(getString(R.string.status_uploading), 70);
        StorageHelper.saveTasks(requireContext(), StorageHelper.loadTasks(requireContext()));
        StorageHelper.saveNotes(requireContext(), StorageHelper.loadNotes(requireContext()));
        StorageHelper.saveClasses(requireContext(), StorageHelper.loadClasses(requireContext()));
        finishSync(user, null);
    }

    private void mergeDataAndSync(FirebaseUser user, DocumentSnapshot doc) {
        updateSyncStatus(getString(R.string.status_merging), 70);
        
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userDoc = db.collection("users").document(user.getUid());

        Task<QuerySnapshot> remindersTask = userDoc.collection("reminders").get();
        Task<QuerySnapshot> notesTask = userDoc.collection("notes").get();
        Task<QuerySnapshot> scheduleTask = userDoc.collection("schedule").get();
        Task<DocumentSnapshot> toursTask = userDoc.collection("tours").document("status").get();

        Tasks.whenAllComplete(remindersTask, notesTask, scheduleTask, toursTask).addOnCompleteListener(requireActivity(), all -> {
            List<Reminder> subReminders = remindersTask.isSuccessful() && remindersTask.getResult() != null ? remindersTask.getResult().toObjects(Reminder.class) : new ArrayList<>();
            List<Note> subNotes = notesTask.isSuccessful() && notesTask.getResult() != null ? notesTask.getResult().toObjects(Note.class) : new ArrayList<>();
            List<ClassItem> subSchedule = scheduleTask.isSuccessful() && scheduleTask.getResult() != null ? scheduleTask.getResult().toObjects(ClassItem.class) : new ArrayList<>();

            // Legacy Data
            Map<String, Object> data = doc.getData();
            List<Reminder> legacyReminders = new ArrayList<>();
            List<Note> legacyNotes = new ArrayList<>();
            List<ClassItem> legacySchedule = new ArrayList<>();

            if (data != null) {
                try {
                    Gson gson = new Gson();
                    if (data.containsKey("reminders") && data.get("reminders") instanceof List) {
                        legacyReminders = gson.fromJson(gson.toJson(data.get("reminders")), new TypeToken<ArrayList<Reminder>>(){}.getType());
                    }
                    if (data.containsKey("notes") && data.get("notes") instanceof List) {
                        legacyNotes = gson.fromJson(gson.toJson(data.get("notes")), new TypeToken<ArrayList<Note>>(){}.getType());
                    }
                    if (data.containsKey("schedule") && data.get("schedule") instanceof List) {
                        legacySchedule = gson.fromJson(gson.toJson(data.get("schedule")), new TypeToken<ArrayList<ClassItem>>(){}.getType());
                    }
                } catch (Exception ignored) {}
            }

            subReminders.addAll(legacyReminders);
            subNotes.addAll(legacyNotes);
            subSchedule.addAll(legacySchedule);

            if (toursTask.isSuccessful() && toursTask.getResult() != null && toursTask.getResult().exists()) {
                StorageHelper.syncTourStatusFromCloud(requireContext(), toursTask.getResult());
            } else {
                StorageHelper.syncTourStatusFromCloud(requireContext(), doc);
            }

            StorageHelper.combineLocalWithCloud(requireContext(), subReminders, subNotes, subSchedule, doc.getString("PauseUntil"));
            
            String cloudName = doc.getString("username");
            finishSync(user, cloudName);
        });
    }

    private void finishSync(FirebaseUser user, String customName) {
        updateSyncStatus(getString(R.string.status_finishing), 90);
        
        String finalName = (customName != null && !customName.isEmpty()) ? customName : user.getDisplayName();
        
        SharedPreferences.Editor editor = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putString(USERNAME_KEY, finalName);
        editor.putString(PHOTO_URL_KEY, user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : "");
        editor.apply();

        // Sincronizar perfil con Firestore (incluyendo email)
        StorageHelper.updateUserProfileInCloud(finalName, user.getEmail(),
                user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : "");
        
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (syncDialog != null) syncDialog.dismiss();
            updateUI(user);
            Toast.makeText(requireContext(), getString(R.string.msg_welcome_format, finalName), Toast.LENGTH_SHORT).show();

            // Reiniciar la app para aplicar cambios de tour y sincronización
            Intent intent = requireContext().getPackageManager().getLaunchIntentForPackage(requireContext().getPackageName());
            if (intent != null) {
                startActivity(Intent.makeRestartActivityTask(intent.getComponent()));
                Runtime.getRuntime().exit(0);
            }
        }, 1000);
    }

    private void showLogoutConfirmation() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_logout_title)
                .setMessage(R.string.dialog_logout_msg)
                .setPositiveButton(R.string.btn_logout, (dialog, which) -> signOut())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void signOut() {
        // 1. Bloquear cualquier escritura local inmediata
        StorageHelper.isRestoring = true;

        // 2. Cerrar sesión en Google
        mGoogleSignInClient.signOut().addOnCompleteListener(requireActivity(), task -> {
            // Cancelar alarmas antes de borrar datos
            cancelAllAlarms();
            
            // 3. Cerrar en Firebase
            mAuth.signOut();
            
            // 4. Limpiar TODO lo local (incluye caché en memoria y SharedPreferences síncronas)
            StorageHelper.clearLocalData(requireContext());
            
            Toast.makeText(requireContext(), R.string.msg_logout_success, Toast.LENGTH_SHORT).show();
            
            // 5. Reinicio total del proceso
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (isAdded()) {
                    Intent intent = new Intent(requireContext(), WelcomeActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    Runtime.getRuntime().exit(0);
                }
            }, 500);
        });
    }

    private void cancelAllAlarms() {
        Context context = getContext();
        if (context == null) return;
        
        // Cancelar alarmas de horario
        new ScheduleAlarmHelper(context).cancelAllClassAlarms();
        
        // Cancelar alarmas de recordatorios
        AlarmHelper alarmHelper = new AlarmHelper(context);
        List<Reminder> reminders = StorageHelper.loadTasks(context);
        for (Reminder r : reminders) {
            alarmHelper.cancelAlarm(r);
        }
    }

    private void updateUI(FirebaseUser user) {
        loadUsername();
        if (user != null) {
            binding.tvEmail.setText(user.getEmail());
            binding.tvEmail.setVisibility(View.VISIBLE);
            binding.btnGoogleLogin.setVisibility(View.GONE);
            binding.btnLogout.setVisibility(View.VISIBLE);
        } else {
            binding.tvEmail.setVisibility(View.GONE);
            binding.btnGoogleLogin.setVisibility(View.VISIBLE);
            binding.btnLogout.setVisibility(View.GONE);
        }
        loadProfileImage();
    }

    private void showEditNameDialog() {
        final Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_edit_username);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        TextInputEditText etName = dialog.findViewById(R.id.etEditUsername);
        MaterialButton btnSave = dialog.findViewById(R.id.btn_save);
        MaterialButton btnCancel = dialog.findViewById(R.id.btn_cancel);

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String currentName = prefs.getString(USERNAME_KEY, getString(R.string.default_username));
        etName.setText(currentName);
        etName.selectAll();

        btnSave.setOnClickListener(v -> {
            String newName = etName.getText().toString().trim();
            if (!newName.isEmpty()) {
                SharedPreferences.Editor editor = prefs.edit();
                editor.putString(USERNAME_KEY, newName);
                editor.apply();

                FirebaseUser user = mAuth.getCurrentUser();
                if (user != null) {
                    String photoUrl = prefs.getString(PHOTO_URL_KEY, "");
                    StorageHelper.updateUserProfileInCloud(newName, user.getEmail(), photoUrl);
                }

                binding.tvUsername.setText(newName);
                Toast.makeText(requireContext(), R.string.msg_name_updated, Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            } else {
                Toast.makeText(requireContext(), R.string.error_empty_name, Toast.LENGTH_SHORT).show();
            }
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
        if (dialog.getWindow() != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.9);
            // Permitimos que la ventana sea más alta para que no se vea empalmada
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    private void shareAppInvite() {
        String appPackageName = requireContext().getPackageName();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String referrerParam = (user != null && user.getUid() != null) ? "&referrer=ref_" + user.getUid() : "";
        String playStoreUrl = "https://play.google.com/store/apps/details?id=" + appPackageName + referrerParam;
        String inviteMessage = getString(R.string.share_invite_message, playStoreUrl);

        Intent sendIntent = new Intent();
        sendIntent.setAction(Intent.ACTION_SEND);
        sendIntent.putExtra(Intent.EXTRA_TEXT, inviteMessage);
        sendIntent.setType("text/plain");

        Intent shareIntent = Intent.createChooser(sendIntent, getString(R.string.share_invite_title));
        startActivity(shareIntent);
    }

    private void showAppInfoDialog() {
        final Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_app_info);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        // Version dynamic
        TextView tvVersion = dialog.findViewById(R.id.tv_version);
        try {
            PackageInfo pInfo = requireContext().getPackageManager().getPackageInfo(requireContext().getPackageName(), 0);
            String version = pInfo.versionName;
            tvVersion.setText(getString(R.string.version_label, version));
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
            tvVersion.setText(R.string.error_unknown_version);
        }

        // Novedades (Navegación interna)
        View layoutMainInfo = dialog.findViewById(R.id.layout_main_info);
        View layoutWhatsNew = dialog.findViewById(R.id.layout_whats_new_view);
        View btnShowWhatsNew = dialog.findViewById(R.id.layout_whats_new_header);
        TextView tvNewsText = dialog.findViewById(R.id.tv_news_text);
        View btnBackInfo = dialog.findViewById(R.id.btn_back_info);
        View btnCloseWhatsNew = dialog.findViewById(R.id.btn_close_whats_new);

        if (tvNewsText != null) {
            tvNewsText.setText(readRawResource(R.raw.whats_new));
        }

        if (btnShowWhatsNew != null) {
            btnShowWhatsNew.setOnClickListener(v -> {
                layoutMainInfo.setVisibility(View.GONE);
                layoutWhatsNew.setVisibility(View.VISIBLE);
            });
        }

        View.OnClickListener goBack = v -> {
            layoutWhatsNew.setVisibility(View.GONE);
            layoutMainInfo.setVisibility(View.VISIBLE);
        };

        if (btnBackInfo != null) btnBackInfo.setOnClickListener(goBack);
        if (btnCloseWhatsNew != null) btnCloseWhatsNew.setOnClickListener(goBack);

        // Soporte (Email)
        dialog.findViewById(R.id.layout_support).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_SENDTO);
            intent.setData(Uri.parse("mailto:"));
            intent.putExtra(Intent.EXTRA_EMAIL, new String[]{getString(R.string.app_info_support_email)});
            intent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.support_email_subject));
            try {
                startActivity(Intent.createChooser(intent, getString(R.string.chooser_send_email)));
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.error_no_email_app, Toast.LENGTH_SHORT).show();
            }
        });

        // Reiniciar Recorrido
        dialog.findViewById(R.id.layout_reset_tour).setOnClickListener(v -> {
            dialog.dismiss();
            resetTour();
        });

        // Términos y Privacidad
        dialog.findViewById(R.id.tv_terms).setOnClickListener(v -> openUrl("https://github.com/zeriklabs/Nest/blob/main/T%C3%A9rminos%20y%20condiciones.md"));
        dialog.findViewById(R.id.tv_privacy).setOnClickListener(v -> openUrl("https://github.com/zeriklabs/Nest/blob/main/Pol%C3%ADtica%20de%20Privacidad.md"));

        MaterialButton btnAccept = dialog.findViewById(R.id.btn_dialog_accept);
        btnAccept.setOnClickListener(v1 -> dialog.dismiss());

        tvVersion.setOnClickListener(v2 -> {
            versionClickCount++;
            if (versionClickCount == 8) {
                versionClickCount = 0;
                SnakeGameDialog snakeGameDialog = new SnakeGameDialog();
                snakeGameDialog.show(getParentFragmentManager(), "SnakeGameDialog");
            }
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.9);
            // Permitimos que la ventana sea más alta para que no se vea empalmada
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    private String readRawResource(int resId) {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = getResources().openRawResource(resId);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (IOException e) {
            return getString(R.string.app_info_news_content); // Fallback to string resource
        }
        return sb.toString().trim();
    }

    private void openUrl(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        startActivity(intent);
    }

    private void setupPrefsListener() {
        SharedPreferences sharedPreferences = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefsListener = (prefs, key) -> {
            if (USERNAME_KEY.equals(key)) {
                loadUsername();
            } else if (PROFILE_IMAGE_URI_KEY.equals(key) || PHOTO_URL_KEY.equals(key)) {
                loadProfileImage();
            }
        };
        sharedPreferences.registerOnSharedPreferenceChangeListener(prefsListener);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (prefsListener != null) {
            requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .unregisterOnSharedPreferenceChangeListener(prefsListener);
        }
    }

    private void createBackup() {
        List<Note> notes = StorageHelper.loadNotes(requireContext());
        List<Reminder> reminders = StorageHelper.loadTasks(requireContext());
        List<ClassItem> schedule = StorageHelper.loadClasses(requireContext());

        BackupData backupData = new BackupData(notes, reminders, schedule);

        Gson gson = new Gson();
        backupJson = gson.toJson(backupData);

        createDocumentLauncher.launch("AgendaBackup.json");
    }

    private void writeBackupToFile(Uri uri) {
        try (OutputStream outputStream = requireContext().getContentResolver().openOutputStream(uri);
             OutputStreamWriter writer = new OutputStreamWriter(outputStream)) {
            writer.write(backupJson);
            Toast.makeText(requireContext(), R.string.msg_backup_success, Toast.LENGTH_SHORT).show();
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(requireContext(), R.string.error_backup_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void restoreBackup(Uri uri) {
        if (uri == null) return;

        // Capturamos el contexto de la aplicación para el hilo de fondo
        final Context appContext = requireContext().getApplicationContext();

        final Dialog progressDialog = new Dialog(requireContext());
        progressDialog.setContentView(R.layout.dialog_restore_progress);
        progressDialog.setCancelable(false);
        if (progressDialog.getWindow() != null) {
            progressDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LinearProgressIndicator progressBar = progressDialog.findViewById(R.id.restore_progress_bar);
        TextView tvStatus = progressDialog.findViewById(R.id.tv_restore_status);
        progressDialog.show();

        new Thread(() -> {
            StorageHelper.isRestoring = true;
            Handler mainHandler = new Handler(Looper.getMainLooper());
            try {
                mainHandler.post(() -> {
                    tvStatus.setText(R.string.status_reading_backup);
                    progressBar.setProgress(10);
                });

                StringBuilder stringBuilder = new StringBuilder();
                try (InputStream is = appContext.getContentResolver().openInputStream(uri);
                     BufferedReader reader = new BufferedReader(new InputStreamReader(is))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        stringBuilder.append(line);
                    }
                }

                BackupData data = new Gson().fromJson(stringBuilder.toString(), BackupData.class);
                if (data != null) {
                    mainHandler.post(() -> { tvStatus.setText(R.string.status_writing_local_data); progressBar.setProgress(30); });

                    // GUARDADO LOCAL Y CLOUD
                    StorageHelper.saveNotes(appContext, data.getNotes());
                    StorageHelper.saveClasses(appContext, data.getSchedule());
                    StorageHelper.saveTasks(appContext, data.getReminders());

                    // REPROGRAMAR ALARMAS
                    List<Reminder> activeReminders = new ArrayList<>();
                    if (data.getReminders() != null) {
                        for (Reminder r : data.getReminders()) if (!r.isCompleted()) activeReminders.add(r);
                    }

                    if (!activeReminders.isEmpty()) {
                        AlarmHelper alarmHelper = new AlarmHelper(appContext);
                        for (int i = 0; i < activeReminders.size(); i++) {
                            Reminder r = activeReminders.get(i);
                            final int progress = 30 + (int) (((float) (i + 1) / activeReminders.size()) * 60);
                            mainHandler.post(() -> {
                                tvStatus.setText(getString(R.string.status_configuring_format, r.getTitle()));
                                progressBar.setProgress(progress);
                            });
                            alarmHelper.setAlarms(r);
                        }
                    } else {
                        mainHandler.post(() -> progressBar.setProgress(90));
                    }

                    // IMPORTANTE: Desbloquear ANTES de notificar a la UI
                    StorageHelper.isRestoring = false;

                    // NOTIFICAR A LA APP
                    mainHandler.post(() -> {
                        StorageHelper.notifyDataRestored(appContext);
                        progressBar.setProgress(100);
                        tvStatus.setText(R.string.status_restore_success);

                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            if (progressDialog.isShowing()) progressDialog.dismiss();
                            showRestartDialog(appContext);
                        }, 800);
                    });
                }
            } catch (Exception e) {
                StorageHelper.isRestoring = false;
                Log.e("SettingsFragment", "Restore error", e);
                mainHandler.post(() -> {
                    progressDialog.dismiss();
                    Toast.makeText(appContext, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private void showRestartDialog(Context context) {
        if (!isAdded()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_restore_complete_title)
                .setMessage(R.string.dialog_restore_complete_msg)
                .setCancelable(false)
                .setPositiveButton(R.string.btn_restart_now, (dialog, which) -> {
                    Intent intent = new Intent(context, MainMenu.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    context.startActivity(intent);
                    Runtime.getRuntime().exit(0);
                })
                .show();
    }

    private void importScheduleFromUri(Uri uri) {
        if (uri == null) return;

        StringBuilder stringBuilder = new StringBuilder();
        try (InputStream inputStream = requireContext().getContentResolver().openInputStream(uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
            String line;
            while ((line = reader.readLine()) != null) {
                stringBuilder.append(line);
            }
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(requireContext(), R.string.error_reading_schedule, Toast.LENGTH_SHORT).show();
            return;
        }

        Gson gson = new Gson();
        Type classItemListType = new TypeToken<ArrayList<ClassItem>>(){}.getType();
        List<ClassItem> importedSchedule;
        try {
            importedSchedule = gson.fromJson(stringBuilder.toString(), classItemListType);
        } catch (Exception e) {
            Toast.makeText(requireContext(), R.string.error_invalid_file, Toast.LENGTH_SHORT).show();
            return;
        }

        if (importedSchedule != null && !importedSchedule.isEmpty()) {
            // Preparar datos importados: Regenerar IDs y limpiar datos personales
            for (ClassItem subject : importedSchedule) {
                subject.setId(UUID.randomUUID().toString());
                if (subject.hasLegacyData()) subject.migrateToSessions();
                
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    session.setId(UUID.randomUUID().toString());
                    if (session.getOverrides() != null) session.getOverrides().clear();
                }
            }

            List<ClassItem> currentSchedule = StorageHelper.loadClasses(requireContext());
            
            if (currentSchedule != null && !currentSchedule.isEmpty()) {
                // Preguntar si desea combinar o sustituir
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Importar Horario")
                        .setMessage("¿Qué deseas hacer con las materias importadas?")
                        .setPositiveButton("Añadir a mi horario", (dialog, which) -> {
                            currentSchedule.addAll(importedSchedule);
                            StorageHelper.saveClasses(requireContext(), currentSchedule);
                            Toast.makeText(requireContext(), R.string.msg_schedule_imported, Toast.LENGTH_SHORT).show();
                        })
                        .setNeutralButton("Sustituir actual", (dialog, which) -> {
                            StorageHelper.saveClasses(requireContext(), importedSchedule);
                            Toast.makeText(requireContext(), R.string.msg_schedule_imported, Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            } else {
                // Si no hay horario actual, simplemente guardar
                StorageHelper.saveClasses(requireContext(), importedSchedule);
                Toast.makeText(requireContext(), R.string.msg_schedule_imported, Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(requireContext(), R.string.error_import_schedule, Toast.LENGTH_SHORT).show();
        }
    }

    private void loadUsername() {
        if (binding == null) return;
        SharedPreferences sharedPreferences = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String username = sharedPreferences.getString(USERNAME_KEY, getString(R.string.default_username));
        binding.tvUsername.setText(username);
    }

    private void loadProfileImage() {
        if (binding == null) return;

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String localImagePath = prefs.getString(PROFILE_IMAGE_URI_KEY, null);
        String syncedPhotoUrl = prefs.getString(PHOTO_URL_KEY, null);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        // 1. Carga local
        if (localImagePath != null) {
            File file = new File(localImagePath);
            if (file.exists()) {
                Glide.with(this)
                        .load(file)
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .override(512, 512)
                        .centerCrop()
                        .placeholder(R.drawable.ic_person)
                        .into(binding.ivProfilePicture);
                return;
            }
        }

        // 2. Carga desde URL sincronizada
        if (syncedPhotoUrl != null && !syncedPhotoUrl.isEmpty()) {
            Glide.with(this)
                    .load(syncedPhotoUrl)
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(512, 512)
                    .centerCrop()
                    .placeholder(R.drawable.ic_person)
                    .into(binding.ivProfilePicture);
            return;
        }

        // 3. Carga desde Firebase Auth
        if (user != null && user.getPhotoUrl() != null) {
            Glide.with(this)
                    .load(user.getPhotoUrl())
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(512, 512)
                    .centerCrop()
                    .placeholder(R.drawable.ic_person)
                    .into(binding.ivProfilePicture);
        } else {
            binding.ivProfilePicture.setImageResource(R.drawable.ic_person);
        }
    }

    private void saveImage(Uri sourceUri) {
        if (sourceUri == null) {
            return;
        }

        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                File destinationFile = new File(requireContext().getFilesDir(), "profile_image.jpg");

                Bitmap bitmap = Glide.with(requireContext())
                        .asBitmap()
                        .load(sourceUri)
                        .submit(1024, 1024)
                        .get();

                try (OutputStream outputStream = new FileOutputStream(destinationFile)) {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream);
                }

                if (getActivity() != null) {
                    requireActivity().runOnUiThread(() -> {
                        Uri newUri = Uri.fromFile(destinationFile);
                        SharedPreferences.Editor editor = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
                        editor.putString(PROFILE_IMAGE_URI_KEY, destinationFile.getAbsolutePath());
                        editor.apply();

                        Glide.with(SettingsFragment.this)
                                .load(destinationFile)
                                .diskCacheStrategy(DiskCacheStrategy.NONE)
                                .skipMemoryCache(true)
                                .override(512, 512)
                                .centerCrop()
                                .into(binding.ivProfilePicture);

                        sharedViewModel.setProfileImageUri(newUri);
                        Toast.makeText(requireContext(), R.string.msg_profile_image_updated, Toast.LENGTH_SHORT).show();

                        // Sincronizar con la nube (Firestore)
                        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                        if (user != null) {
                            String username = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(USERNAME_KEY, getString(R.string.default_username));
                            StorageHelper.updateUserProfileInCloud(username, user.getEmail(), ""); // Si subes la imagen a Storage, aquí pondrías la URL
                        }
                    });
                }

            } catch (Exception e) {
                Log.e("SettingsFragment", "Failed to save image", e);
                if (getActivity() != null) {
                    requireActivity().runOnUiThread(() -> 
                        Toast.makeText(requireContext(), R.string.error_save_profile_image, Toast.LENGTH_SHORT).show()
                    );
                }
            }
        });
    }
}
