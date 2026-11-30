package com.pixelfox.agenda.utils

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.util.Log
import java.lang.ref.WeakReference

class GlobalCrashHandler private constructor(
    private val application: Application
) : Thread.UncaughtExceptionHandler, Application.ActivityLifecycleCallbacks {

    private val defaultHandler: Thread.UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()
    private var currentActivityRef: WeakReference<Activity>? = null

    companion object {
        private const val TAG = "GlobalCrashHandler"

        @JvmStatic
        fun install(application: Application): GlobalCrashHandler {
            val handler = GlobalCrashHandler(application)
            application.registerActivityLifecycleCallbacks(handler)
            Thread.setDefaultUncaughtExceptionHandler(handler)
            return handler
        }
    }

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        Log.e(TAG, "Excepción no capturada interceptada en el hilo: ${thread.name}", throwable)

        val hashCodeStr = Math.abs(throwable.stackTraceToString().hashCode()).toString(16).uppercase()
        val crashCode = "ERR-CRASH-$hashCodeStr"

        try {
            val intent = Intent(application, ErrorActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra(ErrorActivity.EXTRA_ERROR_CODE, crashCode)
                putExtra(ErrorActivity.EXTRA_ERROR_MESSAGE, throwable.localizedMessage ?: throwable.toString())
                putExtra(ErrorActivity.EXTRA_STACK_TRACE, throwable.stackTraceToString())
            }
            application.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error fatal lanzando ErrorActivity", e)
            defaultHandler?.uncaughtException(thread, throwable)
            return
        }

        // Finalizar el proceso colapsado limpiamente para que ErrorActivity tome el control sin congelar la UI
        Process.killProcess(Process.myPid())
    }

    // --- ActivityLifecycleCallbacks ---

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        currentActivityRef = WeakReference(activity)
    }

    override fun onActivityStarted(activity: Activity) {
        currentActivityRef = WeakReference(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        currentActivityRef = WeakReference(activity)
    }

    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivityRef?.get() == activity) {
            currentActivityRef = null
        }
    }
}
