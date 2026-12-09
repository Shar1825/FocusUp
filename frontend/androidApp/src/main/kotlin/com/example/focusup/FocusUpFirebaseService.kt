package com.example.focusup

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.focusup.network.ApiConfig
import com.example.focusup.network.DeviceTokenService
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Servicio de mensajería para notificaciones Push con Firebase Cloud Messaging (FCM).
 */
class FocusUpFirebaseService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        try {
            val jwt = ApiConfig.tokenSesion
            if (!jwt.isNullOrBlank() && token.isNotBlank()) {
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        DeviceTokenService().registrarToken(token, "ANDROID")
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        try {
            val notification = remoteMessage.notification
            val data = remoteMessage.data

            val titulo: String = notification?.title
                ?: data["titulo"]
                ?: data["title"]
                ?: "FocusUp"

            val cuerpo: String = notification?.body
                ?: data["mensaje"]
                ?: data["body"]
                ?: "Tienes una nueva notificación de estudio"

            mostrarNotificacionLocal(titulo, cuerpo)
        } catch (_: Exception) {
        }
    }

    private fun mostrarNotificacionLocal(titulo: String, cuerpo: String) {
        try {
            val ctx: Context = this
            val intent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                ctx,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(ctx, "focusup_evidencias")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(titulo)
                .setContentText(cuerpo)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)

            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(System.currentTimeMillis().toInt(), builder.build())
        } catch (_: Exception) {
        }
    }
}
