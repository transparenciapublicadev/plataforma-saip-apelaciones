# Verificación de humo en Azure (`yaiku-api` y `yaiku-web`)

- **Fecha de verificación (Lima / UTC):** `2026-12-09 22:50 -05:00` (`2026-12-10T03:50Z`)
- **Rama y commit desplegado:** `develop` — `002de57c7931cc44d3137471ca1947254df70a68` (`002de57`)
- **Grupo de recursos / Plan App Service:** `rg-yaiku` / `plan-yaiku` — SKU **`B1` (`Basic`, capacidad `1`)**, compartido por `yaiku-api` y `yaiku-web`
- **Always On:** disponible en `B1` y **activo (`true`)** en `yaiku-api` y `yaiku-web`
- **Ajuste autorizado de configuración en `yaiku-api`:** `WEBSITES_CONTAINER_START_TIME_LIMIT=600` (única variable añadida; verificadas las 29 claves previas sin bajas ni cambios adicionales; `applicationLogs.fileSystem.level=Off` conservado)
- **Motor PostgreSQL en Azure (`yaiku-pg`):** `PostgreSQL 18.6 on x86_64-pc-linux-gnu, compiled by gcc (GCC) 13.2.0, 64-bit` (paridad exacta con el clúster local desechable `18.6` usado en el sello y ensayo)

## Imágenes desplegadas (GHCR)

| Servicio | Imagen anterior | Imagen desplegada | Digest verificado en GHCR | Arranque en frío observado (sonda / `Site started`) |
|---|---|---|---|---|
| `yaiku-api` | `ghcr.io/transparenciapublicadev/yaiku-api:e8e92ad-20261127` | `ghcr.io/transparenciapublicadev/yaiku-api:002de57` | `sha256:3c56557989fc0239104f464e91b979e3122769be4f338182cc2b33e8c0f840a4` | Sonda: `149.4 s` / Creación→`Site started`: `152.0 s` (`0` `ContainerTimeout`; 9× HTTP `200` sostenidos durante `126 s`) |
| `yaiku-web` | `ghcr.io/transparenciapublicadev/yaiku-web:e8e92ad-20261127` | `ghcr.io/transparenciapublicadev/yaiku-web:002de57` | `sha256:3ffaf4c4f4cf2a5d9aa16fbb8e5efd31942729fd08b660cbf367704dfc6ad477` | Sonda: `3.6 s` / Creación→`Site started`: `8.0 s` (`0` `ContainerTimeout`; 9× HTTP `200` sostenidos durante `127 s`) |

## Respaldo pre-despliegue y migraciones

- **Volcado pre-despliegue (fuera del repositorio):** `yaiku-predeploy-20261209-201020.dump` (`241,722` bytes, `pg_restore --list`: `441` entradas)
- **SHA-256 del volcado:** `15CFE581A451EC90CEB21712F33485C60132CBA9BFAB84E72CA6B2EADC1466F1`
- **Migraciones aplicadas por Flyway al desplegar:** `1` — `V29__plazos_calificacion_y_recojo.sql` (`installed_rank=29`, `success=true`, `installed_on=2026-12-09 22:11:36.118037`). Total en `flyway_schema_history`: `29` filas, `0` fallidas.
- **`configuracion_sistema` (`id = 1`):**
  - Antes del despliegue: `plazo_ttaip_calificacion = 3`, `plazo_recojo_informacion = 5` (`plazo_saip_respuesta = 10`, `plazo_saip_liquidacion_pago = 30`).
  - Después del despliegue: `plazo_ttaip_calificacion = 7`, `plazo_recojo_informacion = 30` (`plazo_saip_respuesta = 10`, `plazo_saip_liquidacion_pago = 30`).

## Resultados del humo en Azure

| Comprobación | Resultado | Evidencia |
|---|---|---|
| HTTPS válido (`yaiku-api.azurewebsites.net`) | **OK** | TLS `1.2`, sujeto `CN=*.azurewebsites.net`, emisor `Microsoft TLS G2 RSA CA OCSP 04`, vigencia `2026-12-03` a `2027-06-01`. |
| Salud backend (`GET /api/public/ayuda`) | **OK (`200`)** | Respuesta `200` sostenida (`9` sondeos en `126 s`) tras `Site started`. |
| Bloqueo de endpoints E2E en producción | **OK (`403`)** | `PUT /api/e2e/reloj` sin cabecera = `403`; con `X-Yaiku-E2e` = `403`; `POST /api/e2e/reloj/vencimientos` = `403`. |
| Exposición de OpenAPI / Swagger (solo reporte) | **No expuesto (`404`)** | `GET /v3/api-docs` = `404`; `GET /swagger-ui/index.html` = `404`. |
| Consulta pública sin datos personales | **OK (`200`)** | `GET /api/solicitudes/publica/expediente?expediente=SAIP-2026-10001` = `200`, `Cache-Control: no-store`, `ciudadano` enmascarado (`D*** A*** L*** S***`), sin correos, sin DNI de 8 dígitos, sin domicilio, asunto ni documentos. |
| Frontend carga (`/` y `/login`) | **OK (`200`)** | `GET https://yaiku-web.azurewebsites.net/` = `200` (contiene `Yaiku`), `GET /login` = `200` (9× `200` sostenidos en `127 s`). |
| Proxy frontend → API (`/api/public/ayuda`) | **OK (`200`)** | `GET https://yaiku-web.azurewebsites.net/api/public/ayuda` = `200`. |
| Exclusión de PDFs de referencia en web | **OK** | `GET https://yaiku-web.azurewebsites.net/assets/docs/Mapa_Integral_Procesos_SAIP_TTAIP_OFICIAL.pdf` devuelve `text/html; charset=UTF-8` (fallback SPA, no `application/pdf`). |
| CORS desde `https://yaiku-web.azurewebsites.net` | **OK (`200`)** | `OPTIONS` y `GET` a `https://yaiku-api.azurewebsites.net/api/public/ayuda` devuelven `Access-Control-Allow-Origin: https://yaiku-web.azurewebsites.net` sin modificar `CORS_ALLOWED_ORIGIN_PATTERNS`. |
| Login y ocultamiento de documentos internos del Tribunal para una entidad ajena | **Pendiente de comprobación manual** | No se proporcionaron cuentas de prueba ni se crearon usuarios en la BD real. |

## Pasos para la comprobación manual pendiente

1. Abrir `https://yaiku-web.azurewebsites.net/login` e iniciar sesión con una cuenta real de **ciudadano** y verificar carga del panel y cierre de sesión.
2. Iniciar sesión con una cuenta de **funcionario de una entidad ajena** a un expediente TTAIP con documentos internos (p. ej., actas/proyectos/notificaciones no publicadas del Tribunal) y confirmar en la vista de detalle y en la red del navegador que los documentos internos del Tribunal no se listan ni permiten descarga (`403`/`404`).
3. Iniciar sesión con una cuenta **TTAIP** y confirmar que los mismos documentos internos sí permanecen visibles para el Tribunal y que las nuevas solicitudes/calificaciones reflejan la configuración vigente (`7` días hábiles de calificación TTAIP y `30` días calendario de recojo).
