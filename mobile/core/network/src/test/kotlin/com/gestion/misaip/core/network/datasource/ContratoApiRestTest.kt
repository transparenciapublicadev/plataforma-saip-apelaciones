package com.gestion.misaip.core.network.datasource

import com.gestion.misaip.core.domain.model.Apelante
import com.gestion.misaip.core.domain.model.EstadoApelacion
import com.gestion.misaip.core.domain.model.EstadoSolicitud
import com.gestion.misaip.core.domain.model.RespuestaEntidad
import com.gestion.misaip.core.domain.model.Solicitante
import com.gestion.misaip.core.domain.model.Solicitud
import com.gestion.misaip.core.domain.model.TipoRespuesta
import com.gestion.misaip.core.domain.model.TipoSolicitud
import com.gestion.misaip.core.domain.model.TipoUsuario
import com.gestion.misaip.core.domain.model.Usuario
import com.gestion.misaip.core.domain.repository.AuthException
import com.gestion.misaip.core.network.api.ApelacionApiService
import com.gestion.misaip.core.network.api.AuthApiService
import com.gestion.misaip.core.network.api.RespuestaApiService
import com.gestion.misaip.core.network.api.SolicitudApiService
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class ContratoApiRestTest {

    private val server = MockWebServer()
    private val token = MemoriaToken()
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Before
    fun arrancar() {
        server.start()
    }

    @After
    fun detener() {
        server.shutdown()
    }

    @Test
    fun registro201NoGuardaToken() = runBlocking {
        server.enqueue(json(201, """
            {"success":true,"mensaje":"Cuenta creada","ciudadanoId":4,"email":"ana@yaiku.pe","token":"no-debe-guardarse"}
        """.trimIndent()))

        val usuario = usuarios().registrarConEmail(
            email = "ana@yaiku.pe",
            password = "secreta",
            usuario = Usuario(
                id = "",
                tipo = TipoUsuario.CIUDADANO,
                nombre = "Ana",
                dni = "12345678",
                email = "ana@yaiku.pe",
                fechaRegistro = 0L
            )
        )

        val peticion = pedir()
        assertEquals("/api/auth/registro", peticion.path)
        assertEquals("4", usuario.id)
        assertEquals("ana@yaiku.pe", usuario.email)
        assertNull(token.getToken())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun perfilMeUsaLaRespuestaRealYRechazaOtroRol() = runBlocking {
        server.enqueue(json(200, """
            {"usuarioId":9,"email":"ana@yaiku.pe","tipoUsuario":"CIUDADANO","activo":true}
        """.trimIndent()))

        val perfil = usuarios().getUsuarioPorId("9")

        assertEquals("/api/auth/me/9", pedir().path)
        assertEquals("9", perfil?.id)
        assertEquals("ana@yaiku.pe", perfil?.email)
        assertEquals(TipoUsuario.CIUDADANO, perfil?.tipo)

        token.saveToken("sesion-previa")
        server.enqueue(json(200, """
            {"usuarioId":9,"email":"ana@yaiku.pe","tipoUsuario":"FUNCIONARIO","activo":true}
        """.trimIndent()))

        val rechazo = runCatching { usuarios().getUsuarioPorId("9") }
        assertTrue(rechazo.exceptionOrNull() is AuthException)
        assertNull(token.getToken())
        assertEquals("/api/auth/me/9", pedir().path)
    }

    @Test
    fun loginConfirmaElPerfilAntesDeConservarLaSesion() = runBlocking {
        server.enqueue(json(200, """
            {"success":true,"token":"jwt-valido","usuarioId":9,"email":"ana@yaiku.pe","tipoUsuario":"CIUDADANO"}
        """.trimIndent()))
        server.enqueue(json(200, """
            {"usuarioId":9,"email":"ana@yaiku.pe","tipoUsuario":"TTAIP","activo":true}
        """.trimIndent()))

        val rechazo = runCatching { usuarios().autenticar("12345678", "secreta") }

        assertTrue(rechazo.exceptionOrNull() is AuthException)
        assertNull(token.getToken())
        val acceso = pedir()
        val perfil = pedir()
        assertEquals("/api/auth/login", acceso.path)
        assertNull(acceso.getHeader("Authorization"))
        assertEquals("/api/auth/me/9", perfil.path)
        assertEquals("Bearer jwt-valido", perfil.getHeader("Authorization"))
    }

    @Test
    fun subsanacionSinArchivoEnviaJson() = runBlocking {
        server.enqueue(json(200, """{"id":15,"estado":"EN_CALIFICACION_2"}"""))

        val apelacion = apelaciones().presentarSubsanacion(15L, "Texto corregido", null, null, null)

        val peticion = pedir()
        val cuerpo = peticion.body.readUtf8()
        assertEquals("POST", peticion.method)
        assertEquals("/api/apelaciones/15/subsanacion", peticion.path)
        assertTrue(cuerpo.contains("\"fundamentosAdicionales\":\"Texto corregido\""))
        assertEquals(EstadoApelacion.EN_CALIFICACION_2, apelacion.estado)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun subsanacionConArchivoUsaElRequerimientoYNoElJson() = runBlocking {
        server.enqueue(json(200, """{"apelacionId":15,"requerimientoId":71}"""))
        server.enqueue(json(200, """{"recepcionId":3}"""))
        server.enqueue(json(200, """{"id":15,"estado":"EN_CALIFICACION_2"}"""))

        apelaciones().presentarSubsanacion(
            15L,
            "Texto con adjunto",
            "hola".encodeToByteArray(),
            "nota.txt",
            "text/plain"
        )

        val requerimiento = pedir()
        val recepcion = pedir()
        val detalle = pedir()
        val cuerpo = recepcion.body.readUtf8()
        assertEquals("GET", requerimiento.method)
        assertEquals("/api/apelaciones/15/subsanacion/requerimiento", requerimiento.path)
        assertEquals("POST", recepcion.method)
        assertEquals("/api/apelaciones/15/subsanacion/71/recepcion", recepcion.path)
        assertTrue(cuerpo.contains("name=\"claveOperacion\""))
        assertTrue(cuerpo.contains("name=\"fundamentosAdicionales\""))
        assertTrue(cuerpo.contains("name=\"archivos\""))
        assertFalse(cuerpo.contains("name=\"archivo\""))
        assertEquals("/api/apelaciones/15", detalle.path)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun consultaApelacionPorNumero() = runBlocking {
        server.enqueue(json(200, """
            {"id":5,"expediente":"00005-2026-JUS/TTAIP","estado":"EN_CALIFICACION_2","solicitudExpediente":"SAIP-2026-10009"}
        """.trimIndent()))

        val apelacion = retrofit().create(ApelacionApiService::class.java)
            .getByExpediente("00005-2026-JUS/TTAIP")
            .toDomain()

        val peticion = pedir()
        val ruta = peticion.path ?: error("La consulta no tiene ruta")
        assertEquals("GET", peticion.method)
        assertTrue(ruta.startsWith("/api/apelaciones/expediente?"))
        assertEquals("00005-2026-JUS/TTAIP", peticion.requestUrl?.queryParameter("numero"))
        assertFalse(ruta.contains("/expediente/"))
        assertEquals(EstadoApelacion.EN_CALIFICACION_2, apelacion.estado)
        assertEquals("00005-2026-JUS/TTAIP", apelacion.expediente)
    }

    @Test
    fun estadoDesconocidoNoSeMuestraComoOtroEstado() = runBlocking {
        val reconocidos = mapOf(
            "NOTIFICACION_RESOLUCION_FINAL" to "Notificación de la resolución final",
            "EN_CUMPLIMIENTO" to "En cumplimiento"
        )
        reconocidos.forEach { (codigo, visible) ->
            server.enqueue(json(200, """{"id":1,"estado":"$codigo"}"""))
            val apelacion = retrofit().create(ApelacionApiService::class.java).getById(1).toDomain()
            assertEquals(codigo, apelacion.estado.name)
            assertEquals(visible, apelacion.estado.toDisplayString())
        }

        server.enqueue(json(200, """{"id":1,"estado":"ESTADO_INVENTADO"}"""))
        val desconocido = retrofit().create(ApelacionApiService::class.java).getById(1).toDomain()
        assertEquals(EstadoApelacion.NO_RECONOCIDO, desconocido.estado)
        assertEquals("Estado no reconocido", desconocido.estado.toDisplayString())
        assertFalse(desconocido.estado == EstadoApelacion.EN_CALIFICACION_1)
    }

    @Test
    fun patchDeEstadoSoloEnviaRevision() = runBlocking {
        val rechazo = runCatching { solicitudes().actualizarSolicitud(solicitud(EstadoSolicitud.RESPONDIDA)) }
        assertTrue(rechazo.exceptionOrNull() is NetworkException)
        assertEquals(0, server.requestCount)

        val apelacion = com.gestion.misaip.core.domain.model.Apelacion(
            id = "15",
            expediente = "00015-2026-JUS/TTAIP",
            expedienteSAIP = "SAIP-1",
            usuarioId = "2",
            apelante = Apelante("Ana", "12345678", "ana@yaiku.pe"),
            entidad = "Entidad",
            entidadId = "1",
            asunto = "Asunto",
            fundamentoLegal = "Fundamento",
            exposicionHechos = "Hechos",
            pretension = "Entrega",
            fechaPresentacion = 0L,
            estado = EstadoApelacion.EN_RESOLUCION
        )
        val rechazoApelacion = runCatching { apelaciones().actualizarApelacion(apelacion) }
        assertTrue(rechazoApelacion.exceptionOrNull() is NetworkException)
        assertEquals(0, server.requestCount)

        server.enqueue(json(200, """{"id":5,"estado":"EN_REVISION"}"""))
        solicitudes().actualizarSolicitud(solicitud(EstadoSolicitud.EN_REVISION))
        val peticion = pedir()
        assertEquals("PATCH", peticion.method)
        assertEquals("/api/solicitudes/5/estado", peticion.path)
        assertTrue(peticion.body.readUtf8().contains("\"estado\":\"EN_REVISION\""))
    }

    @Test
    fun respuestaEnviaPlazoNumericoYNoSilencio() = runBlocking {
        val silencio = runCatching {
            solicitudes().responderSolicitud(
                "5",
                RespuestaEntidad(
                    fechaRespuesta = 0L,
                    funcionario = "Funcionario",
                    tipo = TipoRespuesta.SILENCIO_ADMINISTRATIVO,
                    fundamentacion = "Silencio"
                ),
                plazoEntrega = 10
            )
        }
        assertTrue(silencio.exceptionOrNull() is NetworkException)
        assertEquals(0, server.requestCount)

        server.enqueue(json(200, """{"id":8,"tipoRespuesta":"ENTREGA_TOTAL","contenido":"Se entrega"}"""))
        solicitudes().responderSolicitud(
            "5",
            RespuestaEntidad(
                fechaRespuesta = 0L,
                funcionario = "Funcionario",
                tipo = TipoRespuesta.ENTREGA_TOTAL,
                fundamentacion = "Se entrega lo solicitado"
            ),
            plazoEntrega = 10
        )
        val cuerpo = pedir().body.readUtf8()
        val plazo = Json.parseToJsonElement(cuerpo).jsonObject["plazoEntrega"]?.jsonPrimitive
        assertEquals(10, plazo?.intOrNull)
        assertFalse(plazo is JsonPrimitive && plazo.isString)
        assertTrue(cuerpo.contains("\"tipoRespuesta\":\"ENTREGA_TOTAL\""))
        assertFalse(cuerpo.contains("SILENCIO_ADMINISTRATIVO"))
    }

    private fun usuarios() = UsuarioRestDataSource(
        authApi = retrofit().create(AuthApiService::class.java),
        tokenStorage = token,
        rolAdmitido = "CIUDADANO"
    )

    private fun solicitudes() = SolicitudRestDataSource(
        solicitudApi = retrofit().create(SolicitudApiService::class.java),
        respuestaApi = retrofit().create(RespuestaApiService::class.java),
        tokenStorage = token,
        json = json
    )

    private fun apelaciones() = ApelacionRestDataSource(
        apelacionApi = retrofit().create(ApelacionApiService::class.java),
        ttaipApi = mockTtaip(),
        tokenStorage = token,
        json = json
    )

    private fun mockTtaip() = io.mockk.mockk<com.gestion.misaip.core.network.api.TTAIPApiService>(relaxed = true)

    private fun retrofit(): Retrofit {
        val cliente = OkHttpClient.Builder()
            .callTimeout(3, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val sesion = token.getToken()
                val request = if (sesion != null && !original.url.encodedPath.startsWith("/api/auth/login")
                    && !original.url.encodedPath.startsWith("/api/auth/registro")
                ) {
                    original.newBuilder().header("Authorization", "Bearer $sesion").build()
                } else {
                    original
                }
                chain.proceed(request)
            }
            .build()
        return Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(cliente)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    private fun solicitud(estado: EstadoSolicitud) = Solicitud(
        id = "5",
        expediente = "SAIP-1",
        tipo = TipoSolicitud.ACCESO_INFORMACION,
        entidad = "Entidad",
        entidadId = "1",
        usuarioId = "2",
        solicitante = Solicitante("Ana", "12345678", "ana@yaiku.pe"),
        asunto = "Asunto",
        descripcion = "Descripcion",
        fechaCreacion = 0L,
        fechaLimite = 0L,
        estado = estado
    )

    private fun pedir(): RecordedRequest {
        return server.takeRequest(2, TimeUnit.SECONDS)
            ?: error("No llegó la petición esperada")
    }

    private fun json(codigo: Int, cuerpo: String) = MockResponse()
        .setResponseCode(codigo)
        .addHeader("Content-Type", "application/json")
        .setBody(cuerpo)

    private class MemoriaToken : TokenStorage {
        private var token: String? = null
        private var userId: Long? = null
        private var tipo: String? = null
        private var entidadId: Long? = null

        override fun saveToken(token: String) {
            this.token = token
        }

        override fun getToken(): String? = token

        override fun clearToken() {
            token = null
            userId = null
            tipo = null
            entidadId = null
        }

        override fun saveUserId(id: Long) {
            userId = id
        }

        override fun getUserId(): Long? = userId ?: 7L

        override fun saveTipoUsuario(tipoUsuario: String?) {
            tipo = tipoUsuario
        }

        override fun getTipoUsuario(): String? = tipo

        override fun saveEntidadId(entidadId: Long?) {
            this.entidadId = entidadId
        }

        override fun getEntidadId(): Long? = entidadId
    }
}
