package com.focusup.services

import com.focusup.repository.DeviceTokenRepository
import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingException
import com.google.firebase.messaging.Message
import com.google.firebase.messaging.MessagingErrorCode
import com.google.firebase.messaging.Notification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.io.ByteArrayInputStream

/**
 * Servicio para inicialización y envío de notificaciones push a través de Firebase Cloud Messaging (FCM).
 * Inicializa de forma segura mediante la variable de entorno `FIREBASE_CREDENTIALS`.
 * Si no está configurada o falla la inicialización, se desactiva con una advertencia sin afectar al backend.
 */
object FcmService {

    private val logger = LoggerFactory.getLogger(FcmService::class.java)
    private val scope = CoroutineScope(Dispatchers.IO)

    @Volatile
    private var isInitialized = false
    private var firebaseMessaging: FirebaseMessaging? = null

    init {
        initFirebase()
    }

    @Synchronized
    fun initFirebase() {
        if (isInitialized) return
        val credsJson = System.getenv("FIREBASE_CREDENTIALS")
        if (credsJson.isNullOrBlank()) {
            logger.warn("⚠️ [FcmService] Variable FIREBASE_CREDENTIALS no encontrada. Servicio FCM desactivado.")
            println("⚠️ [FcmService] Variable FIREBASE_CREDENTIALS no encontrada. Servicio FCM desactivado.")
            isInitialized = false
            return
        }

        try {
            val inputStream = ByteArrayInputStream(credsJson.toByteArray(Charsets.UTF_8))
            val credentials = GoogleCredentials.fromStream(inputStream)
            val options = FirebaseOptions.builder()
                .setCredentials(credentials)
                .build()

            val app = if (FirebaseApp.getApps().isEmpty()) {
                FirebaseApp.initializeApp(options)
            } else {
                FirebaseApp.getInstance()
            }

            firebaseMessaging = FirebaseMessaging.getInstance(app)
            isInitialized = true
            logger.info("🟢 [FcmService] Firebase Admin SDK inicializado exitosamente.")
            println("🟢 [FcmService] Firebase Admin SDK inicializado exitosamente.")
        } catch (e: Exception) {
            logger.error("❌ [FcmService] Error inicializando Firebase Admin SDK: ${e.message}", e)
            println("❌ [FcmService] Error inicializando Firebase Admin SDK: ${e.message}")
            isInitialized = false
        }
    }

    fun isEnabled(): Boolean = isInitialized && firebaseMessaging != null

    fun enviarNotificacionAUsuarioAsync(
        usuarioId: Int,
        titulo: String,
        cuerpo: String,
        data: Map<String, String> = emptyMap()
    ) {
        enviarNotificacionAUsuariosAsync(listOf(usuarioId), titulo, cuerpo, data)
    }

    fun enviarNotificacionAUsuariosAsync(
        usuarioIds: List<Int>,
        titulo: String,
        cuerpo: String,
        data: Map<String, String> = emptyMap()
    ) {
        scope.launch {
            runCatching {
                if (!isEnabled()) {
                    logger.debug("[FcmService] FCM deshabilitado. Omitiendo notificación: '$titulo' para usuarios $usuarioIds")
                    return@launch
                }

                val messaging = firebaseMessaging ?: return@launch
                val uniqueUserIds = usuarioIds.distinct()

                for (uid in uniqueUserIds) {
                    val tokens = DeviceTokenRepository.obtenerTokensDeUsuario(uid)
                    if (tokens.isEmpty()) {
                        logger.debug("[FcmService] Usuario $uid no tiene tokens de dispositivo registrados.")
                        continue
                    }

                    for (token in tokens) {
                        try {
                            val notification = Notification.builder()
                                .setTitle(titulo)
                                .setBody(cuerpo)
                                .build()

                            val messageBuilder = Message.builder()
                                .setToken(token)
                                .setNotification(notification)

                            if (data.isNotEmpty()) {
                                messageBuilder.putAllData(data)
                            }

                            val response = messaging.send(messageBuilder.build())
                            logger.info("🟢 [FcmService] Notificación enviada a token ($token). Message ID: $response")
                        } catch (e: FirebaseMessagingException) {
                            logger.warn("⚠️ [FcmService] Error FCM enviando a token ($token): ${e.messagingErrorCode} - ${e.message}")
                            if (esTokenInvalido(e)) {
                                logger.info("🗑️ [FcmService] Eliminando token inválido de la BD: $token")
                                DeviceTokenRepository.eliminarToken(token)
                            }
                        } catch (e: Exception) {
                            logger.error("❌ [FcmService] Error inesperado enviando notificación: ${e.message}")
                        }
                    }
                }
            }.onFailure { e ->
                logger.error("❌ [FcmService] Error general en envío asíncrono de notificación: ${e.message}")
            }
        }
    }

    private fun esTokenInvalido(e: FirebaseMessagingException): Boolean {
        val code = e.messagingErrorCode
        if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
            return true
        }
        val msg = e.message ?: ""
        return msg.contains("Requested entity was not found", ignoreCase = true) ||
                msg.contains("NotRegistered", ignoreCase = true) ||
                msg.contains("InvalidRegistration", ignoreCase = true)
    }
}
