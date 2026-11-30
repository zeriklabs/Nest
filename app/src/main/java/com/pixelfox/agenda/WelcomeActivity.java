package com.pixelfox.agenda;

import android.Manifest;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.widget.PopupMenu;

import com.android.installreferrer.api.InstallReferrerClient;
import com.android.installreferrer.api.InstallReferrerStateListener;
import com.android.installreferrer.api.ReferrerDetails;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.HashMap;
import java.util.Map;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.graphics.Insets;
import androidx.core.os.LocaleListCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.firebase.analytics.FirebaseAnalytics;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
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
import com.google.android.play.core.appupdate.AppUpdateInfo;
import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.appupdate.AppUpdateOptions;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.UpdateAvailability;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class WelcomeActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private GoogleSignInClient mGoogleSignInClient;
    private TextInputEditText etWelcomeName;
    private Dialog syncDialog;
    private LinearProgressIndicator syncProgressBar;
    private TextView tvSyncStatus;
    private AppUpdateManager appUpdateManager;
    private FirebaseAnalytics mFirebaseAnalytics;

    private final ActivityResultLauncher<Intent> googleSignInLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Log.d("WelcomeActivity", "Resultado de Google Sign-In: " + result.getResultCode());
                
                // Rehabilitar botones en caso de error o cancelación
                MaterialButton btnGoogle = findViewById(R.id.btnGoogleWelcome);
                if (btnGoogle != null) {
                    btnGoogle.setEnabled(true);
                    btnGoogle.setText(R.string.continue_with_google);
                }

                Intent data = result.getData();
                if (result.getResultCode() == RESULT_OK && data != null) {
                    Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
                    try {
                        GoogleSignInAccount account = task.getResult(ApiException.class);
                        // Mostrar el diálogo de sincronización justo antes de autenticar con Firebase
                        showSyncDialog();
                        updateSyncStatus(getString(R.string.status_preparing_app), 10);
                        firebaseAuthWithGoogle(account.getIdToken());
                    } catch (ApiException e) {
                        if (syncDialog != null) syncDialog.dismiss();
                        Log.e("WelcomeActivity", "Error de Google (1): " + e.getStatusCode(), e);
                        showGoogleErrorDialog(e.getStatusCode());
                    }
                } else {
                    if (syncDialog != null) syncDialog.dismiss();
                    if (data != null) {
                        // Intentar extraer el error aunque el código no sea OK
                        Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
                        try {
                            task.getResult(ApiException.class);
                        } catch (ApiException e) {
                            Log.e("WelcomeActivity", "Error de Google (2): " + e.getStatusCode(), e);
                            showGoogleErrorDialog(e.getStatusCode());
                        }
                    } else {
                        Log.w("WelcomeActivity", "Login cancelado. Código: " + result.getResultCode());
                    }
                }
            });

    private void showGoogleErrorDialog(int statusCode) {
        String message = getString(R.string.error_google_sign_in) + " (" + statusCode + ")";
        if (statusCode == 7) {
            message = getString(R.string.error_network_sign_in);
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.offline_warning_title)
                .setMessage(message)
                .setPositiveButton(R.string.btn_ok, (dialog, which) -> dialog.dismiss())
                .show();
    }

    private final ActivityResultLauncher<String[]> requestPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                finishWelcome();
            });

    // Launcher para el resultado de la actualización
    private final ActivityResultLauncher<IntentSenderRequest> updateLauncher =
            registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                if (result.getResultCode() != RESULT_OK) {
                    Log.e("Update", "La actualización falló o fue cancelada. Código: " + result.getResultCode());
                    // Si es obligatoria, podrías cerrar la app o reintentar
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);

        appUpdateManager = AppUpdateManagerFactory.create(this);
        checkForUpdates();
        checkInstallReferrer();

        mAuth = FirebaseAuth.getInstance();
        setupGoogleSignIn();

        mFirebaseAnalytics = FirebaseAnalytics.getInstance(this);
        Bundle bundle = new Bundle();
        bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, getString(R.string.screen_welcome));
        bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, "WelcomeActivity");
        mFirebaseAnalytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle);

        etWelcomeName = findViewById(R.id.etWelcomeName);
        MaterialButton btnGoogleWelcome = findViewById(R.id.btnGoogleWelcome);
        MaterialButton btnContinueGuest = findViewById(R.id.btnContinueGuest);
        MaterialButton btnChangeLanguage = findViewById(R.id.btnChangeLanguage);
        TextView tvTermsLegend = findViewById(R.id.tvTermsLegend);

        // Ajustar insets para evitar que la barra de estado tape el botón
        ViewCompat.setOnApplyWindowInsetsListener(btnChangeLanguage, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            ConstraintLayout.LayoutParams lp =
                (ConstraintLayout.LayoutParams) v.getLayoutParams();
            lp.topMargin = systemBars.top + (int)(8 * getResources().getDisplayMetrics().density);
            v.setLayoutParams(lp);
            return insets;
        });

        ViewCompat.setOnApplyWindowInsetsListener(tvTermsLegend, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            ConstraintLayout.LayoutParams lp =
                (ConstraintLayout.LayoutParams) v.getLayoutParams();
            lp.bottomMargin = systemBars.bottom + (int)(16 * getResources().getDisplayMetrics().density);
            v.setLayoutParams(lp);
            return insets;
        });

        setupTermsLegend(tvTermsLegend);

        btnChangeLanguage.setOnClickListener(this::showLanguageMenu);

        btnGoogleWelcome.setOnClickListener(v -> {
            if (!isNetworkAvailable()) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.offline_warning_title)
                        .setMessage(R.string.error_no_internet_sign_in)
                        .setPositiveButton(R.string.btn_ok, (dialog, which) -> dialog.dismiss())
                        .show();
                return;
            }
            
            // Feedback visual instantáneo: Cambiar texto y deshabilitar
            v.setEnabled(false);
            ((MaterialButton)v).setText(R.string.status_preparing_app);

            Intent signInIntent = mGoogleSignInClient.getSignInIntent();
            googleSignInLauncher.launch(signInIntent);
        });

        btnContinueGuest.setOnClickListener(v -> {
            String name = etWelcomeName.getText().toString().trim();
            if (!BuildConfig.ADMIN_EMAIL.isEmpty() && BuildConfig.ADMIN_EMAIL.equals(name)) {
                etWelcomeName.setText("");
                showAdminLoginDialog();
            } else if (name.isEmpty()) {
                Toast.makeText(this, R.string.error_enter_name, Toast.LENGTH_SHORT).show();
            } else {
                saveLocalName(name);
                checkPermissionsAndFinish();
            }
        });
    }

    private void showAdminLoginDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_admin_login, null);
        TextInputEditText etPassword = dialogView.findViewById(R.id.etAdminPassword);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.admin_mode_title)
                .setView(dialogView)
                .setPositiveButton(R.string.btn_enter, (dialog, which) -> {
                    String password = etPassword.getText().toString();
                    if (!password.isEmpty()) {
                        loginAsAdmin(password);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void loginAsAdmin(String password) {
        if (BuildConfig.ADMIN_EMAIL.isEmpty()) return;
        showSyncDialog();
        updateSyncStatus(getString(R.string.status_starting_admin), 20);
        mAuth.signInWithEmailAndPassword(BuildConfig.ADMIN_EMAIL, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        FirebaseUser user = mAuth.getCurrentUser();
                        if (user != null) {
                            checkCloudDataAndReconcile(user);
                        }
                    } else {
                        if (syncDialog != null) syncDialog.dismiss();
                        String error = task.getException() != null ? task.getException().getMessage() : "Error desconocido";
                        Toast.makeText(this, getString(R.string.error_access_denied_format, error), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void setupTermsLegend(TextView tv) {
        String fullText = getString(R.string.terms_legend);
        String terms = getString(R.string.terms_and_conditions);
        String privacy = getString(R.string.privacy_policy);

        SpannableString ss = new SpannableString(fullText.replaceAll("<b>|</b>", ""));
        String cleanText = ss.toString();

        int termsStart = cleanText.indexOf(terms);
        int privacyStart = cleanText.indexOf(privacy);

        if (termsStart != -1) {
            ss.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    openUrl("https://zeriklabs.com/terms");
                }
                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    super.updateDrawState(ds);
                    ds.setUnderlineText(true);
                    ds.setColor(ds.linkColor);
                }
            }, termsStart, termsStart + terms.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        if (privacyStart != -1) {
            ss.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    openUrl("https://zeriklabs.com/privacy");
                }
                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    super.updateDrawState(ds);
                    ds.setUnderlineText(true);
                    ds.setColor(ds.linkColor);
                }
            }, privacyStart, privacyStart + privacy.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        tv.setText(ss);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        tv.setHighlightColor(Color.TRANSPARENT);
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No browser found", Toast.LENGTH_SHORT).show();
        }
    }

    private void showLanguageMenu(View v) {
        Log.d("WelcomeActivity", "Mostrando menú de idiomas");
        PopupMenu popup = new PopupMenu(this, v);
        popup.getMenu().add(0, 1, 0, "Español");
        popup.getMenu().add(0, 2, 1, "English");

        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                setLocale("es");
            } else if (item.getItemId() == 2) {
                setLocale("en");
            }
            return true;
        });
        popup.show();
    }

    private void setLocale(String langCode) {
        Log.d("WelcomeActivity", "Cambiando idioma a: " + langCode);
        LocaleListCompat appLocale = LocaleListCompat.forLanguageTags(langCode);
        AppCompatDelegate.setApplicationLocales(appLocale);
        
        // Forzar recreación si el sistema no lo hace automáticamente
        new Handler(Looper.getMainLooper()).postDelayed(this::recreate, 100);
    }

    private void checkForUpdates() {
        Task<AppUpdateInfo> appUpdateInfoTask = appUpdateManager.getAppUpdateInfo();
        appUpdateInfoTask.addOnSuccessListener(appUpdateInfo -> {
            if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                    && appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                
                try {
                    appUpdateManager.startUpdateFlowForResult(
                            appUpdateInfo,
                            updateLauncher,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build());
                } catch (Exception e) {
                    Log.e("Update", "Error al iniciar el flujo de actualización", e);
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Verifica si hay una actualización inmediata estancada
        appUpdateManager.getAppUpdateInfo().addOnSuccessListener(appUpdateInfo -> {
            if (appUpdateInfo.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
                try {
                    appUpdateManager.startUpdateFlowForResult(
                            appUpdateInfo,
                            updateLauncher,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build());
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null) return false;
        NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(connectivityManager.getActiveNetwork());
        return capabilities != null && (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
    }

    private void showSyncDialog() {
        if (syncDialog != null && syncDialog.isShowing()) return;
        
        syncDialog = new Dialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_restore_progress, null);
        syncDialog.setContentView(view);
        syncDialog.setCancelable(false);
        if (syncDialog.getWindow() != null) {
            syncDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        
        syncProgressBar = view.findViewById(R.id.restore_progress_bar);
        tvSyncStatus = view.findViewById(R.id.tv_restore_status);
        TextView tvTitle = view.findViewById(R.id.tv_restore_title);
        if (tvTitle != null) tvTitle.setText(R.string.status_preparing_app);
        
        StorageHelper.startJumpingDots(view);
        
        syncDialog.show();
    }

    private void updateSyncStatus(String status, int progress) {
        runOnUiThread(() -> {
            if (tvSyncStatus != null) tvSyncStatus.setText(status);
            if (syncProgressBar != null) syncProgressBar.setProgress(progress);
        });
    }

    private void setupGoogleSignIn() {
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .build();
        // Usar applicationContext para evitar fugas y mejorar velocidad de inicialización
        mGoogleSignInClient = GoogleSignIn.getClient(getApplicationContext(), gso);
        
        // "Warm-up": Intentar un inicio silencioso para despertar a los servicios de Google
        mGoogleSignInClient.silentSignIn();
    }

    private void firebaseAuthWithGoogle(String idToken) {
        showSyncDialog();
        updateSyncStatus(getString(R.string.status_authenticating), 20);

        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        mAuth.signInWithCredential(credential)
                .addOnCompleteListener(this, task -> {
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
                        Toast.makeText(this, R.string.error_auth_failed, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void checkCloudDataAndReconcile(FirebaseUser user) {
        updateSyncStatus(getString(R.string.status_searching_cloud_data), 40);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userDoc = db.collection("users").document(user.getUid());

        // Hacemos que la barra avance un poco más visualmente mientras esperamos
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (syncProgressBar != null && syncProgressBar.getProgress() < 60) {
                syncProgressBar.setProgress(60);
            }
        }, 800);

        // Solo verificar si existen datos, no descargar todo todavía
        userDoc.get().addOnCompleteListener(this, task -> {
            updateSyncStatus(getString(R.string.status_preparing_app), 80);
            
            boolean hasCloudData = task.isSuccessful() && task.getResult() != null && task.getResult().exists();
            if (hasCloudData) {
                DocumentSnapshot doc = task.getResult();
                if (!doc.contains("inviteCount")) {
                    Map<String, Object> initMap = new HashMap<>();
                    initMap.put("inviteCount", 0);
                    userDoc.set(initMap, com.google.firebase.firestore.SetOptions.merge());
                }
            } else {
                Map<String, Object> initMap = new HashMap<>();
                initMap.put("inviteCount", 0);
                userDoc.set(initMap, com.google.firebase.firestore.SetOptions.merge());
            }
            boolean hasLocalData = StorageHelper.hasLocalData(this);

            // Pequeño delay para que el usuario vea que llegó al 80-100% antes de saltar
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                updateSyncStatus(getString(R.string.status_finishing), 100);
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    if (hasCloudData || hasLocalData) {
                        startMainMenuWithSync(user, hasCloudData, hasLocalData);
                    } else {
                        finishSync(user, null);
                    }
                }, 600);
            }, 300);
        });
    }

    private void startMainMenuWithSync(FirebaseUser user, boolean hasCloudData, boolean hasLocalData) {
        if (syncDialog != null) syncDialog.dismiss();

        // Fallback name to avoid saving null (which removes the key and forces WelcomeActivity to reappear)
        String displayName = user.getDisplayName();
        if (displayName == null || displayName.isEmpty()) {
            displayName = "Admin";
        }

        // Guardar datos básicos de identidad inmediatamente
        saveLocalName(displayName);
        getSharedPreferences(StorageHelper.PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(StorageHelper.PHOTO_URL_KEY, user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : "")
                .commit();

        Intent intent = new Intent(this, MainMenu.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra("START_SYNC", true);
        intent.putExtra("HAS_CLOUD_DATA", hasCloudData);
        intent.putExtra("HAS_LOCAL_DATA", hasLocalData);
        startActivity(intent);
        finish();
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

        Tasks.whenAllComplete(toursTask, remindersTask, notesTask, scheduleTask).addOnCompleteListener(this, all -> {
            // 1. Sincronizar estado del tour con prioridad a la subcolección
            if (toursTask.isSuccessful() && toursTask.getResult() != null && toursTask.getResult().exists()) {
                StorageHelper.syncTourStatusFromCloud(this, toursTask.getResult());
            } else if (doc != null && doc.exists()) {
                StorageHelper.syncTourStatusFromCloud(this, doc);
            }

            // 2. Procesar datos heredados del documento de usuario si existe
            if (doc != null && doc.exists()) {
                Map<String, Object> data = doc.getData();
                if (data != null) {
                    try {
                        Gson gson = new Gson();
                        if (data.containsKey("reminders") && data.get("reminders") instanceof List) {
                            List<Reminder> cloudTasks = gson.fromJson(gson.toJson(data.get("reminders")), new TypeToken<ArrayList<Reminder>>(){}.getType());
                            StorageHelper.saveTasksLocally(this, cloudTasks);
                        }
                        if (data.containsKey("notes") && data.get("notes") instanceof List) {
                            List<Note> cloudNotes = gson.fromJson(gson.toJson(data.get("notes")), new TypeToken<ArrayList<Note>>(){}.getType());
                            StorageHelper.saveNotesLocally(this, cloudNotes);
                        }
                        if (data.containsKey("schedule") && data.get("schedule") instanceof List) {
                            List<ClassItem> cloudClasses = gson.fromJson(gson.toJson(data.get("schedule")), new TypeToken<ArrayList<ClassItem>>(){}.getType());
                            StorageHelper.saveClassesLocally(this, cloudClasses);
                        }
                    } catch (Exception e) {
                        Log.e("WelcomeActivity", "Error al procesar descarga heredada: " + e.getMessage());
                    }
                }
            }

            // 3. Descargar de subcolecciones (esto sobresale a lo heredado si tienen mismos IDs)
            if (remindersTask.isSuccessful() && remindersTask.getResult() != null && !remindersTask.getResult().isEmpty()) {
                StorageHelper.saveTasksLocally(this, remindersTask.getResult().toObjects(Reminder.class));
            }
            if (notesTask.isSuccessful() && notesTask.getResult() != null && !notesTask.getResult().isEmpty()) {
                StorageHelper.saveNotesLocally(this, notesTask.getResult().toObjects(Note.class));
            }
            if (scheduleTask.isSuccessful() && scheduleTask.getResult() != null && !scheduleTask.getResult().isEmpty()) {
                StorageHelper.saveClassesLocally(this, scheduleTask.getResult().toObjects(ClassItem.class));
            }
            
            String cloudName = (doc != null && doc.exists()) ? doc.getString("username") : null;
            StorageHelper.isRestoring = false;
            finishSync(user, cloudName);
        });
    }

    private void uploadLocalData(FirebaseUser user) {
        updateSyncStatus(getString(R.string.status_uploading), 70);
        StorageHelper.saveTasks(this, StorageHelper.loadTasks(this));
        StorageHelper.saveNotes(this, StorageHelper.loadNotes(this));
        StorageHelper.saveClasses(this, StorageHelper.loadClasses(this));
        finishSync(user, null);
    }

    private void checkInstallReferrer() {
        SharedPreferences prefs = getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        if (prefs.getBoolean("has_processed_referrer", false)) {
            return;
        }

        try {
            InstallReferrerClient referrerClient = InstallReferrerClient.newBuilder(this).build();
            referrerClient.startConnection(new InstallReferrerStateListener() {
                @Override
                public void onInstallReferrerSetupFinished(int responseCode) {
                    if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK) {
                        try {
                            ReferrerDetails response = referrerClient.getInstallReferrer();
                            String referrerUrl = response.getInstallReferrer();
                            if (referrerUrl != null && referrerUrl.contains("ref_")) {
                                String referrerUid = extractReferrerUid(referrerUrl);
                                if (referrerUid != null && !referrerUid.isEmpty()) {
                                    creditReferralToUser(referrerUid);
                                }
                            }
                        } catch (Exception e) {
                            Log.e("WelcomeActivity", "Error reading install referrer", e);
                        } finally {
                            try { referrerClient.endConnection(); } catch (Exception ignored) {}
                            prefs.edit().putBoolean("has_processed_referrer", true).apply();
                        }
                    }
                }

                @Override
                public void onInstallReferrerServiceDisconnected() {
                }
            });
        } catch (Exception e) {
            Log.e("WelcomeActivity", "InstallReferrer error", e);
        }
    }

    private String extractReferrerUid(String referrerUrl) {
        try {
            int idx = referrerUrl.indexOf("ref_");
            if (idx != -1) {
                String sub = referrerUrl.substring(idx + 4);
                int endIdx = sub.indexOf("&");
                if (endIdx != -1) {
                    sub = sub.substring(0, endIdx);
                }
                return sub.trim();
            }
        } catch (Exception e) {
            Log.e("WelcomeActivity", "Error parsing referrer UID", e);
        }
        return null;
    }

    private void creditReferralToUser(String referrerUid) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(referrerUid)
                .update("inviteCount", FieldValue.increment(1))
                .addOnSuccessListener(aVoid -> Log.d("WelcomeActivity", "Referral credited to user: " + referrerUid))
                .addOnFailureListener(e -> Log.e("WelcomeActivity", "Failed to credit referral", e));
    }

    private void mergeData(FirebaseUser user, DocumentSnapshot doc) {
        updateSyncStatus(getString(R.string.status_merging), 70);
        
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userDoc = db.collection("users").document(user.getUid());

        Task<QuerySnapshot> remindersTask = userDoc.collection("reminders").get();
        Task<QuerySnapshot> notesTask = userDoc.collection("notes").get();
        Task<QuerySnapshot> scheduleTask = userDoc.collection("schedule").get();
        Task<DocumentSnapshot> toursTask = userDoc.collection("tours").document("status").get();

        Tasks.whenAllComplete(remindersTask, notesTask, scheduleTask, toursTask).addOnCompleteListener(this, all -> {
            List<Reminder> subReminders = remindersTask.isSuccessful() && remindersTask.getResult() != null ? remindersTask.getResult().toObjects(Reminder.class) : new ArrayList<>();
            List<Note> subNotes = notesTask.isSuccessful() && notesTask.getResult() != null ? notesTask.getResult().toObjects(Note.class) : new ArrayList<>();
            List<ClassItem> subSchedule = scheduleTask.isSuccessful() && scheduleTask.getResult() != null ? scheduleTask.getResult().toObjects(ClassItem.class) : new ArrayList<>();

            // Get Legacy Data
            Map<String, Object> data = (doc != null && doc.exists()) ? doc.getData() : null;
            List<Reminder> legacyReminders = new ArrayList<>();
            List<Note> legacyNotes = new ArrayList<>();
            List<ClassItem> legacySchedule = new ArrayList<>();

            if (data != null) {
                try {
                    Gson gson = new Gson();
                    if (data.containsKey("reminders") && data.get("reminders") instanceof List) {
                        List<Reminder> cloudLegacyReminders = gson.fromJson(gson.toJson(data.get("reminders")), new TypeToken<ArrayList<Reminder>>(){}.getType());
                        if (cloudLegacyReminders != null) legacyReminders.addAll(cloudLegacyReminders);
                    }
                    if (data.containsKey("notes") && data.get("notes") instanceof List) {
                        List<Note> cloudLegacyNotes = gson.fromJson(gson.toJson(data.get("notes")), new TypeToken<ArrayList<Note>>(){}.getType());
                        if (cloudLegacyNotes != null) legacyNotes.addAll(cloudLegacyNotes);
                    }
                    if (data.containsKey("schedule") && data.get("schedule") instanceof List) {
                        List<ClassItem> cloudLegacySchedule = gson.fromJson(gson.toJson(data.get("schedule")), new TypeToken<ArrayList<ClassItem>>(){}.getType());
                        if (cloudLegacySchedule != null) legacySchedule.addAll(cloudLegacySchedule);
                    }
                } catch (Exception ignored) {}
            }

            // Combine Cloud (Sub + Legacy)
            subReminders.addAll(legacyReminders);
            subNotes.addAll(legacyNotes);
            subSchedule.addAll(legacySchedule);

            // Sincronizar tours con prioridad a la subcolección
            if (toursTask.isSuccessful() && toursTask.getResult() != null && toursTask.getResult().exists()) {
                StorageHelper.syncTourStatusFromCloud(WelcomeActivity.this, toursTask.getResult());
            } else if (doc != null && doc.exists()) {
                StorageHelper.syncTourStatusFromCloud(WelcomeActivity.this, doc);
            }

            // Combine Cloud with Local
            StorageHelper.combineLocalWithCloud(this, subReminders, subNotes, subSchedule, (doc != null && doc.exists()) ? doc.getString("PauseUntil") : null);
            
            String cloudName = (doc != null && doc.exists()) ? doc.getString("username") : null;
            finishSync(user, cloudName);
        });
    }

    private void finishSync(FirebaseUser user, String customName) {
        updateSyncStatus(getString(R.string.status_finishing), 90);
        
        // Priorizar el nombre que viene de la nube si existe
        String nameFromCloudOrAuth = (customName != null && !customName.isEmpty()) ? customName : user.getDisplayName();
        
        // Fallback si ambos son nulos (común en login por email o modo admin)
        final String finalName = (nameFromCloudOrAuth == null || nameFromCloudOrAuth.isEmpty()) ? "Zerik" : nameFromCloudOrAuth;
        
        saveLocalName(finalName);
        String photoUrlStr = user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : "";
        SharedPreferences.Editor editor = getSharedPreferences(StorageHelper.PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putString(StorageHelper.PHOTO_URL_KEY, photoUrlStr);
        editor.apply();

        // Guardar email y perfil en Firestore (usando el nombre final)
        StorageHelper.updateUserProfileInCloud(finalName, user.getEmail(), photoUrlStr);

        if (user.getPhotoUrl() != null) {
            downloadAndSaveProfileImage(user.getPhotoUrl(), user.getUid());
        }

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (syncDialog != null) syncDialog.dismiss();
            Toast.makeText(this, getString(R.string.msg_welcome_format, finalName), Toast.LENGTH_SHORT).show();
            
            // Reiniciar la app para aplicar cambios de tour y sincronización
            Intent intent = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (intent != null) {
                startActivity(Intent.makeRestartActivityTask(intent.getComponent()));
                Runtime.getRuntime().exit(0);
            }
        }, 1000);
    }

    private void checkPermissionsAndFinish() {
        List<String> permissionsToRequest = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }

        if (!permissionsToRequest.isEmpty()) {
            requestPermissionsLauncher.launch(permissionsToRequest.toArray(new String[0]));
        } else {
            finishWelcome();
        }
    }

    private void saveLocalName(String name) {
        SharedPreferences.Editor editor = getSharedPreferences(StorageHelper.PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putString(StorageHelper.USERNAME_KEY, name);
        editor.commit(); // Ensure it writes synchronously before app restarts
    }

    private void downloadAndSaveProfileImage(Uri photoUrl, String uid) {
        Context appContext = getApplicationContext();
        Glide.with(appContext)
                .asBitmap()
                .load(photoUrl)
                .override(512, 512)
                .centerCrop()
                .into(new CustomTarget<Bitmap>() {
                    @Override
                    public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
                        new Thread(() -> {
                            try {
                                File destinationFile = new File(appContext.getFilesDir(), "profile_" + uid + ".jpg");
                                try (FileOutputStream out = new FileOutputStream(destinationFile)) {
                                    resource.compress(Bitmap.CompressFormat.JPEG, 90, out);
                                }
                                SharedPreferences.Editor editor = appContext.getSharedPreferences(StorageHelper.PREFS_NAME, Context.MODE_PRIVATE).edit();
                                editor.putString(StorageHelper.PROFILE_IMAGE_URI_KEY, destinationFile.getAbsolutePath());
                                editor.apply(); 
                            } catch (IOException e) {
                                Log.e("WelcomeActivity", "Failed to save profile image", e);
                            }
                        }).start();
                    }
                    @Override
                    public void onLoadCleared(@Nullable Drawable placeholder) { }
                });
    }

    private void finishWelcome() {
        Intent intent = new Intent(this, MainMenu.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (syncDialog != null && syncDialog.isShowing()) {
            syncDialog.dismiss();
        }
    }
}
