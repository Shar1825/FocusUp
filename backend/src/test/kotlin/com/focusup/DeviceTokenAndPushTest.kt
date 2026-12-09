package com.focusup

import com.focusup.dto.AuthSuccessResponse
import com.focusup.model.EvidenciaEstado
import com.focusup.model.LoginRequest
import com.focusup.model.SesionRequest
import com.focusup.model.SesionResponse
import com.focusup.model.ValidarRequest
import com.focusup.repository.DeviceTokenRepository
import com.focusup.repository.EstudioRepository
import com.focusup.routes.DeviceTokenRequest
import com.focusup.services.FcmService
import com.focusup.utils.ApiSuccessResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation as ServerContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeviceTokenAndPushTest {

    private val jsonConfig = Json { ignoreUnknownKeys = true }

    private fun ApplicationTestBuilder.configurar(): HttpClient {
        environment { config = MapApplicationConfig() }
        application {
            install(ServerContentNegotiation) { json(jsonConfig) }
            configureRouting()
        }
        return createClient {
            install(ClientContentNegotiation) { json(jsonConfig) }
        }
    }

    private suspend fun HttpClient.login(correo: String, pass: String): String {
        val res = post("/api/login") {
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(correo, pass))
        }
        assertEquals(HttpStatusCode.OK, res.status)
        val body = res.body<AuthSuccessResponse>()
        return body.token
    }

    @Test
    fun registroYEliminacionDeDeviceToken() = testApplication {
        val client = configurar()
        val studentToken = client.login("estudiante@focusup.com", "estudiante123")

        DeviceTokenRepository.limpiarMemoria()

        // 1. Registro de token
        val regRes = client.post("/api/device-token") {
            header("Authorization", "Bearer $studentToken")
            contentType(ContentType.Application.Json)
            setBody(DeviceTokenRequest(token = "fcm_test_token_999", plataforma = "ANDROID"))
        }
        assertEquals(HttpStatusCode.OK, regRes.status)
        val regBody = regRes.body<ApiSuccessResponse>()
        assertTrue(regBody.success)

        val tokensEstudiante = DeviceTokenRepository.obtenerTokensDeUsuario(3)
        assertTrue(tokensEstudiante.contains("fcm_test_token_999"))

        // 2. Eliminación de token
        val delRes = client.delete("/api/device-token") {
            header("Authorization", "Bearer $studentToken")
            contentType(ContentType.Application.Json)
            setBody(DeviceTokenRequest(token = "fcm_test_token_999"))
        }
        assertEquals(HttpStatusCode.OK, delRes.status)

        val tokensDespues = DeviceTokenRepository.obtenerTokensDeUsuario(3)
        assertFalse(tokensDespues.contains("fcm_test_token_999"))
    }

    @Test
    fun subirEvidenciaYValidarNoFallaConFcmDesactivado() = testApplication {
        val client = configurar()

        // Verificar que FCM está en modo seguro (desactivado si no hay FIREBASE_CREDENTIALS)
        assertFalse(FcmService.isEnabled())

        // 1. Crear sesión de estudio
        val sesionRes = client.post("/api/sesiones") {
            contentType(ContentType.Application.Json)
            setBody(SesionRequest(estudianteId = 3, objetivo = "Estudiar Push", duracionMin = 25))
        }
        assertEquals(HttpStatusCode.Created, sesionRes.status)
        val sesion = sesionRes.body<SesionResponse>()

        // 2. Subir evidencia (dispara push al docente de forma asíncrona)
        val bytesFake = byteArrayOf(1, 2, 3, 4, 5)
        val uploadRes = client.submitFormWithBinaryData(
            url = "/api/evidencias",
            formData = formData {
                append("sesionId", sesion.id.toString())
                append("imagen", bytesFake, Headers.build {
                    append(HttpHeaders.ContentType, "image/jpeg")
                    append(HttpHeaders.ContentDisposition, "filename=\"evidencia.jpg\"")
                })
            }
        )
        assertEquals(HttpStatusCode.Created, uploadRes.status)
        val evidencia = uploadRes.body<EvidenciaEstado>()
        assertEquals("PENDIENTE", evidencia.estado)

        // 3. Validar evidencia APROBADA (dispara push al estudiante de forma asíncrona)
        val validarRes = client.put("/api/evidencias/${evidencia.id}") {
            contentType(ContentType.Application.Json)
            setBody(ValidarRequest(estado = "APROBADA", comentario = "Excelente trabajo"))
        }
        assertEquals(HttpStatusCode.OK, validarRes.status)
        val evidenciaValidada = validarRes.body<EvidenciaEstado>()
        assertEquals("APROBADA", evidenciaValidada.estado)

        // 4. Crear otra sesión para probar Rechazo
        val sesionRes2 = client.post("/api/sesiones") {
            contentType(ContentType.Application.Json)
            setBody(SesionRequest(estudianteId = 3, objetivo = "Estudiar Rechazo", duracionMin = 25))
        }
        val sesion2 = sesionRes2.body<SesionResponse>()

        val uploadRes2 = client.submitFormWithBinaryData(
            url = "/api/evidencias",
            formData = formData {
                append("sesionId", sesion2.id.toString())
                append("imagen", bytesFake, Headers.build {
                    append(HttpHeaders.ContentType, "image/jpeg")
                    append(HttpHeaders.ContentDisposition, "filename=\"evidencia2.jpg\"")
                })
            }
        )
        val evidencia2 = uploadRes2.body<EvidenciaEstado>()

        // 5. Validar evidencia RECHAZADA (dispara push al estudiante de forma asíncrona)
        val rechazarRes = client.put("/api/evidencias/${evidencia2.id}") {
            contentType(ContentType.Application.Json)
            setBody(ValidarRequest(estado = "RECHAZADA", comentario = "Foto no visible"))
        }
        assertEquals(HttpStatusCode.OK, rechazarRes.status)
        val evidenciaRechazada = rechazarRes.body<EvidenciaEstado>()
        assertEquals("RECHAZADA", evidenciaRechazada.estado)
    }
}
