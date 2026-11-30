package com.pixelfox.agenda.utils

import android.content.Context
import android.util.Log

object SyncManager {

    private const val TAG = "SyncManager"

    @Volatile
    @JvmStatic
    var isOfflineModeActive: Boolean = false
        private set

    @JvmStatic
    fun setOfflineMode(active: Boolean) {
        isOfflineModeActive = active
        Log.d(TAG, "Estado de Modo Sin Conexión cambiado a: $active")
    }

    @JvmStatic
    @JvmOverloads
    fun handleSyncFailure(
        context: Context?,
        errorMsg: String? = null,
        throwable: Throwable? = null
    ) {
        setOfflineMode(true)
        Log.e(TAG, "Manejando fallo de sincronización. Activando Modo Sin Conexión.", throwable)

        context?.let { ctx ->
            val message = buildString {
                append("No se pudo completar la sincronización con la nube.")
                if (!errorMsg.isNullOrBlank()) {
                    append("\n\nDetalle: ").append(errorMsg)
                }
                append("\n\nSe ha activado el Modo Sin Conexión. Puedes seguir usando la agenda normalmente con tus datos locales.")
            }

            ErrorDialogHelper.showError(
                context = ctx,
                errorCode = ErrorCode.ERR_CALENDAR_SYNC,
                customMessage = message,
                throwable = throwable
            )
        }
    }
}
