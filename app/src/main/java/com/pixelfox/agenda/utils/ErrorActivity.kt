package com.pixelfox.agenda.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.pixelfox.agenda.MainMenu
import com.pixelfox.agenda.R

class ErrorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ERROR_CODE = "extra_error_code"
        const val EXTRA_ERROR_MESSAGE = "extra_error_message"
        const val EXTRA_STACK_TRACE = "extra_stack_trace"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_error)

        val errorCode = intent.getStringExtra(EXTRA_ERROR_CODE) ?: "ERR-CRASH-999"
        val errorMessage = intent.getStringExtra(EXTRA_ERROR_MESSAGE) ?: "Ocurrió un error inesperado del sistema."
        val stackTrace = intent.getStringExtra(EXTRA_STACK_TRACE) ?: ""

        val tvTitle = findViewById<MaterialTextView>(R.id.tv_error_title)
        val tvCode = findViewById<MaterialTextView>(R.id.tv_error_code)
        val tvMessage = findViewById<MaterialTextView>(R.id.tv_error_message)
        val btnCopy = findViewById<MaterialButton>(R.id.btn_copy_code)
        val btnRestart = findViewById<MaterialButton>(R.id.btn_restart_app)

        tvTitle.text = "Error Inesperado del Sistema"
        tvCode.text = "Código de error: $errorCode"
        tvMessage.text = "$errorMessage\n\nLa aplicación ha sido estabilizada para proteger tus datos."

        btnCopy.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val textToCopy = "Código: $errorCode\nDetalle: $errorMessage\n\nStacktrace:\n$stackTrace"
            val clip = ClipData.newPlainText("Error Report", textToCopy)
            clipboard?.setPrimaryClip(clip)
            Toast.makeText(this, "Informe de error copiado al portapapeles", Toast.LENGTH_SHORT).show()
        }

        btnRestart.setOnClickListener {
            val intent = Intent(this, MainMenu::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
            finish()
        }
    }
}
