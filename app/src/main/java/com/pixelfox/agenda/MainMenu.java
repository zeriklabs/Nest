package com.pixelfox.agenda;

import android.Manifest;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.pixelfox.agenda.utils.SecurityUtils;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.pixelfox.agenda.utils.ErrorCode;
import com.pixelfox.agenda.utils.SafeRunner;
import com.pixelfox.agenda.utils.SyncManager;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.google.firebase.analytics.FirebaseAnalytics;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import android.widget.TextView;
import com.pixelfox.agenda.StorageHelper.SyncProgressListener;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.navigationrail.NavigationRailView;
import com.google.android.material.snackbar.Snackbar;
import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetSequence;
import com.google.android.play.core.appupdate.AppUpdateInfo;
import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.appupdate.AppUpdateOptions;
import com.google.android.play.core.install.InstallStateUpdatedListener;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.InstallStatus;
import com.google.android.play.core.install.model.UpdateAvailability;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class MainMenu extends AppCompatActivity {

    private static final String PREFS_NAME = "AgendaPrefs";
    private static final String USERNAME_KEY = "username";
    private static final String LAST_TASKS_VIEW_KEY = "last_tasks_view";
    private static final String PROFILE_IMAGE_URI_KEY = "profile_image_uri";
    private static final String PHOTO_URL_KEY = "photoUrl";
    private static final String TOUR_SHOWN_KEY = "tour_shown";

    private NavController navController;
    private FirebaseAnalytics mFirebaseAnalytics;
    private ListenerRegistration bannedListener;
    private SharedPreferences.OnSharedPreferenceChangeListener prefsListener;
    private AppUpdateManager appUpdateManager;
    private SharedViewModel sharedViewModel;
    private boolean isTourShowing = false;
    private final Handler fabHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingFabRunnable;

    private final ActivityResultLauncher<String[]> requestPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Boolean notifications = result.get(Manifest.permission.POST_NOTIFICATIONS);
                    if (notifications != null && !notifications) {
                        Toast.makeText(this, R.string.error_notifications_disabled, Toast.LENGTH_SHORT).show();
                    }
                }
            });

    private final ActivityResultLauncher<IntentSenderRequest> updateLauncher =
            registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                if (result.getResultCode() != RESULT_OK) {
                    Log.e("Update", "Actualización flexible cancelada");
                }
            });

    // Listener para monitorear el estado de la descarga
    private final InstallStateUpdatedListener installStateUpdatedListener = state -> {
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            showCompletedUpdate();
        }
    };

    private ActivityResultLauncher<Intent> lockLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (savedInstanceState == null && SecurityUtils.isAppLockEnabled(this)) {
            Intent lockIntent = new Intent(this, AppLockActivity.class);
            startActivity(lockIntent);
        }
        
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);

        if (shouldShowWelcome()) {
            startActivity(new Intent(this, WelcomeActivity.class));
            finish();
            return;
        }

        appUpdateManager = AppUpdateManagerFactory.create(this);
        checkPostUpdateNotification();

        sharedViewModel = new ViewModelProvider(this).get(SharedViewModel.class);
        mFirebaseAnalytics = FirebaseAnalytics.getInstance(this);

        setContentView(R.layout.activity_main_menu);
        setupNavigation();
        checkBannedStatus();

        askPermissions();
        if (savedInstanceState == null) {
            handleIntent(getIntent());
        }
        setupPrefsListener();

        boolean startSync = savedInstanceState == null && getIntent().getBooleanExtra("START_SYNC", false);
        if (startSync) {
            // Consumir el extra para que no se repita en recreaciones de actividad (p. ej. retorno de background)
            Intent intent = getIntent();
            intent.removeExtra("START_SYNC");
            setIntent(intent);
            showBackgroundRestorationDialog();
        } else {
            checkForUpdates();
            checkAndShowTour();
        }
    }

    private void showBackgroundRestorationDialog() {
        if (SyncManager.isOfflineModeActive()) {
            checkAndShowTour();
            checkForUpdates();
            return;
        }

        Dialog syncDialog = new Dialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_restore_progress, null);
        syncDialog.setContentView(view);
        syncDialog.setCancelable(false);
        if (syncDialog.getWindow() != null) {
            syncDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LinearProgressIndicator progressBar = view.findViewById(R.id.restore_progress_bar);
        TextView tvStatus = view.findViewById(R.id.tv_restore_status);
        TextView tvTitle = view.findViewById(R.id.tv_restore_title);
        tvTitle.setText(R.string.starting_nest);
        
        StorageHelper.startJumpingDots(view);
        try {
            syncDialog.show();
        } catch (Exception e) {
            Log.e("MainMenu", "Error al mostrar diálogo de restauración", e);
        }

        try {
            StorageHelper.downloadFullCloudData(this, new SyncProgressListener() {
                @Override
                public void onProgress(String status, int progress) {
                    runOnUiThread(() -> {
                        if (tvStatus != null) tvStatus.setText(status);
                        if (progressBar != null) progressBar.setProgress(progress);
                    });
                }

                @Override
                public void onFinished() {
                    // Descarga de datos terminada.
                    runOnUiThread(() -> {
                        if (progressBar != null) progressBar.setProgress(100);
                        if (tvStatus != null) tvStatus.setText(R.string.status_finishing);

                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            try {
                                if (syncDialog.isShowing()) syncDialog.dismiss();
                            } catch (Exception ignored) {}
                            Toast.makeText(MainMenu.this, R.string.status_restore_success, Toast.LENGTH_SHORT).show();
                            checkAndShowTour();
                            checkForUpdates();
                        }, 600);
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> {
                        try {
                            if (syncDialog.isShowing()) syncDialog.dismiss();
                        } catch (Exception ignored) {}
                        SyncManager.setOfflineMode(true);
                        checkAndShowTour();
                        checkForUpdates();
                    });
                }
            });
        } catch (Exception e) {
            Log.e("MainMenu", "Excepción inesperada iniciando descarga de datos en la nube", e);
            try {
                if (syncDialog.isShowing()) syncDialog.dismiss();
            } catch (Exception ignored) {}
            SyncManager.handleSyncFailure(this, "No se pudo iniciar la sincronización", e);
            checkAndShowTour();
            checkForUpdates();
        }
    }

    private void checkAndShowTour() {
        if (isTourShowing) return;
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedViewModel sharedViewModel = new ViewModelProvider(this).get(SharedViewModel.class);
        if (!prefs.getBoolean(TOUR_SHOWN_KEY, false)) {
            View nav = findViewById(R.id.bottom_navigation);
            if (nav == null) {
                nav = findViewById(R.id.navigation_rail);
            }
            
            if (nav != null) {
                isTourShowing = true;
                nav.postDelayed(this::showAppTour, 800);
            }
        } else {
            sharedViewModel.setMainTourFinished(true);
        }
    }

    private void showAppTour() {
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        NavigationRailView railNav = findViewById(R.id.navigation_rail);
        FloatingActionButton fab = findViewById(R.id.fab_new_task);

        SharedViewModel sharedViewModel = new ViewModelProvider(this).get(SharedViewModel.class);

        View parentNav = bottomNav != null ? bottomNav : railNav;
        if (parentNav == null) {
            isTourShowing = false;
            return;
        }

        // Intentar obtener las vistas de los items del menú
        View homeView = parentNav.findViewById(R.id.nav_home);
        View tasksView = parentNav.findViewById(R.id.nav_tasks);
        View groupsView = parentNav.findViewById(R.id.nav_groups);
        View notesView = parentNav.findViewById(R.id.nav_notes);
        View scheduleView = parentNav.findViewById(R.id.nav_schedule);

        List<TapTarget> targets = new ArrayList<>();

        // Empezamos directamente por el icono de Inicio para evitar que se sienta "trabado"
        if (homeView != null) {
            targets.add(TapTarget.forView(homeView, getString(R.string.tour_home_title), getString(R.string.tour_home_desc))
                    .outerCircleColor(R.color.md_theme_light_primary)
                    .targetCircleColor(android.R.color.white)
                    .titleTextColor(android.R.color.white)
                    .descriptionTextColor(android.R.color.white)
                    .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                    .drawShadow(false)
                    .cancelable(false)
                    .tintTarget(true)
                    .transparentTarget(true)
                    .outerCircleAlpha(0.96f));
        }

        if (tasksView != null) {
            targets.add(TapTarget.forView(tasksView, getString(R.string.tour_tasks_title), getString(R.string.tour_tasks_desc))
                    .outerCircleColor(R.color.md_theme_light_secondary)
                    .targetCircleColor(android.R.color.white)
                    .titleTextColor(android.R.color.white)
                    .descriptionTextColor(android.R.color.white)
                    .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                    .drawShadow(false)
                    .cancelable(false)
                    .tintTarget(true)
                    .transparentTarget(true)
                    .outerCircleAlpha(0.96f));
        }

        if (groupsView != null) {
            String groupsDescription = FirebaseAuth.getInstance().getCurrentUser() != null ? 
                    getString(R.string.tour_groups_desc_auth) :
                    getString(R.string.tour_groups_desc_no_auth);
            
            targets.add(TapTarget.forView(groupsView, getString(R.string.tour_groups_title), groupsDescription)
                    .outerCircleColor(R.color.md_theme_light_tertiary)
                    .targetCircleColor(android.R.color.white)
                    .titleTextColor(android.R.color.white)
                    .descriptionTextColor(android.R.color.white)
                    .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                    .drawShadow(false)
                    .cancelable(false)
                    .tintTarget(true)
                    .transparentTarget(true)
                    .outerCircleAlpha(0.96f));
        }

        if (notesView != null) {
            targets.add(TapTarget.forView(notesView, getString(R.string.tour_notes_title), getString(R.string.tour_notes_desc))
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
                    .targetRadius(45)
                    .outerCircleAlpha(0.96f));
        }

        if (scheduleView != null) {
            targets.add(TapTarget.forView(scheduleView, getString(R.string.tour_schedule_title), getString(R.string.tour_schedule_desc))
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
                    .targetRadius(45)
                    .outerCircleAlpha(0.96f));
        }

        if (fab != null && fab.getVisibility() == View.VISIBLE) {
            targets.add(TapTarget.forView(fab, getString(R.string.tour_fab_title), getString(R.string.tour_fab_desc))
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
                    .targetRadius(45)
                    .outerCircleAlpha(0.96f));
        }

        if (railNav != null) {
            View header = railNav.getHeaderView();
            if (header != null) {
                View profileImg = header.findViewById(R.id.nav_rail_profile_image);
                if (profileImg != null) {
                    targets.add(TapTarget.forView(profileImg, getString(R.string.tour_profile_title), getString(R.string.tour_profile_desc))
                            .outerCircleColor(R.color.md_theme_light_primary)
                            .targetCircleColor(android.R.color.white)
                            .titleTextColor(android.R.color.white)
                            .descriptionTextColor(android.R.color.white)
                            .titleTextSize(20)
                            .descriptionTextSize(16)
                            .drawShadow(true)
                            .cancelable(false)
                            .tintTarget(true)
                            .transparentTarget(true)
                            .targetRadius(45));
                }
            }
        }

        if (targets.isEmpty()) return;

        new TapTargetSequence(this)
                .targets(targets)
                .listener(new TapTargetSequence.Listener() {
                    @Override
                    public void onSequenceFinish() {
                        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putBoolean(TOUR_SHOWN_KEY, true)
                                .apply();
                        StorageHelper.updateTourStatusInCloud(TOUR_SHOWN_KEY, true);
                        sharedViewModel.setMainTourFinished(true);
                        isTourShowing = false;
                    }

                    @Override
                    public void onSequenceStep(TapTarget lastTarget, boolean targetClicked) {
                    }

                    @Override
                    public void onSequenceCanceled(TapTarget lastTarget) {
                        // Opcional: También marcar como visto si se cancela
                        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putBoolean(TOUR_SHOWN_KEY, true)
                                .apply();
                        StorageHelper.updateTourStatusInCloud(TOUR_SHOWN_KEY, true);
                        sharedViewModel.setMainTourFinished(true);
                        isTourShowing = false;
                    }
                })
                .start();
    }

    private void checkForUpdates() {
        appUpdateManager.getAppUpdateInfo().addOnSuccessListener(appUpdateInfo -> {
            if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
                // Registrar notificación silenciosa de actualización sin interrumpir al usuario
                AppNotification updateNotif = new AppNotification(
                    getString(R.string.update_available_title),
                    getString(R.string.update_available_desc),
                    AppNotification.Type.APP_UPDATE
                );
                updateNotif.setId("update_available_notif");
                StorageHelper.addNotification(this, updateNotif);
            } else {
                // Si la app ya está al día, limpiar cualquier aviso de actualización pendiente
                StorageHelper.clearUpdateNotifications(this);
            }
        });
    }

    public void startInAppUpdateFlow() {
        if (appUpdateManager == null) {
            openPlayStoreFallback();
            return;
        }

        appUpdateManager.getAppUpdateInfo().addOnSuccessListener(appUpdateInfo -> {
            if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                    && appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {

                appUpdateManager.registerListener(installStateUpdatedListener);

                try {
                    appUpdateManager.startUpdateFlowForResult(
                            appUpdateInfo,
                            updateLauncher,
                            AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build());
                } catch (Exception e) {
                    Log.e("Update", "Error al iniciar flujo in-app de actualización", e);
                    openPlayStoreFallback();
                }
            } else {
                openPlayStoreFallback();
            }
        }).addOnFailureListener(e -> openPlayStoreFallback());
    }

    public void openPlayStoreFallback() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + getPackageName()));
            intent.setPackage("com.android.vending");
            startActivity(intent);
        } catch (Exception e) {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + getPackageName()));
            startActivity(intent);
        }
    }

    private void checkPostUpdateNotification() {
        try {
            PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            long currentVersionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? pInfo.getLongVersionCode() : pInfo.versionCode;
            String versionName = pInfo.versionName;

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            long lastVersionCode = prefs.getLong("last_app_version_code", -1);

            if (lastVersionCode != -1 && currentVersionCode > lastVersionCode) {
                // Limpiar cualquier aviso antiguo de "Nueva versión disponible"
                StorageHelper.clearUpdateNotifications(this);

                // Notificación amigable de actualización completada
                String title = getString(R.string.notif_app_updated_title, versionName);
                String desc = getString(R.string.notif_app_updated_desc);

                AppNotification updatedNotif = new AppNotification(
                    title,
                    desc,
                    AppNotification.Type.SYSTEM
                );
                updatedNotif.setId("app_updated_notif_v" + currentVersionCode);
                updatedNotif.setExtraData("open_whats_new");
                StorageHelper.addNotification(this, updatedNotif);
            }

            prefs.edit().putLong("last_app_version_code", currentVersionCode).apply();
        } catch (Exception e) {
            Log.e("MainMenu", "Error al verificar notificación post-actualización", e);
        }
    }

    private void showCompletedUpdate() {
        Snackbar snackbar = Snackbar.make(
                findViewById(android.R.id.content),
                R.string.update_downloaded_msg,
                Snackbar.LENGTH_INDEFINITE);

        snackbar.setAction(R.string.btn_restart, view -> {
            if (appUpdateManager != null) {
                appUpdateManager.completeUpdate();
            }
        });
        snackbar.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appUpdateManager != null) {
            appUpdateManager.getAppUpdateInfo().addOnSuccessListener(appUpdateInfo -> {
                // Si la actualización ya se descargó mientras la app no estaba al frente
                if (appUpdateInfo.installStatus() == InstallStatus.DOWNLOADED) {
                    showCompletedUpdate();
                }
            });
        }
    }

    private void checkBannedStatus() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        try {
            bannedListener = FirebaseFirestore.getInstance()
                    .collection("users").document(user.getUid())
                    .addSnapshotListener((doc, e) -> {
                        if (e != null || doc == null || !doc.exists()) return;
                        
                        Boolean isBanned = doc.getBoolean("isBanned");
                        boolean wasBanned = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("is_banned", false);
                        boolean isNowBanned = isBanned != null && isBanned;
                        
                        if (isNowBanned && !wasBanned) {
                            // Notificar al usuario sobre el baneo
                            AppNotification banNotif = new AppNotification(
                                getString(R.string.notif_banned_title),
                                getString(R.string.notif_banned_desc),
                                AppNotification.Type.BAN_STATUS
                            );
                            StorageHelper.addNotification(this, banNotif);
                        } else if (!isNowBanned && wasBanned) {
                            // Notificar sobre el desbaneo
                            AppNotification unbanNotif = new AppNotification(
                                getString(R.string.notif_unbanned_title),
                                getString(R.string.notif_unbanned_desc),
                                AppNotification.Type.SYSTEM
                            );
                            StorageHelper.addNotification(this, unbanNotif);
                        }

                        updateGroupsVisibility(isNowBanned);
                    });
        } catch (Exception e) {
            Log.e("MainMenu", "Error al verificar estado de usuario en Firebase", e);
        }
    }

    private void updateGroupsVisibility(boolean banned) {
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        NavigationRailView railNav = findViewById(R.id.navigation_rail);

        // Guardar estado en SharedPreferences para MyFirebaseMessagingService
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean("is_banned", banned).apply();

        if (bottomNav != null) {
            bottomNav.getMenu().findItem(R.id.nav_groups).setVisible(!banned);
        }
        if (railNav != null) {
            railNav.getMenu().findItem(R.id.nav_groups).setVisible(!banned);
        }

        // Si el usuario está en la pestaña de grupos y le banean de repente, lo sacamos de ahí
        if (banned && navController.getCurrentDestination() != null && 
            navController.getCurrentDestination().getId() == R.id.nav_groups) {
            navController.navigate(R.id.nav_home);
            Toast.makeText(this, R.string.msg_groups_revoked, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bannedListener != null) {
            bannedListener.remove();
        }
        if (appUpdateManager != null) {
            appUpdateManager.unregisterListener(installStateUpdatedListener);
        }
        if (prefsListener != null) {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .unregisterOnSharedPreferenceChangeListener(prefsListener);
        }
    }

    private void setupPrefsListener() {
        SharedPreferences sharedPreferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefsListener = (prefs, key) -> {
            if (PROFILE_IMAGE_URI_KEY.equals(key) || PHOTO_URL_KEY.equals(key)) {
                refreshRailProfileImage();
            }
        };
        sharedPreferences.registerOnSharedPreferenceChangeListener(prefsListener);
    }

    private void refreshRailProfileImage() {
        NavigationRailView railView = findViewById(R.id.navigation_rail);
        if (railView != null) {
            View header = railView.getHeaderView();
            if (header != null) {
                ImageView profileImage = header.findViewById(R.id.nav_rail_profile_image);
                if (profileImage != null) {
                    loadProfileImage(profileImage);
                }
            }
        }
    }

    private void askPermissions() {
        List<String> permissionsToRequest = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        
        if (!permissionsToRequest.isEmpty()) {
            requestPermissionsLauncher.launch(permissionsToRequest.toArray(new String[0]));
        }
    }

    private boolean shouldShowWelcome() {
        SharedPreferences sharedPreferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sharedPreferences.getString(USERNAME_KEY, null) == null;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;

        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            Uri uri = intent.getData();
            if (uri != null) {
                intent.setData(null);
                checkAndImportSchedule(uri);
                return;
            }
        }

        if (intent.getBooleanExtra("open_add_reminder", false)) {
            intent.removeExtra("open_add_reminder");
            setIntent(intent);
            openAddReminderDialog();
            return;
        }

        String action = intent.getStringExtra("shortcut_action");
        if (action == null) return;

        // Consumir el extra y actualizar el Intent almacenado para que no persista al volver de background
        intent.removeExtra("shortcut_action");
        setIntent(intent);

        NavOptions navOptions = new NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setRestoreState(true)
                .setPopUpTo(navController.getGraph().getStartDestinationId(), false, true)
                .setEnterAnim(R.anim.fade_in)
                .setExitAnim(R.anim.fade_out)
                .setPopEnterAnim(R.anim.fade_in)
                .setPopExitAnim(R.anim.fade_out)
                .build();

        switch (action) {
            case "add_reminder":
                openAddReminderDialog();
                break;
            case "add_note":
                Bundle args = new Bundle();
                args.putBoolean("open_dialog", true);
                navController.navigate(R.id.nav_notes, args, navOptions);
                break;
            case "discard_next":
                discardNextClass();
                break;
            case "discard_tomorrow":
                discardTomorrowClasses();
                break;
            case "open_settings":
                navController.navigate(R.id.nav_settings, null, navOptions);
                break;
            case "open_schedule":
                navController.navigate(R.id.nav_schedule, null, navOptions);
                break;
        }
    }

    private void checkAndImportSchedule(Uri uri) {
        List<ClassItem> existingSchedule = StorageHelper.loadClasses(this);
        if (existingSchedule != null && !existingSchedule.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.dialog_existing_schedule_title)
                    .setMessage(R.string.dialog_existing_schedule_msg)
                    .setPositiveButton(R.string.btn_replace, (dialog, which) -> performImport(uri))
                    .setNegativeButton(R.string.no, null)
                    .show();
        } else {
            performImport(uri);
        }
    }

    private void performImport(Uri uri) {
        if (importScheduleFromUri(uri)) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.dialog_import_complete_title)
                    .setMessage(R.string.dialog_import_complete_msg)
                    .setPositiveButton(R.string.btn_ok, (dialog, which) -> restartApp())
                    .setCancelable(false).show();
        } else {
            Toast.makeText(this, R.string.error_import_failed, Toast.LENGTH_LONG).show();
        }
    }

    private boolean importScheduleFromUri(Uri uri) {
        if (uri == null) return false;

        // Limitar el tamaño máximo del archivo a importar (2 MB) para prevenir DoS / OOM
        final long MAX_FILE_SIZE = 2 * 1024 * 1024;

        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return false;

            byte[] buffer = new byte[8192];
            int bytesRead;
            long totalBytes = 0;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            while ((bytesRead = is.read(buffer)) != -1) {
                totalBytes += bytesRead;
                if (totalBytes > MAX_FILE_SIZE) {
                    Log.w("MainMenu", "Import file exceeds maximum allowed size (2MB).");
                    return false;
                }
                baos.write(buffer, 0, bytesRead);
            }

            String jsonContent = baos.toString(StandardCharsets.UTF_8.name());
            
            Gson gson = new Gson();
            List<ClassItem> imported = gson.fromJson(jsonContent, new TypeToken<ArrayList<ClassItem>>(){}.getType());
            
            if (imported != null) {
                // Preparar datos importados: Regenerar IDs y limpiar datos personales
                for (ClassItem subject : imported) {
                    subject.setId(UUID.randomUUID().toString());
                    
                    // Si viene en formato antiguo, migrar antes de procesar sesiones
                    if (subject.hasLegacyData()) {
                        subject.migrateToSessions();
                    }
                    
                    for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                        session.setId(UUID.randomUUID().toString());
                        // Limpiar cualquier override personal que traiga el archivo
                        session.getOverrides().clear();
                    }
                }
                StorageHelper.saveClasses(this, imported);
                return true;
            }
        } catch (Exception e) {
            Log.e("MainMenu", "Error importing schedule", e);
        }
        return false;
    }

    private void restartApp() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (intent != null) {
            startActivity(Intent.makeRestartActivityTask(intent.getComponent()));
            System.exit(0);
        }
    }

    private void openAddReminderDialog() {
        Calendar selectedDate = null;
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        if (navHostFragment != null) {
            Fragment currentFragment = navHostFragment.getChildFragmentManager().getPrimaryNavigationFragment();
            if (currentFragment instanceof CalendarGridFragment) {
                selectedDate = ((CalendarGridFragment) currentFragment).getSelectedDate();
            }
        }

        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(null, selectedDate);
        bottomSheet.setOnReminderSavedListener(savedReminder -> {
            Fragment navHost = getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
            if (navHost != null) {
                Fragment current = navHost.getChildFragmentManager().getFragments().get(0);
                if (current instanceof TasksFragment) ((TasksFragment) current).loadData();
                else if (current instanceof CalendarGridFragment) ((CalendarGridFragment) current).onResume();
            }
        });
        bottomSheet.show(getSupportFragmentManager(), "AddReminderMain");
    }

    private void discardNextClass() {
        StorageHelper.NextClassResult nextInfo = StorageHelper.getNextClassInfo(this);
        if (nextInfo != null) {
            StorageHelper.discardClassForDate(this, nextInfo.session.getId(), nextInfo.date);
            TaskWidgetProvider.sendRefreshBroadcast(this);
            Toast.makeText(this, getString(R.string.msg_class_discarded_format, nextInfo.subject.getSubject()), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.error_no_classes_to_discard, Toast.LENGTH_SHORT).show();
        }
    }

    private void discardTomorrowClasses() {
        Calendar tomorrow = Calendar.getInstance();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        String tomorrowDate = sdf.format(tomorrow.getTime());
        String tomorrowDayName = StorageHelper.getDayName(tomorrow);

        List<ClassItem> list = StorageHelper.loadClasses(this);
        boolean foundAny = false;
        if (list != null) {
            for (ClassItem subject : list) {
                if (subject.getSchedules() == null) continue;
                for (ClassItem.ScheduleSession session : subject.getSchedules()) {
                    if (StorageHelper.getDayIndexRobust(session.getDay()) == StorageHelper.getDayIndexRobust(tomorrowDayName)) {
                        foundAny = true;
                        break;
                    }
                }
                if (foundAny) break;
            }
        }

        if (foundAny) {
            StorageHelper.discardAllClassesForDate(this, tomorrowDate, tomorrowDayName);
            TaskWidgetProvider.sendRefreshBroadcast(this);
            Toast.makeText(this, getString(R.string.msg_tomorrow_classes_discarded_format, tomorrowDayName), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.error_no_classes_to_discard, Toast.LENGTH_SHORT).show();
        }
    }

    private void setupNavigation() {
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        if (navHostFragment != null) {
            navController = navHostFragment.getNavController();

            BottomNavigationView bottomNavigationView = findViewById(R.id.bottom_navigation);
            NavigationRailView navigationRailView = findViewById(R.id.navigation_rail);

            if (bottomNavigationView != null) {
                NavigationUI.setupWithNavController(bottomNavigationView, navController);
                setupBottomNavListener(bottomNavigationView);
            }

            if (navigationRailView != null) {
                NavigationUI.setupWithNavController(navigationRailView, navController);
                setupRailNavListener(navigationRailView);
                setupRailHeader(navigationRailView);
            }

            FloatingActionButton fabNewTask = findViewById(R.id.fab_new_task);

            final SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            final int primaryColor = getPrimaryColor();

            navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
                int destId = destination.getId();

                // Log screen view asynchronously to avoid main thread hiccups
                logScreenView(destination.getLabel());

                // Sincronización manual del estado de navegación para evitar desajustes tras recreación
                if (bottomNavigationView != null) {
                    Menu menu = bottomNavigationView.getMenu();
                    MenuItem item = menu.findItem(destId);
                    if (item != null) item.setChecked(true);
                    else if (destId == R.id.calendarGridFragment) menu.findItem(R.id.nav_tasks).setChecked(true);
                }
                if (navigationRailView != null) {
                    Menu menu = navigationRailView.getMenu();
                    MenuItem item = menu.findItem(destId);
                    if (item != null) item.setChecked(true);
                    else if (destId == R.id.calendarGridFragment) menu.findItem(R.id.nav_tasks).setChecked(true);
                }



                // Ocultar barras de navegación solo si es necesario para evitar layouts redundantes
                boolean isNotifications = destId == R.id.nav_notifications;
                updateNavigationBarVisibility(!isNotifications);

                // Gestión del FAB: Animación sincronizada para secciones secundarias, oculto en horario, calendario o en modo horizontal
                if (pendingFabRunnable != null) {
                    fabHandler.removeCallbacks(pendingFabRunnable);
                }

                boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
                
                boolean shouldShowFab;
                if (isLandscape) {
                    // En modo horizontal, GroupsFragment tiene su propio FAB. Tasks y Notes usan el global.
                    shouldShowFab = (destId == R.id.nav_tasks || destId == R.id.nav_notes);
                } else {
                    shouldShowFab = (destId == R.id.nav_tasks || destId == R.id.nav_notes || destId == R.id.nav_groups);
                }

                if (shouldShowFab) {
                    if (destId == R.id.nav_tasks) {
                        fabNewTask.setImageResource(R.drawable.ic_add);
                        fabNewTask.setOnClickListener(v -> openAddReminderDialog());
                    } else {
                        fabNewTask.setImageResource(R.drawable.ic_add);
                        fabNewTask.setOnClickListener(v -> sharedViewModel.triggerFabClick());
                    }

                    pendingFabRunnable = () -> {
                        if (navController.getCurrentDestination() != null && 
                            navController.getCurrentDestination().getId() == destId) {
                            fabNewTask.show();
                        }
                    };
                    fabHandler.postDelayed(pendingFabRunnable, 150);
                } else {
                    fabNewTask.setVisibility(View.GONE);
                }

                if (destId == R.id.nav_settings) {
                    deselectMenu(bottomNavigationView);
                    deselectMenu(navigationRailView);
                } else if (destId == R.id.calendarGridFragment) {
                    // Asegurar que nav_tasks siga seleccionado visualmente cuando estamos en el calendario
                    if (bottomNavigationView != null) bottomNavigationView.getMenu().findItem(R.id.nav_tasks).setChecked(true);
                    if (navigationRailView != null) navigationRailView.getMenu().findItem(R.id.nav_tasks).setChecked(true);
                }

                updateProfileStroke(navigationRailView, destId == R.id.nav_settings, primaryColor);
            });
        }
    }

    private void deselectAllItems(Menu menu) {
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            item.setCheckable(false);
            item.setChecked(false);
            item.setCheckable(true);
        }
    }

    private int getPrimaryColor() {
        TypedValue typedValue = new TypedValue();
        getTheme().resolveAttribute(R.attr.colorPrimary, typedValue, true);
        return typedValue.data;
    }

    private void logScreenView(CharSequence label) {
        if (label == null) return;
        final String screenName = label.toString();
        // Usar un hilo de prioridad baja para no afectar la fluidez de la barra de navegación
        new Thread(() -> {
            try {
                Bundle bundle = new Bundle();
                bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName);
                bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenName);
                mFirebaseAnalytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle);
            } catch (Exception ignored) {}
        }).start();
    }

    private void updateNavigationBarVisibility(boolean show) {
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        NavigationRailView railNav = findViewById(R.id.navigation_rail);
        int visibility = show ? View.VISIBLE : View.GONE;
        
        if (bottomNav != null && bottomNav.getVisibility() != visibility) {
            if (show) {
                bottomNav.animate().cancel();
                bottomNav.setAlpha(0f);
                bottomNav.setVisibility(View.VISIBLE);
                bottomNav.animate().alpha(1f).setDuration(200).setStartDelay(100).start();
            } else {
                bottomNav.animate().cancel();
                bottomNav.setVisibility(View.GONE);
            }
        }
        if (railNav != null && railNav.getVisibility() != visibility) {
            if (show) {
                railNav.animate().cancel();
                railNav.setAlpha(0f);
                railNav.setVisibility(View.VISIBLE);
                railNav.animate().alpha(1f).setDuration(200).setStartDelay(100).start();
            } else {
                railNav.animate().cancel();
                railNav.setVisibility(View.GONE);
            }
        }
    }

    private void deselectMenu(View navView) {
        if (navView instanceof BottomNavigationView) {
            deselectAllItems(((BottomNavigationView) navView).getMenu());
        } else if (navView instanceof NavigationRailView) {
            deselectAllItems(((NavigationRailView) navView).getMenu());
        }
    }

    private void updateProfileStroke(NavigationRailView railNav, boolean active, int color) {
        if (railNav == null) return;
        View header = railNav.getHeaderView();
        if (header == null) return;
        View profileView = header.findViewById(R.id.nav_rail_profile_image);
        if (profileView instanceof ShapeableImageView) {
            ShapeableImageView siv = (ShapeableImageView) profileView;
            if (active) {
                int borderSize = (int) (2 * getResources().getDisplayMetrics().density);
                siv.setStrokeWidth(borderSize);
                siv.setStrokeColor(ColorStateList.valueOf(color));
            } else {
                siv.setStrokeWidth(0);
            }
        }
    }

    public void selectTab(int itemId) {
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        NavigationRailView railNav = findViewById(R.id.navigation_rail);
        if (bottomNav != null) {
            MenuItem item = bottomNav.getMenu().findItem(itemId);
            if (item != null) item.setChecked(true);
        }
        if (railNav != null) {
            MenuItem item = railNav.getMenu().findItem(itemId);
            if (item != null) item.setChecked(true);
        }
        handleNavigationSelection(itemId);
    }

    private void setupBottomNavListener(BottomNavigationView bottomNavigationView) {
        bottomNavigationView.setOnItemSelectedListener(item -> {
            return handleNavigationSelection(item.getItemId());
        });
    }

    private void setupRailNavListener(NavigationRailView railView) {
        railView.setOnItemSelectedListener(item -> {
            return handleNavigationSelection(item.getItemId());
        });
    }

    private boolean handleNavigationSelection(int itemId) {
        if (navController.getCurrentDestination() != null && navController.getCurrentDestination().getId() == itemId) {
            return true; // Retornar true para mantener el estado visual seleccionado incluso si ya estamos ahí
        }

        NavOptions options = new NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setRestoreState(true)
                .setPopUpTo(navController.getGraph().getStartDestinationId(), false, true)
                .setEnterAnim(R.anim.fade_in)
                .setExitAnim(R.anim.fade_out)
                .setPopEnterAnim(R.anim.fade_in)
                .setPopExitAnim(R.anim.fade_out)
                .build();

        if (itemId == R.id.nav_groups) {
            if (FirebaseAuth.getInstance().getCurrentUser() == null) {
                showLoginBenefitsDialog();
                return false;
            }
        }

        if (itemId == R.id.nav_tasks) {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String lastView = prefs.getString(LAST_TASKS_VIEW_KEY, "list");
            int targetId = "calendar".equals(lastView) ? R.id.calendarGridFragment : R.id.nav_tasks;

            if (navController.getCurrentDestination() != null && navController.getCurrentDestination().getId() == targetId) {
                return true;
            }

            navController.navigate(targetId, null, options);
            return true;
        } else if (itemId == R.id.nav_settings) {
            navController.navigate(R.id.nav_settings, null, options);
            return true;
        }

        navController.navigate(itemId, null, options);
        return true;
    }

    private void setupRailHeader(NavigationRailView railView) {
        View header = railView.getHeaderView();
        if (header != null) {
            ImageView profileImage = header.findViewById(R.id.nav_rail_profile_image);
            if (profileImage != null) {
                loadProfileImage(profileImage);
                profileImage.setOnClickListener(v -> {
                    handleNavigationSelection(R.id.nav_settings);
                });
            }
        }
    }

    private void loadProfileImage(ImageView imageView) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String localImagePath = prefs.getString(PROFILE_IMAGE_URI_KEY, null);
        String syncedPhotoUrl = prefs.getString(PHOTO_URL_KEY, null);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        if (localImagePath != null) {
            File file = new File(localImagePath);
            if (file.exists()) {
                Glide.with(this).load(file)
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .override(256, 256)
                        .centerCrop()
                        .placeholder(R.drawable.ic_person)
                        .error(R.drawable.ic_person)
                        .into(imageView);
                return;
            }
        }

        if (syncedPhotoUrl != null && !syncedPhotoUrl.isEmpty()) {
            Glide.with(this).load(syncedPhotoUrl)
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(256, 256)
                    .centerCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(imageView);
            return;
        }

        if (user != null && user.getPhotoUrl() != null) {
            Glide.with(this).load(user.getPhotoUrl())
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(256, 256)
                    .centerCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(imageView);
        } else {
            imageView.setImageResource(R.drawable.ic_person);
        }
    }

    private void showLoginBenefitsDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_groups_upsell, null);
        dialog.setContentView(view);

        MaterialButton btnLogin = view.findViewById(R.id.btnGoToLogin);
        Button btnLater = view.findViewById(R.id.btnMaybeLater);

        btnLogin.setOnClickListener(v -> {
            dialog.dismiss();
            handleNavigationSelection(R.id.nav_settings);
        });

        btnLater.setOnClickListener(v -> dialog.dismiss());

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.9);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        dialog.show();
    }
}
