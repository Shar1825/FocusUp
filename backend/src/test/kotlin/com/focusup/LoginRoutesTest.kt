package com.focusup

import com.focusup.model.ErrorResponse
import com.focusup.model.LoginRequest
import com.focusup.model.LoginResponse
import com.focusup.model.Rol
import com.focusup.model.SesionRequest
import com.focusup.repository.EstudioRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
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

/**
 * Pruebas de la ruta POST /api/login (usuarios de usuarios.json y MySQL).
 * Cubre: login correcto por rol, permisos web por rol, bloqueo 403 a estudiante en web,
 * credenciales inválidas y sesiones demo.
 */
class LoginRoutesTest {

    private fun ApplicationTestBuilder.configurar(): HttpClient {
        environment { config = MapApplicationConfig() }
        application {
            install(ServerContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            configureRouting()
        }
        return createClient {
            install(ClientContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
    }

    private suspend fun HttpClient.login(correo: String, password: String, plataforma: String? = null) =
        post("/api/login") {
            contentType(ContentType.Application.Json)
            plataforma?.let { header("plataforma", it) }
            setBody(LoginRequest(correo, password, plataforma = plataforma))
        }

    @Test
    fun rutaRaizResponde() = testApplication {
        val client = configurar()
        val respuesta = client.get("/")

        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertTrue(respuesta.bodyAsText().contains("FocusUp"))
    }

    @Test
    fun loginAdministradorDevuelve200ConRolAdministrador() = testApplication {
        val client = configurar()
        val respuesta = client.login("admin@focusup.com", "admin123")

        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals(Rol.ADMINISTRADOR, respuesta.body<LoginResponse>().rol)
    }

    @Test
    fun loginDocenteDevuelve200ConRolDocente() = testApplication {
        val client = configurar()
        val respuesta = client.login("docente@focusup.com", "docente123")

        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals(Rol.DOCENTE, respuesta.body<LoginResponse>().rol)
    }

    @Test
    fun loginEstudianteDevuelve200ConRolEstudiante() = testApplication {
        val client = configurar()
        val respuesta = client.login("estudiante@focusup.com", "estudiante123")

        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals(Rol.ESTUDIANTE, respuesta.body<LoginResponse>().rol)
    }

    @Test
    fun loginWebPermitidoParaAdminYDocente() = testApplication {
        val client = configurar()

        val resAdmin = client.login("admin@focusup.com", "admin123", plataforma = "web")
        assertEquals(HttpStatusCode.OK, resAdmin.status)

        val resDocente = client.login("docente@focusup.com", "docente123", plataforma = "web")
        assertEquals(HttpStatusCode.OK, resDocente.status)
    }

    @Test
    fun loginWebBloqueadoParaEstudianteDevuelve403() = testApplication {
        val client = configurar()

        val resEstudiante = client.login("estudiante@focusup.com", "estudiante123", plataforma = "web")
        assertEquals(HttpStatusCode.Forbidden, resEstudiante.status)

        val err = resEstudiante.body<ErrorResponse>()
        assertEquals("Los estudiantes deben usar la app móvil", err.mensaje)
    }

    @Test
    fun loginAndroidPermitidoParaEstudiante() = testApplication {
        val client = configurar()

        val resEstudiante = client.login("estudiante@focusup.com", "estudiante123", plataforma = "android")
        assertEquals(HttpStatusCode.OK, resEstudiante.status)
    }

    @Test
    fun sesionDemo30sPermitidaYExcluidaDeMétricas() = testApplication {
        val minAntes = EstudioRepository.obtenerMinutosEstudioHoy(3)
        val rachaAntes = EstudioRepository.obtenerRachaDiasValidados(3)

        val sesion = EstudioRepository.crearSesion(SesionRequest(estudianteId = 3, objetivo = "Prueba Demo", duracionMin = 0, esDemo = true))
        val ev = EstudioRepository.crearEvidencia(sesion.id, byteArrayOf(1, 2, 3))
        EstudioRepository.validar(ev.id, "APROBADA", "Demo aprobada")

        val minDespues = EstudioRepository.obtenerMinutosEstudioHoy(3)
        val rachaDespues = EstudioRepository.obtenerRachaDiasValidados(3)

        // Las sesiones demo no deben alterar la racha ni los minutos diarios reales
        assertEquals(minAntes, minDespues)
        assertEquals(rachaAntes, rachaDespues)
    }

    @Test
    fun correoNoDistingueMayusculas() = testApplication {
        val client = configurar()
        val respuesta = client.login("ADMIN@FOCUSUP.COM", "admin123")

        assertEquals(HttpStatusCode.OK, respuesta.status)
    }

    @Test
    fun passwordIncorrectaDevuelve401ConMensaje() = testApplication {
        val client = configurar()
        val respuesta = client.login("admin@focusup.com", "incorrecta")

        assertEquals(HttpStatusCode.Unauthorized, respuesta.status)
        assertTrue(respuesta.body<ErrorResponse>().mensaje.contains("incorrectas"))
    }

    @Test
    fun correoInexistenteDevuelve401() = testApplication {
        val client = configurar()
        val respuesta = client.login("nadie@focusup.com", "admin123")

        assertEquals(HttpStatusCode.Unauthorized, respuesta.status)
    }

    @Test
    fun jsonMalFormadoDevuelve400() = testApplication {
        val client = configurar()
        val respuesta = client.post("/api/login") {
            contentType(ContentType.Application.Json)
            setBody("{esto no es json")
        }

        assertEquals(HttpStatusCode.BadRequest, respuesta.status)
    }

    @Test
    fun camposFaltantesDevuelve400() = testApplication {
        val client = configurar()
        val respuesta = client.post("/api/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"correo":"admin@focusup.com"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, respuesta.status)
    }

    @Test
    fun laRespuestaNuncaIncluyeLaPassword() = testApplication {
        val client = configurar()
        val texto = client.login("admin@focusup.com", "admin123").bodyAsText()

        assertFalse(texto.contains("password"))
        assertFalse(texto.contains("admin123"))
    }
}
