# Matriz de brechas SAIP/TTAIP

Fuente oficial comparada: `Flujo SAIP Y TTAIP_081942.docx`.

Alcance revisado:

- `backend/`
- `database/postgres/script_saip_db_postgres.sql`
- `postman/`
- `frontend/` solo mediante busqueda de impactos funcionales visibles
- `.github/copilot-instructions.md`
- `docs/src/content/docs/dominio/reglas-saip.mdx`
- `docs/src/content/docs/dominio/reglas-ttaip.mdx`

Esta matriz documenta que ya esta cubierto, que esta parcial y que debe planificarse. Las brechas prioritarias implementadas en la ultima iteracion quedaron reflejadas como cubiertas y validadas con backend tests, frontend tests/build y Newman diagnostic.

## Resumen ejecutivo

El proyecto ya cubre la base de SAIP, apelaciones TTAIP, Primera Sala, Segunda Sala, expedientes TTAIP, resoluciones, cedulas, notificaciones, historial y reprocesos. Tambien quedaron cubiertos el consentimiento de datos personales en SAIP, el canal formal de notificacion con casilla electronica, la observacion/subsanacion SAIP formal, la ampliacion de plazo SAIP con informe y cronograma de entregas parciales, el encauzamiento SAIP dentro de 4 dias habiles, la liquidacion/cupon de pago para entrega fisica con archivo por no recojo, la apelacion externa sin SAIP local, la elevacion por entidad dentro de 2 dias habiles con omision acreditable y admision excepcional, la excepcion de inadmisibilidad notificada solo al ciudadano, descargos de entidad con suspension de plazo de resolucion, suspensiones adicionales por informe oral e informacion complementaria, constancias/acuses/validacion manual operativa para notificaciones TTAIP, cumplimiento de resolucion fundada o fundada en parte en 7 dias habiles, decisiones finales `ESTESE_A_LO_RESUELTO` y `NULIDAD_DEL_ACTO`, el reproceso con nueva cedula/nueva notificacion sin borrar la original y la validacion Newman/Postman con cedula dinamica. Las brechas del motor común de notificaciones y la integración SMTP configurable por variables de entorno están cubiertas; la integración real con casilla electrónica sigue pendiente de contrato API oficial.

## Brechas por regla

| Regla del documento oficial | Donde deberia vivir | Estado actual | Archivo relacionado | Recomendacion |
| --- | --- | --- | --- | --- |
| El DOCX es fuente mandatoria de reglas de negocio. | Docs, instrucciones IA, README funcional si aplica | Parcial | `.github/copilot-instructions.md`, `AGENTS.md`, `docs/business-rules/*` | Registrar regla mandatoria en instrucciones IA y usar estos documentos como base de implementacion. |
| Mantener nomenclaturas actuales salvo autorizacion. | Backend generators, docs, Postman, seed | Cubierto | `SolicitudService`, `ApelacionService`, `ExpedienteTtaipService`, `database/postgres/script_saip_db_postgres.sql` | No cambiar formatos ahora; documentar nomenclatura TTAIP oficial `NNNNN-AAAA` solo como referencia. |
| SAIP debe registrar datos minimos LPAG Art. 113. | DTO/formulario/backend validation | Parcial | `SolicitudDTO`, `SolicitudRestController`, `Solicitud` | Crear request DTO tipado y validar campos minimos; revisar domicilio/representante/anexos si entran al alcance. |
| Consentimiento de tratamiento de datos personales. | Frontend form, backend DTO/entity, Postman | Cubierto | `SolicitudDTO`, `Solicitud`, `nueva-saip.component.*`, Postman SAIP | Se agrego `consentimientoDatosPersonales` y se valida como obligatorio al crear SAIP. |
| Casilla electronica como medio de entrega/notificacion. | Backend entity/DTO, frontend form, notificaciones | Cubierto | `Solicitud`, `SolicitudDTO`, `nueva-saip.component.*`, Postman SAIP | Se agrego `canalNotificacion` con `CASILLA_ELECTRONICA`, se expone en DTO, se captura en frontend y se valida en la coleccion Postman. La evidencia operativa de notificaciones TTAIP queda cubierta; la integracion real con casilla electronica sigue fuera de alcance. |
| Entidad tiene 2 dias habiles para observar SAIP. | Service de SAIP, estado, auditoria | Cubierto | `ObservacionSolicitud`, `SolicitudService.observarSolicitud`, `SolicitudRestController`, frontend funcionario, Postman | Observacion formal con motivo, fecha limite de subsanacion, responsable, estado y trazabilidad. |
| Estado negocio `En tramite` posterior a revision. | Enum/maquina de estados SAIP | Descartado | `Solicitud.EstadoSolicitud` | No debe existir `EN_TRAMITE` como transición automática. Si la entidad no observa en 2 días hábiles, el trámite continúa y el plazo corre desde el día 1 en que ingresó la SAIP. |
| Subsanacion SAIP con 2 dias habiles desde notificacion. | Backend SAIP, frontend ciudadano, Postman | Cubierto | `ObservacionSolicitud`, `SolicitudService.subsanarSolicitud`, frontend ciudadano, Postman | El ciudadano subsana con comentario/documento; la solicitud vuelve a `EN_REVISION`. Si vence, se marca `NO_SUBSANADA` y la SAIP queda `CONCLUIDA`. |
| Ampliacion de plazo hasta el dia habil 2 y cronograma de entregas parciales. | Backend SAIP, entidad, notificaciones, frontend, Postman | Cubierto | `AmpliacionPlazoSolicitud`, `CronogramaEntregaParcialSolicitud`, `SolicitudService.registrarAmpliacion`, `SolicitudRestController`, frontend funcionario/ciudadano, Postman | Mantener validacion del dia habil 2, fechas progresivas, una ampliacion activa por SAIP y Problem Details para errores. |
| Encauzamiento en 4 dias habiles. | Backend SAIP, entidad, trazabilidad, frontend, Postman | Cubierto | `EncauzamientoSolicitud`, `SolicitudService.registrarEncauzamiento`, `SolicitudRestController`, `database/postgres/script_saip_db_postgres.sql`, frontend funcionario/ciudadano, Postman | Mantener validacion de entidad destino activa y distinta, plazo configurado de 4 dias habiles (`SAIP_ENCAUZAMIENTO`), alcance total/parcial, no duplicidad activa y Problem Details para errores. El mensaje de rechazo usa el valor configurado. |
| Liquidacion/cupon de pago para copias fisicas hasta dia 9. | Backend SAIP, pagos/costos, notificacion, frontend, Postman | Cubierto | `LiquidacionCostoSolicitud`, `SolicitudService.emitirLiquidacion`, `SolicitudRestController`, frontend funcionario/ciudadano, Postman | Se registra codigo, monto, concepto, notificacion, fecha limite de recojo, responsable, estado y trazabilidad. Solo aplica para entrega/reproduccion fisica y no permite duplicado activo. |
| Archivo por no recoger copias en 30 dias calendario. | Backend SAIP, accion manual/proceso operativo | Cubierto | `LiquidacionCostoSolicitud`, `SolicitudService.procesarLiquidacionesVencidas` | La fecha limite de recojo se calcula sumando 30 dias calendario desde la notificacion del cupon. Si vence sin recojo o sin acreditar el pago, la liquidacion queda `ARCHIVADA` y la SAIP `CONCLUIDA`. `PAGADA` ocurre al subir el comprobante con tipo `COMPROBANTE_PAGO`; actualizar la liquidacion a `PAGADA` se rechaza. |
| Entrega digital hasta dia 10 y notificacion tardia bajo responsabilidad. | Backend respuesta/notificacion | Parcial | `RespuestaService`, `Solicitud` | Registrar si respuesta/notificacion fue dentro o fuera de plazo. |
| Entrega total, parcial y denegatoria total. | Backend Respuesta | Cubierto parcial | `Respuesta.TipoRespuesta`, `RespuestaService` | `ENTREGA_TOTAL`, `ENTREGA_PARCIAL`, `DENEGACION_TOTAL` existen; mejorar causales/validacion para parcial. |
| Silencio administrativo negativo automatico. | Backend SAIP job/service | Cubierto parcial | `SolicitudService.detectarSilencioAdministrativo`, `Solicitud.isSilencioAdministrativo` | Falta verificar scheduler o job de ejecucion periodica. |
| Apelacion por denegatoria expresa: 15 dias. | Backend rules, frontend, docs | Duda | docs actuales, frontend dashboard, `AyudaPublicaRestController` | Resolver contradiccion: tabla dice calendario, Art. 34.2 dice habiles. No cambiar codigo sin decision legal/producto. |
| Apelacion por denegatoria tacita sin plazo perentorio. | Backend/frontend | Parcial | `Solicitud`, frontend utils | Documentado; verificar que frontend no bloquee por plazo en SAIP vencida. |
| Apelacion presentada ante entidad con elevacion en 2 dias. | Backend TTAIP/entidad/frontend/Postman | Cubierto | `ElevacionApelacionTtaip`, `ElevacionApelacionTtaipService`, `ApelacionRestController`, frontend ciudadano/funcionario, Postman | Mantener flujo directo compatible. La via ante entidad reserva numero, usa `PENDIENTE_ELEVACION`, calcula 2 dias habiles, registra cargo y trazabilidad, abre expediente solo al elevar o admitir excepcionalmente una omision acreditada. |
| Apelacion directa al TTAIP. | Backend/frontend | Cubierto | `ApelacionRestController.crear` | Flujo actual crea apelacion y expediente directo en `EN_CALIFICACION_1`. |
| Apelacion de SAIP fuera de plataforma. | Backend/frontend/Postman | Cubierto | `ApelacionRestController.crearExterna`, `Apelacion`, frontend ciudadano/TTAIP, Postman | `POST /api/apelaciones/externa` registra origen `EXTERNA`, ciudadano, entidad catalogada o datos externos, solicitud original, cargo cuando corresponde, respuesta expresa o evidencia de silencio y fundamentos. Crea expediente en `EN_CALIFICACION_1` sin SAIP ficticia. |
| Expediente TTAIP como agregado principal. | Backend/domain/database | Cubierto parcial | `ExpedienteTtaip`, `ExpedienteTtaipService`, seed | Ya relaciona apelacion, sala, miembros, resoluciones, notificaciones, historial y reprocesos. |
| Primera y Segunda Sala TTAIP. | Backend/database/frontend | Cubierto | `SalaTtaip`, `MiembroTTAIP`, `database/postgres/script_saip_db_postgres.sql` | Seed tiene ambas salas y miembros reales; mantener validacion en frontend. |
| Schema y seed PostgreSQL controlados. | `database/postgres/script_saip_db_postgres.sql` | Cubierto | Script oficial idempotente y `spring.sql.init.mode=never` | Ejecutar el schema explicitamente; Spring Boot no carga `data.sql`. |
| Resolucion TTAIP con sufijo de sala. | Backend generator/seed | Cubierto | `ExpedienteTtaipService.generarNumeroResolucion`, seed | Mantener formato vigente con sala. |
| Cedulas con mismo numero base para ciudadano y entidad. | Backend TTAIP/seed | Cubierto parcial | `ExpedienteTtaipService.generarNumeroCedula`, `CedulaNotificacion`, seed | Servicio genera dos cedulas por resolucion; revisar concurrencia/secuencia. |
| Inadmisibilidad se notifica solo al ciudadano. | Backend TTAIP | Cubierto | `ExpedienteTtaipService.registrarResolucion` | La decision `INADMISIBLE` genera cedula/notificacion solo para `CIUDADANO`; las demas resoluciones mantienen la regla general. |
| Notificacion de admisibilidad a ciudadano y entidad. | Backend TTAIP | Cubierto | `ExpedienteTtaipService`, `NotificacionTtaip`, `TTAIPRestController`, frontend TTAIP, Postman | Existe notificacion para ambos y ahora registra constancia, acuse, evidencia, resultado, validacion manual y trazabilidad. |
| Descargos de entidad en 7 dias habiles. | Backend TTAIP/frontend/Postman | Cubierto | `DescargoEntidadTtaip`, `SuspensionPlazoTtaip`, `ExpedienteTtaipService`, `TTAIPRestController`, frontend TTAIP, Postman | Se requiere descargo solo tras admision valida, se calcula plazo de 7 dias habiles, se evita duplicado activo, se registra presentacion o vencimiento y se conserva trazabilidad. |
| Suspension por descargos, informe oral o informacion complementaria. | Backend TTAIP/frontend/Postman | Cubierto | `SuspensionPlazoTtaip`, `ExpedienteTtaip.fechaLimiteResolucion`, `ExpedienteTtaipService`, `TTAIPRestController`, frontend TTAIP, Postman | `SuspensionPlazoTtaip` soporta `DESCARGOS_ENTIDAD`, `INFORME_ORAL` e `INFORMACION_COMPLEMENTARIA`; el sistema valida expediente en resolucion, evita duplicados activos por tipo, calcula 3 dias habiles para suspensiones adicionales, permite cancelarlas sin borrar trazabilidad y recalcula la fecha limite de resolucion. |
| Primera calificacion en 7 dias habiles. | Backend/frontend/docs | Cubierto parcial | `TTAIPService`, frontend TTAIP | Se modela estado y resolucion; falta control/alerta estricta de plazo. |
| Segunda calificacion condicional tras subsanacion. | Backend/frontend | Cubierto | `ApelacionRestController.subsanar`, `TTAIPService.admitirApelacion` | Flujo pasa a `EN_CALIFICACION_2` y luego a notificacion/resolucion. |
| No subsanar: tener por no presentado. | Backend TTAIP | Cubierto | `TTAIPService.declararTenerPorNoPresentado` | Revisar que se emita como resolucion final o equivalente segun criterio legal. |
| Improcedencia como rechazo definitivo. | Backend TTAIP | Cubierto | `TTAIPService.inadmitirApelacion`, `declararImprocedenteFinal` | Mantener diferencia `INADMISIBLE` vs `IMPROCEDENTE`. |
| Resolucion final en 10 dias habiles desde notificacion valida de admisibilidad. | Backend TTAIP | Parcial | `TTAIPService.notificarSegundaCalificacion`, `ExpedienteTtaip.fechaLimiteResolucion`, `SuspensionPlazoTtaip`, `NotificacionTtaip` | El plazo se calcula con 10 dias habiles y suma suspensiones por descargos, informe oral e informacion complementaria. `NotificacionTtaip` ya identifica notificaciones `ENTREGADA` o `VALIDADA`; falta ligar de forma estricta todos los inicios de plazo a esa validacion. |
| Decisiones finales: Fundado, Fundado en parte, Infundado, Infundado en parte, Improcedente, Sustraccion, Desistimiento. | Backend TTAIP | Cubierto | `Resolucion.DecisionResolucion`, `TTAIPService` | Ya existen endpoints/decisiones para estos resultados. |
| Decisiones finales: Estese a lo resuelto y Nulidad del acto. | Backend TTAIP/frontend/Postman | Cubierto | `Resolucion.DecisionResolucion`, `Apelacion.EstadoApelacion`, `TTAIPService`, `TTAIPRestController`, frontend TTAIP, Postman | Se agregaron decisiones finales `ESTESE_A_LO_RESUELTO` y `NULIDAD_DEL_ACTO`, estados finales dedicados, sustento/observacion, generacion normal de cedulas/notificaciones para ciudadano y entidad publica, historial y validacion Newman. |
| Cumplimiento de resolucion fundada en 7 dias habiles. | Backend TTAIP/entidad/frontend/Postman | Cubierto | `CumplimientoResolucionTtaip`, `ExpedienteTtaipService`, `TTAIPRestController`, frontend TTAIP, Postman | Se modela seguimiento de cumplimiento para resoluciones finales `FUNDADO`/`FUNDADO_EN_PARTE`, evidencia o referencia documental, observacion/cierre por TTAIP, vencimiento operativo y trazabilidad. |
| Notificacion por correo con constancia y acuse automatico. | Backend notificaciones/frontend/Postman | Cubierto operativo | `NotificacionTtaip`, `MotorNotificacionesService`, `ExpedienteTtaipService`, `TTAIPRestController`, frontend TTAIP, Postman | Se agregaron constancia de envio, codigo de envio/constancia, acuse automatico, estado de acuse, resultado, evidencia, responsable y trazabilidad. El motor comun incluye proveedor SMTP real configurable mediante variables de entorno y proveedor `MOCK` para local/Newman. |
| Notificacion fisica si falla correo. | Backend notificaciones/reproceso | Cubierto parcial | `NotificacionTtaip`, `ReprocesoNotificacion`, `ExpedienteTtaipService`, Postman | Un acuse `FALLIDO` o `NO_RECIBIDO` deja la notificacion como `FALLIDA` y permite reproceso por el medio correspondiente. Aun no hay motor automatico de canal alterno. |
| Validacion manual de notificacion correcta antes de avanzar. | Backend/frontend TTAIP/Postman | Cubierto operativo | `NotificacionTtaip`, `TTAIPRestController`, frontend TTAIP, Postman | Se agrego endpoint de validacion manual con sustento obligatorio, responsable, fecha, observacion, evidencia y trazabilidad. Falta conectar todas las transiciones futuras a esta validacion cuando sea juridicamente necesario. |
| Reprocesar notificacion defectuosa sin borrar original. | Backend/database/Postman | Cubierto | `ReprocesoNotificacion`, `ExpedienteTtaipService`, `TTAIPRestController`, seed, Postman | El reproceso marca la notificacion original como fallida, crea nueva cedula para el mismo destinatario, registra nueva notificacion y conserva la cedula original. |
| Historial y auditoria del tramite TTAIP. | Backend/database | Cubierto parcial | `HistorialTtaip`, `ExpedienteTtaipService`, seed | Se registran eventos clave, incluidos descargos, suspensiones, cumplimientos y reprocesos; sigue pendiente una auditoria transversal mas fina si se requiere trazabilidad legal avanzada. |
| Newman/Postman debe reflejar reglas oficiales implementadas. | Postman | Cubierto | `postman/SAIP-API-Collection-Complete.json`, `postman/SAIP-API-Environment-Complete.json`, `postman/newman.config.json` | La coleccion valida reproceso con cedula dinamica, descargos TTAIP, suspensiones adicionales, constancia de envio, acuse entregado/fallido, Problem Details para acuse invalido, validacion manual, consulta de evidencia, seguimiento de cumplimiento de resolucion fundada y motor comun `MOCK` SAIP/TTAIP con variables dinamicas. |
| Ayuda publica debe mostrar plazos oficiales. | Backend/frontend docs | Duda | `AyudaPublicaRestController`, frontend ayuda | La ampliacion SAIP ya refleja informe y cronograma hasta el dia habil 2. Queda resolver la contradiccion legal de apelacion expresa: 15 calendario vs. 15 habiles. |

## Reglas ya cubiertas

- Generacion de numero SAIP `SAIP-AAAA-NNNNN`.
- Generacion de expediente TTAIP `NNNNN-AAAA-JUS/TTAIP`.
- Inicio directo de apelacion ciudadana en primera calificacion.
- Estados base de SAIP: recepcionada, revision, pendiente informacion, respondida, denegada, concluida, vencida.
- Observacion/subsanacion SAIP formal con plazo de 2 dias habiles, comentario/documento, estado y trazabilidad.
- Ampliacion de plazo SAIP con motivo, informe, fecha de notificacion, plazo original, plazo ampliado, cronograma de entregas parciales y trazabilidad.
- Encauzamiento SAIP con entidad origen/destino, alcance `TOTAL`/`PARCIAL`, plazo de 4 dias habiles y trazabilidad.
- Liquidacion/cupon de pago SAIP para entrega o reproduccion fisica, con notificacion hasta el dia 9, plazo de recojo de 30 días calendario, pago/recojo y archivo por no recojo.
- Silencio administrativo negativo como deteccion de vencimiento.
- Tipos de respuesta SAIP principales.
- Primera y Segunda Sala TTAIP con miembros reales en seed.
- Expediente TTAIP como agregado principal inicial.
- Resoluciones por tipo: primera calificacion, segunda calificacion y resolucion final.
- Cedulas y notificaciones asociadas a resoluciones.
- Destinatarios `CIUDADANO` y `ENTIDAD_PUBLICA`.
- Historial TTAIP y reprocesos de notificacion.
- Descargos de entidad TTAIP con plazo de 7 dias habiles, presentacion, vencimiento y trazabilidad.
- Suspension de plazo de resolucion por descargos de entidad y recalculo de fecha limite.
- Suspension adicional por informe oral e informacion complementaria, cada una por 3 dias habiles, con solicitante, motivo, responsable, cancelacion opcional y trazabilidad.
- Constancia de envio, acuse automatico, evidencia, resultado, validacion manual y trazabilidad para `NotificacionTtaip`.
- Cumplimiento de resolucion final `FUNDADO` o `FUNDADO_EN_PARTE` en 7 dias habiles, con evidencia de entidad, observacion/cierre TTAIP, vencimiento operativo y trazabilidad.
- Decisiones finales TTAIP `ESTESE_A_LO_RESUELTO` y `NULIDAD_DEL_ACTO` con estados finales dedicados, sustento especifico, cedulas/notificaciones generales y trazabilidad.
- Apelacion externa sin SAIP local con origen `EXTERNA`, documentos/referencias de la solicitud original, denegatoria expresa o tacita y expediente TTAIP directo en primera calificacion.
- Elevacion formal por entidad en 2 dias habiles, con cargo, estado previo al expediente TTAIP, vencimiento, comunicacion ciudadana de omision y admision excepcional.
- Consentimiento obligatorio de tratamiento de datos personales en SAIP.
- Canal formal de notificacion de SAIP, incluyendo `CASILLA_ELECTRONICA`.
- Inadmisibilidad TTAIP notificada solo al ciudadano/recurrente.
- Reproceso de notificacion con nueva cedula y nueva notificacion, conservando la cedula original.
- Newman/Postman con cedula dinamica para reprocesos TTAIP.
- RFC 9457 / Problem Details mejorado.
- Newman/Postman validado previamente.

## Reglas faltantes o parciales prioritarias

1. Definir legalmente el plazo de apelacion por denegatoria expresa: calendario vs habiles.
2. Integrar `CASILLA_ELECTRONICA` real cuando exista contrato API oficial; el adapter actual responde `NO_DISPONIBLE` de forma explicita.
3. Definir e implementar fallback automatico de canal cuando producto/legal apruebe su politica operativa.
4. Ligar estrictamente todas las transiciones legales dependientes de notificacion a evidencia `ENTREGADA` o `VALIDADA`.

## Cambios implementados en esta iteracion

Se implementaron brechas prioritarias y seguras: consentimiento de datos personales en SAIP, canal formal de notificacion con casilla electronica, observacion/subsanacion SAIP formal con plazo y trazabilidad, ampliacion de plazo SAIP con informe y cronograma de entregas parciales, encauzamiento SAIP con entidad origen/destino y alcance total/parcial dentro de 4 dias habiles, liquidacion/cupon de pago para entrega fisica con pago, recojo y archivo por no recojo, apelacion externa sin SAIP local con expediente TTAIP directo en primera calificacion, descargos de entidad TTAIP con suspension de plazo de resolucion, informe oral e informacion complementaria con suspension adicional de 3 dias habiles, constancia de envio, acuse automatico, evidencia y validacion manual de notificaciones TTAIP, cumplimiento de resolucion fundada o fundada en parte en 7 dias habiles, decisiones finales `ESTESE_A_LO_RESUELTO` y `NULIDAD_DEL_ACTO`, excepcion de cedula/notificacion solo al ciudadano para inadmisibilidad, reproceso de notificacion fallida con nueva cedula y nueva notificacion vinculadas, conservacion de la cedula original, motor comun de notificaciones SAIP/TTAIP con intentos persistidos, proveedor `MOCK` local/Newman y SMTP configurable, y Postman/Newman con cedula dinamica generada durante el flujo. Las reglas restantes marcadas como `Falta` o `Parcial` requieren implementacion planificada, pruebas backend, actualizacion de Postman y, cuando aplique, ajuste visual/funcional de frontend.
