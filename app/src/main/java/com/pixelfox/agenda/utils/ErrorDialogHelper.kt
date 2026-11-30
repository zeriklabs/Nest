package com.pixelfox.agenda.utils

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object ErrorDialogHelper {

    @JvmStatic
    @JvmOverloads
    fun showError(
        context: Context,
        errorCode: ErrorCode,
        customMessage: String? = null,
        throwable: Throwable? = null,
        onDismiss: (() -> Unit)? = null
    ) {
        val runnable = Runnable {
            val activity = if (context is Activity) context else null
            if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
                return@Runnable
            }

            val title = errorCode.title
            val detailMsg = customMessage ?: errorCode.defaultMessage
            val exceptionName = throwable?.javaClass?.simpleName ?: ""
            val fullErrorText = buildString {
                append(detailMsg)
                append("\n\n")
                append("Código de error: ").append(errorCode.code)
                if (exceptionName.isNotEmpty()) {
                    append(" (").append(exceptionName).append(")")
                }
            }

            try {
                MaterialAlertDialogBuilder(context)
                    .setTitle(title)
                    .setMessage(fullErrorText)
                    .setCancelable(false)
                    .setPositiveButton("Entendido") { dialog, _ ->
                        dialog.dismiss()
                        onDismiss?.invoke()
                    }
                    .setNeutralButton("Copiar Código") { _, _ ->
                        copyToClipboard(context, errorCode.code, throwable)
                        Toast.makeText(context, "Código de error copiado al portapapeles", Toast.LENGTH_SHORT).show()
                        onDismiss?.invoke()
                    }
                    .show()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            runnable.run()
        } else {
            Handler(Looper.getMainLooper()).post(runnable)
        }
    }

    private fun copyToClipboard(context: Context, code: String, throwable: Throwable?) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val textToCopy = buildString {
            append("Código: ").append(code)
            throwable?.let {
                append("\nDetalles: ").append(it.localizedMessage ?: it.message ?: it.toString())
            }
        }
        val clip = ClipData.newPlainText("Error Code", textToCopy)
        clipboard?.setPrimaryClip(clip)
    }
}
