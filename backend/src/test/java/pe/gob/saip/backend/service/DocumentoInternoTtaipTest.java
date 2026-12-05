package pe.gob.saip.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import pe.gob.saip.backend.config.StorageProperties;
import pe.gob.saip.backend.model.dto.CedulaNotificacionDTO;
import pe.gob.saip.backend.model.dto.DocumentoMetadataDTO;
import pe.gob.saip.backend.model.dto.DocumentoRelacionRequest;
import pe.gob.saip.backend.model.entity.Apelacion;
import pe.gob.saip.backend.model.entity.CedulaNotificacion;
import pe.gob.saip.backend.model.entity.Ciudadano;
import pe.gob.saip.backend.model.entity.Documento;
import pe.gob.saip.backend.model.entity.Entidad;
import pe.gob.saip.backend.model.entity.ExpedienteTtaip;
import pe.gob.saip.backend.model.entity.Funcionario;
import pe.gob.saip.backend.model.entity.Resolucion;
import pe.gob.saip.backend.model.entity.Respuesta;
import pe.gob.saip.backend.model.entity.Solicitud;
import pe.gob.saip.backend.repository.ApelacionRepository;
import pe.gob.saip.backend.repository.CedulaNotificacionRepository;
import pe.gob.saip.backend.repository.CiudadanoRepository;
import pe.gob.saip.backend.repository.DocumentoRepository;
import pe.gob.saip.backend.repository.ElevacionApelacionTtaipRepository;
import pe.gob.saip.backend.repository.EncauzamientoSolicitudRepository;
import pe.gob.saip.backend.repository.ExpedienteTtaipRepository;
import pe.gob.saip.backend.repository.FuncionarioRepository;
import pe.gob.saip.backend.repository.ResolucionRepository;
import pe.gob.saip.backend.repository.RespuestaRepository;
import pe.gob.saip.backend.repository.SolicitudRepository;
import pe.gob.saip.backend.repository.UsuarioRepository;
import pe.gob.saip.backend.storage.StorageDownloadResult;
import pe.gob.saip.backend.storage.StorageProvider;
import pe.gob.saip.backend.storage.StorageProviderType;

@ExtendWith(MockitoExtension.class)
class DocumentoInternoTtaipTest {

    private static final long FUNCIONARIO = 18L;
    private static final long CIUDADANO = 2L;
    private static final long TRIBUNAL = 11L;

    @Mock private DocumentoRepository documentoRepository;
    @Mock private SolicitudRepository solicitudRepository;
    @Mock private RespuestaRepository respuestaRepository;
    @Mock private ApelacionRepository apelacionRepository;
    @Mock private ExpedienteTtaipRepository expedienteRepository;
    @Mock private ResolucionRepository resolucionRepository;
    @Mock private CedulaNotificacionRepository cedulaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private CiudadanoRepository ciudadanoRepository;
    @Mock private FuncionarioRepository funcionarioRepository;
    @Mock private ElevacionApelacionTtaipRepository elevacionRepository;
    @Mock private EncauzamientoSolicitudRepository encauzamientoRepository;
    @Mock private StorageProvider storageProvider;

    private DocumentoService service;
    private Documento borrador;
    private Documento institucional;
    private Documento publico;
    private Documento notificadoEntidad;
    private Documento notificadoCiudadano;
    private CedulaNotificacion cedulaEntidad;
    private CedulaNotificacion cedulaCiudadano;

    @BeforeEach
    void setUp() {
        StorageProperties properties = new StorageProperties();
        properties.setProvider(StorageProviderType.LOCAL);
        lenient().when(storageProvider.type()).thenReturn(StorageProviderType.LOCAL);
        lenient().when(storageProvider.download(anyString(), any())).thenAnswer(invocation ->
                new StorageDownloadResult(new ByteArrayInputStream(new byte[] {1}), "application/pdf", 1));
        AutorizacionRecursosService autorizacion = new AutorizacionRecursosService(
                usuarioRepository, ciudadanoRepository, funcionarioRepository, solicitudRepository,
                respuestaRepository, apelacionRepository, expedienteRepository, elevacionRepository,
                encauzamientoRepository);
        service = new DocumentoService(
                documentoRepository, solicitudRepository, respuestaRepository, apelacionRepository,
                expedienteRepository, resolucionRepository, cedulaRepository,
                org.mockito.Mockito.mock(pe.gob.saip.backend.repository.LiquidacionCostoSolicitudRepository.class),
                autorizacion,
                List.of(storageProvider), properties);

        Entidad entidad = new Entidad();
        entidad.setIdEntidad(1L);
        Ciudadano ciudadano = new Ciudadano();
        ciudadano.setIdUsuario(CIUDADANO);
        Funcionario funcionario = new Funcionario();
        funcionario.setIdUsuario(FUNCIONARIO);
        funcionario.setEntidad(entidad);
        Solicitud solicitud = new Solicitud();
        solicitud.setIdSolicitud(8L);
        solicitud.setEntidad(entidad);
        solicitud.setCiudadano(ciudadano);
        Apelacion apelacion = new Apelacion();
        apelacion.setIdApelacion(4L);
        apelacion.setSolicitud(solicitud);
        apelacion.setCiudadano(ciudadano);
        ExpedienteTtaip expediente = new ExpedienteTtaip();
        expediente.setIdExpedienteTtaip(4L);
        expediente.setApelacion(apelacion);
        Resolucion resolucion = new Resolucion();
        resolucion.setIdResolucion(6L);
        resolucion.setApelacion(apelacion);
        Respuesta respuesta = new Respuesta();
        respuesta.setIdRespuesta(3L);
        respuesta.setSolicitud(solicitud);
        cedulaEntidad = cedula(10L, CedulaNotificacion.DestinatarioNotificacion.ENTIDAD_PUBLICA, resolucion);
        cedulaCiudadano = cedula(11L, CedulaNotificacion.DestinatarioNotificacion.CIUDADANO, resolucion);

        borrador = archivo(13L, "borrador.pdf", "interno/borrador.pdf");
        borrador.setBorradorTtaip(true);
        borrador.setExpedienteTtaip(expediente);
        institucional = archivo(31L, "informe-complementario.pdf", "interno/informe.pdf");
        institucional.setSoloInstitucionalTtaip(true);
        institucional.setExpedienteTtaip(expediente);
        publico = archivo(4L, "solicitud-ciudadano.pdf", "saip/solicitud.pdf");
        publico.setSolicitud(solicitud);
        notificadoEntidad = archivo(15L, "cedula-entidad.pdf", "notificado/entidad.pdf");
        notificadoEntidad.setCedulaNotificacion(cedulaEntidad);
        notificadoCiudadano = archivo(16L, "cedula-ciudadano.pdf", "notificado/ciudadano.pdf");
        notificadoCiudadano.setCedulaNotificacion(cedulaCiudadano);
        cedulaEntidad.setDocumentos(List.of(borrador, notificadoEntidad));
        cedulaCiudadano.setDocumentos(List.of(notificadoCiudadano));

        List<Documento> mezcla = List.of(borrador, institucional, publico);
        lenient().when(solicitudRepository.findById(8L)).thenReturn(Optional.of(solicitud));
        lenient().when(respuestaRepository.findById(3L)).thenReturn(Optional.of(respuesta));
        lenient().when(apelacionRepository.findById(4L)).thenReturn(Optional.of(apelacion));
        lenient().when(expedienteRepository.findById(4L)).thenReturn(Optional.of(expediente));
        lenient().when(resolucionRepository.findById(6L)).thenReturn(Optional.of(resolucion));
        lenient().when(cedulaRepository.findById(10L)).thenReturn(Optional.of(cedulaEntidad));
        lenient().when(cedulaRepository.findById(11L)).thenReturn(Optional.of(cedulaCiudadano));
        lenient().when(funcionarioRepository.findById(FUNCIONARIO)).thenReturn(Optional.of(funcionario));
        lenient().when(ciudadanoRepository.findById(CIUDADANO)).thenReturn(Optional.of(ciudadano));
        lenient().when(documentoRepository.findBySolicitud_IdSolicitudAndEstadoOrderByFechaCreacionDesc(
                8L, Documento.EstadoDocumento.ACTIVO)).thenReturn(mezcla);
        lenient().when(documentoRepository.findByRespuesta_IdRespuestaAndEstadoOrderByFechaCreacionDesc(
                3L, Documento.EstadoDocumento.ACTIVO)).thenReturn(mezcla);
        lenient().when(documentoRepository.findByApelacion_IdApelacionAndEstadoOrderByFechaCreacionDesc(
                4L, Documento.EstadoDocumento.ACTIVO)).thenReturn(mezcla);
        lenient().when(documentoRepository.findByExpedienteTtaip_IdExpedienteTtaipAndEstadoOrderByFechaCreacionDesc(
                4L, Documento.EstadoDocumento.ACTIVO)).thenReturn(mezcla);
        lenient().when(documentoRepository.findByResolucion_IdResolucionAndEstadoOrderByFechaCreacionDesc(
                6L, Documento.EstadoDocumento.ACTIVO)).thenReturn(mezcla);
        lenient().when(documentoRepository.findByCedulaNotificacion_IdCedulaAndEstadoOrderByFechaCreacionDesc(
                10L, Documento.EstadoDocumento.ACTIVO)).thenReturn(List.of(borrador, notificadoEntidad));
        lenient().when(documentoRepository.findByCedulaNotificacion_IdCedulaAndEstadoOrderByFechaCreacionDesc(
                11L, Documento.EstadoDocumento.ACTIVO)).thenReturn(List.of(notificadoCiudadano));
        for (Documento documento : List.of(borrador, institucional, publico, notificadoEntidad, notificadoCiudadano)) {
            lenient().when(documentoRepository.findByIdDocumentoAndEstado(
                    documento.getIdDocumento(), Documento.EstadoDocumento.ACTIVO)).thenReturn(Optional.of(documento));
        }
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void elTribunalListaLosInternosYLasPartesSoloElDocumentoPublico() {
        for (DocumentoRelacionRequest relacion : relaciones()) {
            autenticar(FUNCIONARIO, "ROLE_FUNCIONARIO");
            assertThat(ids(service.listarPorRelacion(relacion)))
                    .as("funcionario %s", relacion)
                    .containsExactly(4L);
            autenticar(CIUDADANO, "ROLE_CIUDADANO");
            assertThat(ids(service.listarPorRelacion(relacion)))
                    .as("ciudadano %s", relacion)
                    .containsExactly(4L);
            autenticar(TRIBUNAL, "ROLE_TTAIP");
            assertThat(ids(service.listarPorRelacion(relacion)))
                    .as("tribunal %s", relacion)
                    .containsExactly(13L, 31L, 4L);
        }
    }

    @Test
    void elBorradorQuedaEnElTribunalYElAnexoInstitucionalEnLaEntidadDelExpediente() {
        autenticar(FUNCIONARIO, "ROLE_FUNCIONARIO");
        assertThatThrownBy(() -> service.descargar(13L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.obtenerMetadata(13L)).isInstanceOf(AccessDeniedException.class);
        assertThat(service.descargar(31L).nombreOriginal()).isEqualTo("informe-complementario.pdf");
        assertThat(service.obtenerMetadata(31L).id()).isEqualTo(31L);
        autenticar(CIUDADANO, "ROLE_CIUDADANO");
        for (long id : List.of(13L, 31L)) {
            assertThatThrownBy(() -> service.descargar(id)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> service.obtenerMetadata(id)).isInstanceOf(AccessDeniedException.class);
        }
        verify(storageProvider, never()).download(eq("interno/borrador.pdf"), any());

        autenticar(TRIBUNAL, "ROLE_TTAIP");
        assertThat(service.descargar(13L).nombreOriginal()).isEqualTo("borrador.pdf");
        assertThat(service.obtenerMetadata(13L).id()).isEqualTo(13L);
        assertThat(service.descargar(31L).nombreOriginal()).isEqualTo("informe-complementario.pdf");
        verify(storageProvider).download(eq("interno/borrador.pdf"), any());
    }

    @Test
    void laCedulaNotificadaALaEntidadSigueVisibleParaSuFuncionario() {
        autenticar(FUNCIONARIO, "ROLE_FUNCIONARIO");
        assertThat(ids(service.listarPorRelacion(new DocumentoRelacionRequest(null, null, null, null, null, 10L))))
                .containsExactly(15L);
        assertThat(service.descargar(15L).nombreOriginal()).isEqualTo("cedula-entidad.pdf");
        assertThat(service.obtenerMetadata(15L).cedulaNotificacionId()).isEqualTo(10L);
        assertThatThrownBy(() -> service.descargar(13L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.listarPorRelacion(new DocumentoRelacionRequest(null, null, null, null, null, 11L)))
                .isInstanceOf(AccessDeniedException.class);

        autenticar(CIUDADANO, "ROLE_CIUDADANO");
        assertThat(ids(service.listarPorRelacion(new DocumentoRelacionRequest(null, null, null, null, null, 11L))))
                .containsExactly(16L);
        assertThat(service.descargar(16L).nombreOriginal()).isEqualTo("cedula-ciudadano.pdf");
        assertThatThrownBy(() -> service.descargar(15L)).isInstanceOf(AccessDeniedException.class);

        autenticar(TRIBUNAL, "ROLE_TTAIP");
        assertThat(ids(service.listarPorRelacion(new DocumentoRelacionRequest(null, null, null, null, null, 10L))))
                .containsExactly(13L, 15L);
    }

    @Test
    void unaEntidadAjenaNoListaNiDescargaElLegajo() {
        Entidad otra = new Entidad();
        otra.setIdEntidad(2L);
        Funcionario ajeno = new Funcionario();
        ajeno.setIdUsuario(19L);
        ajeno.setEntidad(otra);
        lenient().when(funcionarioRepository.findById(19L)).thenReturn(Optional.of(ajeno));
        autenticar(19L, "ROLE_FUNCIONARIO");

        for (DocumentoRelacionRequest relacion : relaciones()) {
            assertThatThrownBy(() -> service.listarPorRelacion(relacion))
                    .as("listado %s", relacion)
                    .isInstanceOf(AccessDeniedException.class);
        }
        assertThatThrownBy(() -> service.listarPorRelacion(new DocumentoRelacionRequest(null, null, null, null, null, 10L)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.listarPorRelacion(new DocumentoRelacionRequest(null, null, null, null, null, 11L)))
                .isInstanceOf(AccessDeniedException.class);
        for (long id : List.of(13L, 31L, 4L, 15L, 16L)) {
            assertThatThrownBy(() -> service.descargar(id)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> service.obtenerMetadata(id)).isInstanceOf(AccessDeniedException.class);
        }
        verify(storageProvider, never()).download(anyString(), any());
    }

    @Test
    void losMetadatosEmbebidosOcultanInternosALasPartes() {
        List<Documento> documentos = List.of(borrador, institucional, notificadoEntidad);
        autenticar(FUNCIONARIO, "ROLE_FUNCIONARIO");
        assertThat(DocumentoMetadataDTO.fromActive(documentos)).extracting(DocumentoMetadataDTO::id).containsExactly(15L);
        assertThat(CedulaNotificacionDTO.from(cedulaEntidad).documentos()).extracting(DocumentoMetadataDTO::id)
                .containsExactly(15L);
        autenticar(CIUDADANO, "ROLE_CIUDADANO");
        assertThat(DocumentoMetadataDTO.fromActive(documentos)).extracting(DocumentoMetadataDTO::id).containsExactly(15L);
        SecurityContextHolder.clearContext();
        assertThat(DocumentoMetadataDTO.fromActive(documentos)).extracting(DocumentoMetadataDTO::id).containsExactly(15L);
        autenticar(TRIBUNAL, "ROLE_TTAIP");
        assertThat(DocumentoMetadataDTO.fromActive(documentos)).extracting(DocumentoMetadataDTO::id)
                .containsExactly(13L, 31L, 15L);
    }

    private static List<DocumentoRelacionRequest> relaciones() {
        return List.of(
                new DocumentoRelacionRequest(8L, null, null, null, null, null),
                new DocumentoRelacionRequest(null, 3L, null, null, null, null),
                new DocumentoRelacionRequest(null, null, 4L, null, null, null),
                new DocumentoRelacionRequest(null, null, null, 4L, null, null),
                new DocumentoRelacionRequest(null, null, null, null, 6L, null));
    }

    private static List<Long> ids(List<DocumentoMetadataDTO> documentos) {
        return documentos.stream().map(DocumentoMetadataDTO::id).toList();
    }

    private static Documento archivo(long id, String nombre, String clave) {
        Documento documento = new Documento();
        documento.setIdDocumento(id);
        documento.setNombreOriginal(nombre);
        documento.setContentType("application/pdf");
        documento.setSizeBytes(1L);
        documento.setStorageProvider(StorageProviderType.LOCAL);
        documento.setStorageKey(clave);
        documento.setEstado(Documento.EstadoDocumento.ACTIVO);
        documento.setTipoDocumento(Documento.TipoDocumento.DOCUMENTO_ADJUNTO);
        return documento;
    }

    private static CedulaNotificacion cedula(long id, CedulaNotificacion.DestinatarioNotificacion destinatario,
                                              Resolucion resolucion) {
        CedulaNotificacion cedula = new CedulaNotificacion();
        cedula.setIdCedula(id);
        cedula.setDestinatario(destinatario);
        cedula.setTipoActo("CEDULA");
        cedula.setEstado("EMITIDA");
        cedula.setResolucion(resolucion);
        return cedula;
    }

    private static void autenticar(long id, String rol) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "saip:user:v1:" + id, null, List.of(new SimpleGrantedAuthority(rol))));
    }
}
