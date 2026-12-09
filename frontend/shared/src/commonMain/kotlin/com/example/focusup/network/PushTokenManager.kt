package com.example.focusup.network

/**
 * Contrato para el manejo de tokens de notificaciones Push en plataformas móviles.
 */
interface PushTokenHandler {
    suspend fun registrarToken()
    suspend fun borrarToken()
}

/**
 * Administrador global de tokens Push (FCM).
 * El módulo androidApp inyecta la implementación real al iniciar la aplicación.
 */
object PushTokenManager {
    var handler: PushTokenHandler? = null

    suspend fun registrarToken() {
        try {
            handler?.registrarToken()
        } catch (_: Exception) {
        }
    }

    suspend fun borrarToken() {
        try {
            handler?.borrarToken()
        } catch (_: Exception) {
        }
    }
}
