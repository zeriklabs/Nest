package com.pixelfox.agenda

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.glance.appwidget.updateAll

object GreetingGlanceUpdater {
    @JvmStatic
    fun updateAll(context: Context) {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                GreetingGlanceWidget().updateAll(context)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}