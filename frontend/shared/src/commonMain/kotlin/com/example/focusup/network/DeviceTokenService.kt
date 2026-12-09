package com.example.focusup.network

import com.example.focusup.data.esPlataformaWeb
import com.example.focusup.model.DeviceTokenRequest
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException

/**
 * Servicio de Red para Registro y Eliminación de Tokens de Dispositivo FCM (/api/device-token).
 */
class DeviceTokenService {

    private fun HttpRequestBuilder.agregarToken() {
        ApiConfig.tokenSesion?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        val platStr = if (esPlataformaWeb) "web" else "android"
        header("plataforma", platStr)
        header("X-Plataforma", platStr)
    }

    suspend fun registrarToken(tokenFcm: String, plataforma: String = "ANDROID"): Result<Boolean> {
        return try {
            val response = ApiConfig.client.post("${ApiConfig.BASE_URL}/api/device-token") {
                contentType(ContentType.Application.Json)
                setBody(DeviceTokenRequest(token = tokenFcm, plataforma = plataforma))
                agregarToken()
            }
            Result.success(response.status == HttpStatusCode.OK || response.status == HttpStatusCode.Created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun borrarToken(): Result<Boolean> {
        return try {
            val response = ApiConfig.client.delete("${ApiConfig.BASE_URL}/api/device-token") {
                contentType(ContentType.Application.Json)
                agregarToken()
            }
            Result.success(response.status == HttpStatusCode.OK)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
