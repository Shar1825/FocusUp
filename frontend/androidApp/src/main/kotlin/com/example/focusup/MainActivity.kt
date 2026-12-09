package com.example.focusup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import com.example.focusup.network.ApiConfig
import com.example.focusup.network.DeviceTokenService
import com.example.focusup.network.PushTokenHandler
import com.example.focusup.network.PushTokenManager
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        // Si el usuario concede o niega el permiso, la app sigue funcionando con normalidad
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // 1. Crear canal de notificaciones "focusup_evidencias" (Android 8.0+)
        crearCanalNotificaciones()

        // 2. Inyectar implementación de PushTokenHandler para Android
        PushTokenManager.handler = object : PushTokenHandler {
            override suspend fun registrarToken() {
                try {
                    val jwt = ApiConfig.tokenSesion ?: return
                    val service = DeviceTokenService()
                    val fcmToken = obtenerFcmToken()
                    if (!fcmToken.isNullOrBlank()) {
                        service.registrarToken(fcmToken, "ANDROID")
                    }
                } catch (_: Exception) {
                }
            }

            override suspend fun borrarToken() {
                val service = DeviceTokenService()
                try {
                    service.borrarToken()
                } catch (_: Exception) {
                }
                try {
                    eliminarFcmTokenLocal()
                } catch (_: Exception) {
                }
            }
        }

        setContent {
            App(
                onLoginExitoso = {
                    pedirPermisoNotificaciones()
                }
            )
        }
    }

    private fun crearCanalNotificaciones() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val canal = NotificationChannel(
                    "focusup_evidencias",
                    "Evidencias de estudio",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notificaciones sobre el envío y validación de evidencias de estudio"
                }
                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.createNotificationChannel(canal)
            } catch (_: Exception) {
            }
        }
    }

    private fun pedirPermisoNotificaciones() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun obtenerFcmToken(): String? = suspendCancellableCoroutine { continuation ->
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    continuation.resume(task.result)
                } else {
                    continuation.resume(null)
                }
            }
        } catch (_: Exception) {
            continuation.resume(null)
        }
    }

    private suspend fun eliminarFcmTokenLocal(): Boolean = suspendCancellableCoroutine { continuation ->
        try {
            FirebaseMessaging.getInstance().deleteToken().addOnCompleteListener { task ->
                continuation.resume(task.isSuccessful)
            }
        } catch (_: Exception) {
            continuation.resume(false)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
