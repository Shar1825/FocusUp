package com.focusup.routes

import com.focusup.authentication.requireAuthentication
import com.focusup.repository.DeviceTokenRepository
import com.focusup.utils.ApiErrorResponse
import com.focusup.utils.ApiSuccessResponse
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable

@Serializable
data class DeviceTokenRequest(
    val token: String = "",
    val plataforma: String = "ANDROID"
)

fun Route.deviceTokenRoutes() {

    val handleRegisterToken: suspend (ApplicationCall) -> Unit = { call ->
        call.requireAuthentication { payload ->
            try {
                val req = call.receive<DeviceTokenRequest>()
                if (req.token.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ApiErrorResponse(message = "El token de dispositivo no puede estar vacío."))
                    return@requireAuthentication
                }
                val plat = req.plataforma.ifBlank { call.request.headers["plataforma"] ?: call.request.headers["X-Plataforma"] ?: "ANDROID" }
                val ok = DeviceTokenRepository.guardarOActualizarToken(payload.userId, req.token, plat)
                if (ok) {
                    call.respond(HttpStatusCode.OK, ApiSuccessResponse(success = true, message = "Token de dispositivo registrado exitosamente."))
                } else {
                    call.respond(HttpStatusCode.InternalServerError, ApiErrorResponse(message = "No se pudo guardar el token de dispositivo."))
                }
            } catch (e: Exception) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse(message = "Formato de solicitud inválido: ${e.message}"))
            }
        }
    }

    val handleDeleteToken: suspend (ApplicationCall) -> Unit = { call ->
        call.requireAuthentication { payload ->
            try {
                val req = runCatching { call.receive<DeviceTokenRequest?>() }.getOrNull()
                val token = req?.token?.takeIf { it.isNotBlank() } ?: call.request.queryParameters["token"]
                if (token != null) {
                    DeviceTokenRepository.eliminarToken(token)
                } else {
                    DeviceTokenRepository.eliminarTokensDeUsuario(payload.userId)
                }
                call.respond(HttpStatusCode.OK, ApiSuccessResponse(success = true, message = "Token de dispositivo eliminado exitosamente."))
            } catch (e: Exception) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse(message = "Error al eliminar token: ${e.message}"))
            }
        }
    }

    post("/device-token") { handleRegisterToken(call) }
    post("/api/device-token") { handleRegisterToken(call) }

    delete("/device-token") { handleDeleteToken(call) }
    delete("/api/device-token") { handleDeleteToken(call) }
}
