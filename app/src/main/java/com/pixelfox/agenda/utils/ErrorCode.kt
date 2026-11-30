package com.pixelfox.agenda.utils

enum class ErrorCode(
    val code: String,
    val title: String,
    val defaultMessage: String
) {
    ERR_STORAGE_READ("ERR-STRG-101", "Error de Almacenamiento", "No se pudieron cargar los datos guardados."),
    ERR_STORAGE_WRITE("ERR-STRG-102", "Error de Guardado", "No se pudo guardar la información. La acción fue bloqueada para evitar datos corruptos."),
    ERR_NETWORK("ERR-NET-201", "Error de Conexión", "Ocurrió un problema al comunicarse con el servidor."),
    ERR_FIREBASE_AUTH("ERR-AUTH-202", "Error de Sesión", "Ocurrió un problema de autenticación o credenciales."),
    ERR_CALENDAR_SYNC("ERR-SYNC-301", "Error de Sincronización", "Ocurrió un problema al sincronizar los eventos o recordatorios."),
    ERR_ACTION_FAILED("ERR-ACT-401", "Acción Bloqueada", "No se pudo completar la acción solicitada debido a un error de ejecución."),
    ERR_UNCAUGHT_CRASH("ERR-CRASH-999", "Error Inesperado del Sistema", "Se detectó un fallo inesperado. La acción ha sido bloqueada y el sistema se ha estabilizado.");

    companion object {
        fun fromCode(code: String): ErrorCode {
            return entries.find { it.code.equals(code, ignoreCase = true) } ?: ERR_UNCAUGHT_CRASH
        }
    }
}
