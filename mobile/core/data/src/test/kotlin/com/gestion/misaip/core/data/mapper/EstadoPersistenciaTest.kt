package com.gestion.misaip.core.data.mapper

import com.gestion.misaip.core.data.repository.completarResumenDesde
import com.gestion.misaip.core.domain.model.Apelacion
import com.gestion.misaip.core.domain.model.Apelante
import com.gestion.misaip.core.domain.model.EstadoApelacion
import com.gestion.misaip.core.domain.model.EstadoSolicitud
import com.gestion.misaip.core.domain.model.Solicitante
import com.gestion.misaip.core.domain.model.Solicitud
import com.gestion.misaip.core.domain.model.TipoSolicitud
import com.gestion.misaip.core.network.dto.ApelacionDto
import com.gestion.misaip.core.network.dto.SolicitudDto
import com.gestion.misaip.core.network.dto.rest.ApelacionRestDto
import com.gestion.misaip.core.network.dto.rest.SolicitudResumenRestDto
import com.gestion.misaip.core.network.dto.rest.SolicitudRestDto
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EstadoPersistenciaTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `detalle real conserva contacto y estado de la apelacion vinculada`() {
        val solicitud = json.decodeFromString<SolicitudRestDto>(DETALLE_SAIP_10009).toDomain()

        assertEquals(EstadoSolicitud.RESPONDIDA, solicitud.estado)
        assertEquals(EstadoApelacion.EN_CALIFICACION_2, solicitud.estadoApelacionVinculada)
        assertEquals("ana@yaiku.pe", solicitud.solicitante.email)
        assertEquals("999888777", solicitud.solicitante.telefono)

        val guardada = SolicitudMapper.toEntity(solicitud)
        assertEquals(EstadoSolicitud.RESPONDIDA.name, guardada.estado)
        val leida = SolicitudMapper.toDomain(guardada)
        assertEquals(EstadoSolicitud.RESPONDIDA, leida.estado)
        assertEquals("ana@yaiku.pe", leida.solicitante.email)
        assertEquals("999888777", leida.solicitante.telefono)
        assertEquals(
            EstadoSolicitud.RESPONDIDA,
            SolicitudMapper.toDomain(guardada.copy(estado = "Respondida")).estado
        )
        assertNull(leida.estadoApelacionVinculada)
    }

    @Test
    fun `cada estado de solicitud se guarda por nombre y se lee tambien el texto anterior`() {
        for (estado in EstadoSolicitud.entries) {
            for (tipo in TipoSolicitud.entries) {
                val original = solicitud(estado, tipo)
                val guardada = SolicitudMapper.toEntity(original)
                assertEquals(estado.name, guardada.estado)
                assertEquals(tipo.name, guardada.tipo)
                assertEquals(estado, SolicitudMapper.toDomain(guardada).estado)
                assertEquals(tipo, SolicitudMapper.toDomain(guardada).tipo)
                assertEquals(
                    estado,
                    SolicitudMapper.toDomain(guardada.copy(estado = estado.toDisplayString())).estado
                )
                assertEquals(
                    tipo,
                    SolicitudMapper.toDomain(guardada.copy(tipo = tipo.toDisplayString())).tipo
                )

                val dto = SolicitudDto.fromDomain(original)
                assertEquals(estado.name, dto.estado)
                assertEquals(tipo.name, dto.tipo)
                assertEquals(estado, dto.toDomain().estado)
                assertEquals(
                    estado,
                    SolicitudDto(estado = estado.toDisplayString(), tipo = tipo.toDisplayString()).toDomain().estado
                )
                assertEquals(
                    tipo,
                    SolicitudDto(estado = estado.name, tipo = tipo.toDisplayString()).toDomain().tipo
                )
            }
        }
    }

    @Test
    fun `cada estado de apelacion se guarda por nombre y se lee tambien el texto anterior`() {
        for (estado in EstadoApelacion.entries) {
            val desdeRespuesta = json.decodeFromString<ApelacionRestDto>(
                """
                {
                  "id": 5,
                  "expediente": "00005-2026-JUS/TTAIP",
                  "estado": "${estado.name}",
                  "solicitudExpediente": "SAIP-2026-10009",
                  "fundamentos": "Ley 27806"
                }
                """.trimIndent()
            ).toDomain()
            assertEquals(estado, desdeRespuesta.estado)
            assertEquals("00005-2026-JUS/TTAIP", desdeRespuesta.expediente)

            val guardada = ApelacionMapper.toEntity(desdeRespuesta)
            assertEquals(estado.name, guardada.estado)
            assertEquals(estado, ApelacionMapper.toDomain(guardada).estado)
            assertEquals(
                estado,
                ApelacionMapper.toDomain(guardada.copy(estado = estado.toDisplayString())).estado
            )

            val dto = ApelacionDto.fromDomain(apelacion(estado))
            assertEquals(estado.name, dto.estado)
            assertEquals(estado, dto.toDomain().estado)
            assertEquals(estado, ApelacionDto(estado = estado.toDisplayString()).toDomain().estado)
        }
    }

    @Test
    fun `sincronizar el resumen conserva email telefono y apelacion del detalle`() {
        val detalle = solicitud(EstadoSolicitud.RESPONDIDA)
        val resumen = SolicitudResumenRestDto(
            id = 10009,
            expediente = "SAIP-2026-10009",
            asunto = "Resumen actualizado",
            estado = "RESPONDIDA",
            ciudadanoNombre = "Ana Actualizada"
        ).toDomain()

        val merged = resumen.completarResumenDesde(detalle)

        assertEquals("ana@yaiku.pe", merged.solicitante.email)
        assertEquals("999888777", merged.solicitante.telefono)
        assertEquals("Ana Actualizada", merged.solicitante.nombre)
        assertEquals(EstadoApelacion.EN_CALIFICACION_2, merged.estadoApelacionVinculada)
        assertEquals(EstadoSolicitud.RESPONDIDA, merged.estado)
    }

    private fun solicitud(
        estado: EstadoSolicitud,
        tipo: TipoSolicitud = TipoSolicitud.ACCESO_INFORMACION
    ) = Solicitud(
        id = "10009",
        expediente = "SAIP-2026-10009",
        tipo = tipo,
        entidad = "Ministerio de Justicia",
        entidadId = "10",
        usuarioId = "4",
        solicitante = Solicitante("Ana", "12345678", "ana@yaiku.pe", "999888777"),
        asunto = "Acceso a información",
        descripcion = "Detalle",
        fechaCreacion = 1L,
        fechaLimite = 2L,
        estado = estado,
        estadoApelacionVinculada = EstadoApelacion.EN_CALIFICACION_2
    )

    private fun apelacion(estado: EstadoApelacion) = Apelacion(
        id = "5",
        expediente = "00005-2026-JUS/TTAIP",
        expedienteSAIP = "SAIP-2026-10009",
        usuarioId = "4",
        apelante = Apelante("Ana", "12345678", "ana@yaiku.pe"),
        entidad = "Ministerio de Justicia",
        entidadId = "10",
        asunto = "Acceso a información",
        fundamentoLegal = "Ley 27806",
        exposicionHechos = "Hechos",
        pretension = "Entrega",
        fechaPresentacion = 1L,
        estado = estado
    )

    private companion object {
        const val DETALLE_SAIP_10009 = """
            {
              "id": 10009,
              "expediente": "SAIP-2026-10009",
              "asunto": "Acceso a información",
              "descripcion": "Detalle de la solicitud",
              "estado": "RESPONDIDA",
              "prioridad": "MEDIA",
              "semaforo": "VERDE",
              "fechaPresentacion": "2026-11-01T10:00:00",
              "fechaLimite": "2026-11-14",
              "diasRestantes": 0,
              "ciudadanoId": 4,
              "ciudadanoNombre": "Ana",
              "ciudadanoDni": "12345678",
              "ciudadanoEmail": "ana@yaiku.pe",
              "ciudadanoTelefono": "999888777",
              "entidadId": 10,
              "entidadNombre": "Ministerio de Justicia",
              "entidadAcronimo": "MINJUS",
              "tipoInformacion": "Acceso a Información",
              "consentimientoDatosPersonales": true,
              "canalNotificacion": "CORREO_ELECTRONICO",
              "oficinaDestinataria": "Mesa de partes",
              "areaResponsable": "Oficina de transparencia",
              "apelacion": {
                "id": 5,
                "expediente": "00005-2026-JUS/TTAIP",
                "estado": "EN_CALIFICACION_2",
                "resultado": null,
                "fechaApelacion": "2026-11-20T09:00:00",
                "resuelta": false,
                "plazoSubsanacion": null
              },
              "observaciones": [],
              "ampliacionesPlazo": [],
              "encauzamientos": [],
              "liquidacionesCosto": []
            }
            """
    }
}
