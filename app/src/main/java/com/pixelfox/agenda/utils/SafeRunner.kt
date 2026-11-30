package com.pixelfox.agenda.utils

import android.content.Context
import android.util.Log

object SafeRunner {

    private const val TAG = "SafeRunner"

    /**
     * Ejecuta una acción bloqueante de forma segura.
     * Si ocurre un error, detiene la acción y muestra el diálogo con el código de error.
     */
    @JvmStatic
    @JvmOverloads
    fun run(
        context: Context?,
        errorCode: ErrorCode = ErrorCode.ERR_ACTION_FAILED,
        actionName: String? = null,
        action: Runnable
    ): Boolean {
        return try {
            action.run()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Acción [${actionName ?: "Sin Nombre"}] bloqueada por error.", e)
            context?.let { ctx ->
                ErrorDialogHelper.showError(
                    context = ctx,
                    errorCode = errorCode,
                    throwable = e
                )
            }
            false
        }
    }

    /**
     * Variante Kotlin con lambda funcional.
     */
    fun runSafe(
        context: Context?,
        errorCode: ErrorCode = ErrorCode.ERR_ACTION_FAILED,
        actionName: String? = null,
        action: () -> Unit
    ): Boolean {
        return run(context, errorCode, actionName, action)
    }

    /**
     * Ejecuta una acción que devuelve un valor de forma segura.
     * Si falla, devuelve [fallback] y muestra el error.
     */
    @JvmStatic
    @JvmOverloads
    fun <T> runWithFallback(
        context: Context?,
        fallback: T,
        errorCode: ErrorCode = ErrorCode.ERR_ACTION_FAILED,
        action: () -> T
    ): T {
        return try {
            action()
        } catch (e: Throwable) {
            Log.e(TAG, "Acción con retorno bloqueada por error.", e)
            context?.let { ctx ->
                ErrorDialogHelper.showError(
                    context = ctx,
                    errorCode = errorCode,
                    throwable = e
                )
            }
            fallback
        }
    }
}
