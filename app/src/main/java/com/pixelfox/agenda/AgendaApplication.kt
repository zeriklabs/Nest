package com.pixelfox.agenda

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors
import com.pixelfox.agenda.utils.GlobalCrashHandler
import com.pixelfox.agenda.utils.LocaleHelper
import java.util.Locale

class AgendaApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Instalar el manejador global de excepciones para evitar cierres repentinos
        GlobalCrashHandler.install(this)

        // Set the app locale globally for SimpleDateFormat, etc.
        Locale.setDefault(LocaleHelper.getAppLocale(this))

        // Inicializar proveedores de seguridad de Google de forma asíncrona para acelerar el login
        com.google.android.gms.security.ProviderInstaller.installIfNeededAsync(this, object : com.google.android.gms.security.ProviderInstaller.ProviderInstallListener {
            override fun onProviderInstalled() {}
            override fun onProviderInstallFailed(errorCode: Int, recoveryIntent: android.content.Intent?) {}
        })

        // Pre-cargar datos en memoria para acceso instantáneo
        StorageHelper.preloadData(this)

        // Check if dynamic colors are enabled in preferences
        // Only allow enabling on Android 12+ (API 31)
        val prefs = getSharedPreferences("AgendaPrefs", MODE_PRIVATE)
        
        // Apply theme preference
        val themeMode = prefs.getInt("app_theme", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        AppCompatDelegate.setDefaultNightMode(themeMode)

        val useDynamicColors = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            prefs.getBoolean("dynamic_colors", true)
        } else {
            false
        }

        if (useDynamicColors) {
            // This enables Material You.
            DynamicColors.applyToActivitiesIfAvailable(this)
        }

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                // We removed the forced portrait orientation to comply with large screen / foldable guidelines.
            }

            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
