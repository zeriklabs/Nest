package com.pixelfox.agenda.utils;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.biometric.BiometricManager;

public class SecurityUtils {
    private static final String PREFS_NAME = "AgendaPrefs";
    private static final String APP_LOCK_KEY = "app_lock";
    private static final String USE_BIOMETRIC_KEY = "use_biometric";

    public static boolean isAppLockEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(APP_LOCK_KEY, false);
    }

    public static boolean isBiometricEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(USE_BIOMETRIC_KEY, false);
    }

    public static boolean isBiometricAvailable(Context context) {
        BiometricManager biometricManager = BiometricManager.from(context);
        return biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS;
    }
}
