# Archivos en el bucket (backend) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que el backend guarde y entregue archivos (documentos de técnico/proveedor y comprobante de consignación) en un bucket S3 privado de Railway.

**Architecture:** Puerto `AlmacenArchivos` en `shared/domain` con adaptador S3 (AWS SDK v2) y un doble en memoria para pruebas. Las subidas son multipart al backend, que valida el contenido y genera la clave. Las consultas devuelven un enlace prefirmado de 5 minutos. Sin variables del bucket la app arranca y las rutas de archivo responden 503.

**Tech Stack:** Spring Boot 4, Java 25, JPA + Flyway, AWS SDK v2 `software.amazon.awssdk:s3` (dependencia nueva), JUnit 5 + Testcontainers.

**Spec:** `docs/superpowers/specs/2026-11-27-archivos-bucket-design.md` (solo el paso 1 «Backend»; web y app tendrán planes aparte, cada paso funciona sin el siguiente).

## Global Constraints

- Formatos: JPG, PNG, PDF. Máximo 10 MB. El tipo se decide por los primeros bytes del archivo, nunca por extensión ni `Content-Type` del cliente.
- Claves: `documentos/tecnicos/{tecnicoId}/{uuid}.{ext}`, `documentos/proveedores/{proveedorId}/{uuid}.{ext}`, `comprobantes/{liquidacionId}/{uuid}.{ext}`. El nombre original no entra en la clave.
- Reemplazar guarda un objeto nuevo; el anterior no se borra.
- Enlace temporal: 5 minutos; no se guarda ni se loguea. La clave nunca sale en una respuesta; las listas exponen `tieneArchivo: boolean`.
- Reemplazo de documento: siempre permitido si no tiene archivo; con archivo, solo mientras la cuenta no esté aprobada (409 si no). Comprobante: reemplazable solo en `PENDIENTE_CONSIGNACION` o `RECHAZADA`.
- Las declaraciones y la referencia sin archivo siguen aceptándose (apps antiguas). `comprobanteUrl` sigue guardando la referencia.
- Permisos existentes sin cambios; rutas nuevas antes de la regla `/api/admin/**` en `SecurityConfig`.
- Variables solo por entorno, documentadas en `backend/.env.example`; ningún secreto en el repo ni en logs (BE-S1). Sin `getMessage()` de infraestructura al cliente (BE-E1).
- Migración `V24__…sql` append-only. Todo endpoint nuevo: test de 401, 403 y camino feliz (GUIA-BACKEND §5).
- Copy de errores en español, tuteo. No tocar `frontend/`. Un commit por tarea: `tipo(ámbito): mensaje` en español.

## Review Focus

- Archivo de 0 bytes → 400 «archivo vacío», no un objeto vacío en el bucket (Task 2).
- Archivo `.pdf` cuyo contenido es otra cosa (p. ej. ejecutable) → 400 (Task 2).
- Petición multipart sin la parte `archivo` → 400, no 500 (Task 4).
- Documento de otro técnico/proveedor, o `docId` inexistente → no se sube ni se entrega nada (Tasks 4–6).
- El bucket falla (S3 lanza error) → 502 con mensaje genérico, sin detalle del SDK (Task 1).

## File Structure

- `shared/domain/AlmacenArchivos.java` — puerto.
- `shared/domain/ArchivoValidado.java`, `ArchivoInvalidoException`, `AlmacenNoConfiguradoException`, `AlmacenFallidoException` — tipos del puerto/validación.
- `shared/infrastructure/storage/ValidadorArchivo.java` — valida y clasifica un `MultipartFile`.
- `shared/infrastructure/storage/S3AlmacenArchivos.java`, `AlmacenArchivosConfig.java`, `AlmacenArchivosProperties.java` — adaptador y wiring.
- `shared/infrastructure/api/EnlaceArchivoApiResponse.java` — `record (String url, Instant venceEn)`.
- `src/test/java/com/sena/cold_day/support/AlmacenArchivosEnMemoria.java` — doble de pruebas.
- `db/migration/V24__archivos_adjuntos.sql`.
- Casos de uso y controladores existentes de `tecnicos`, `proveedores`, `administracion`.

---

### Task 1: Puerto, adaptador S3 y configuración

**Files:**
- Modify: `backend/build.gradle`, `backend/src/main/resources/application.properties`, `backend/.env.example`, `shared/errors/GlobalControllerAdvice.java`
- Create: `shared/domain/AlmacenArchivos.java`, `AlmacenNoConfiguradoException.java`, `AlmacenFallidoException.java`, `shared/infrastructure/storage/{S3AlmacenArchivos,AlmacenArchivosConfig,AlmacenArchivosProperties}.java`, `src/test/.../support/AlmacenArchivosEnMemoria.java`
- Test: `src/test/.../shared/infrastructure/storage/AlmacenArchivosConfigTest.java`

**Interfaces:**
- Produces:
  - `interface AlmacenArchivos { void guardar(String clave, byte[] contenido, String tipoContenido); URI enlaceTemporal(String clave, Duration vigencia); }`
  - `AlmacenNoConfiguradoException` → 503; `AlmacenFallidoException` → 502 (mensaje genérico «No pudimos acceder al almacenamiento de archivos»; el detalle solo al log).
  - `AlmacenArchivosEnMemoria implements AlmacenArchivos` con `Map<String, byte[]> objetos()` y `@Primary` solo en el contexto de pruebas (sin tocar la red).

- [ ] **Step 1: Test** `sinVariablesElBeanLanzaNoConfigurado`: con `app.storage.bucket` vacío, el bean `AlmacenArchivos` existe y `guardar(...)` y `enlaceTemporal(...)` lanzan `AlmacenNoConfiguradoException`. `conVariablesSeConstruyeElClienteS3`: con endpoint/región/bucket/llaves de prueba, el bean es `S3AlmacenArchivos` y `enlaceTemporal("a/b.pdf", Duration.ofMinutes(5))` devuelve una URL prefirmada cuyo host empieza por el bucket y que contiene `X-Amz-Expires=300` (la prefirma es local, no requiere red).
- [ ] **Step 2:** Correr `./gradlew test --tests "*AlmacenArchivosConfigTest*"`; esperado: FAIL (clases no existen).
- [ ] **Step 3:** Añadir `implementation 'software.amazon.awssdk:s3'` con el BOM de AWS SDK v2 (`platform('software.amazon.awssdk:bom:<última 2.x estable>')`). `AlmacenArchivosProperties` (`@ConfigurationProperties("app.storage")`: `endpoint, region, bucket, accessKey, secretKey`) mapeadas en `application.properties` a `STORAGE_ENDPOINT`, `STORAGE_REGION`, `STORAGE_BUCKET`, `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY` con valor vacío por defecto. `AlmacenArchivosConfig` crea `S3AlmacenArchivos` (cliente con `forcePathStyle(false)` — Railway usa el bucket como subdominio) si hay bucket, o un adaptador que lanza `AlmacenNoConfiguradoException` si no. `S3AlmacenArchivos` captura `SdkException`, la loguea a ERROR sin la URL y lanza `AlmacenFallidoException`. Registrar las dos excepciones en `GlobalControllerAdvice` con `ApiError` (503 y 502).
- [ ] **Step 4:** Documentar las cinco variables en `backend/.env.example` (sin valores reales). Correr el test; esperado: PASS.
- [ ] **Step 5:** `node scripts/check-backend-rules.mjs` OK. Commit: `feat(backend): almacén de archivos S3 detrás de un puerto`.

---

### Task 2: Validador de archivos

**Files:**
- Create: `shared/domain/ArchivoInvalidoException.java`, `shared/domain/ArchivoValidado.java`, `shared/infrastructure/storage/ValidadorArchivo.java`
- Modify: `GlobalControllerAdvice.java` (400 para `ArchivoInvalidoException`, mensaje propio)
- Test: `shared/infrastructure/storage/ValidadorArchivoTest.java`

**Interfaces:**
- Produces: `record ArchivoValidado(byte[] contenido, String tipoContenido, String extension)` (`image/jpeg`/`jpg`, `image/png`/`png`, `application/pdf`/`pdf`); `@Component ValidadorArchivo { ArchivoValidado validar(MultipartFile archivo) }`; `ArchivoInvalidoException(String mensajeUsuario)`.

- [ ] **Step 1: Tests** (`MockMultipartFile`): JPEG (`FF D8 FF`), PNG (`89 50 4E 47 0D 0A 1A 0A`) y PDF (`%PDF-`) válidos devuelven tipo y extensión correctos; nombre `foto.pdf` con contenido PNG se clasifica como PNG (gana el contenido); 0 bytes → `ArchivoInvalidoException` «El archivo está vacío»; 10 MB + 1 → «El archivo supera 10 MB»; exactamente 10 MB válido; bytes de un ejecutable (`MZ…`) con nombre `.pdf` y `Content-Type: application/pdf` → «Solo se aceptan JPG, PNG o PDF»; `archivo == null` → mismo error que vacío.
- [ ] **Step 2:** Correr `--tests "*ValidadorArchivoTest*"`; esperado: FAIL.
- [ ] **Step 3:** Implementar `validar` leyendo los bytes una sola vez; el límite también se fija en `spring.servlet.multipart.max-file-size=10MB` / `max-request-size=11MB` en `application.properties`. Una subida que exceda el límite de Spring (`MaxUploadSizeExceededException`) también debe terminar en 400 con el mismo mensaje: manejarla en `GlobalControllerAdvice`.
- [ ] **Step 4:** Correr el test; esperado: PASS. Añadir test `subidaMasGrandeQueElLimiteDeSpringDevuelve400` en un `@WebMvcTest`/MockMvc mínimo si ya existe patrón; si no, cubrirlo en Task 4.
- [ ] **Step 5:** Commit: `feat(backend): validación de archivos JPG/PNG/PDF por contenido`.

---

### Task 3: Migración V24 y columnas

**Files:**
- Create: `backend/src/main/resources/db/migration/V24__archivos_adjuntos.sql`
- Modify: `DocumentoTecnicoJpaEntity`, `DocumentoProveedorJpaEntity`, `LiquidacionJpaEntity`; dominio `DocumentoTecnico`, `DocumentoProveedor`, `Liquidacion`
- Test: `DocumentoTecnicoTest` (existente), nuevo `ArchivoAdjuntoPersistenciaIT` o extensión de ITs existentes de los tres repositorios

**Interfaces:**
- Produces: en las tres tablas (`documento_tecnico`, `documento_proveedor`, `liquidacion`): `archivo_clave VARCHAR(300) NULL`, `archivo_tipo VARCHAR(50) NULL`, `archivo_cargado_en TIMESTAMPTZ NULL` (`ADD COLUMN IF NOT EXISTS`). En dominio: `record ArchivoAdjunto(String clave, String tipoContenido, Instant cargadoEn)` en `shared/domain`, campo `ArchivoAdjunto archivo` (nullable) con `boolean tieneArchivo()` y `void adjuntar(ArchivoAdjunto)` en los tres agregados/entidades.

- [ ] **Step 1: Tests:** cada entidad nueva sin archivo → `tieneArchivo() == false`; tras `adjuntar(...)` y round-trip por el repositorio (Testcontainers) clave, tipo y fecha se conservan; entidades antiguas (fila sin columnas) se leen con `archivo == null`.
- [ ] **Step 2:** Correr; esperado: FAIL.
- [ ] **Step 3:** Escribir V24 y mapear columnas en las tres JPA entities (`ddl-auto=validate`); `fromDomain`/`toDomain` copian el adjunto. Los constructores existentes de dominio conservan su firma (adjunto = null) para no romper tests.
- [ ] **Step 4:** Correr `./gradlew test` completo (Docker); esperado: verde, incluido el job de dry-run de migraciones.
- [ ] **Step 5:** Commit: `feat(backend): columnas de archivo adjunto (V24)`.

---

### Task 4: Documentos de técnico (subir y ver)

**Files:**
- Create: `tecnicos/application/usecases/AdjuntarArchivoDocumentoTecnicoUseCase.java`, `…/ObtenerArchivoDocumentoTecnicoUseCase.java`, `shared/infrastructure/api/EnlaceArchivoApiResponse.java`
- Modify: `TecnicoController.java`, `DocumentoTecnicoApiResponse.java` (añade `boolean tieneArchivo`), `SecurityConfig.java` si hace falta
- Test: `tecnicos/infrastructure/api/controllers/TecnicoArchivoControllerIT.java`

**Interfaces:**
- Consumes: `AlmacenArchivos`, `ValidadorArchivo`, `ArchivoAdjunto` (Tasks 1–3); `DocumentoTecnicoRepository` y `TecnicoRepository` existentes.
- Produces:
  - `DocumentoTecnico adjuntar(UsuarioId usuarioId, Long docId, ArchivoValidado archivo)`; reglas: el documento debe pertenecer al técnico del usuario (si no, `AccessDeniedException` → 403, igual que `autorizacion.tecnicoDelPrincipal`); si ya tiene archivo y `EstadoValidacion == APROBADO` → excepción de dominio → 409 «Tu cuenta ya está aprobada: no puedes reemplazar este documento».
  - `EnlaceArchivoApiResponse obtener(TecnicoId tecnicoId, Long docId)`; 404 si el documento no es de ese técnico o no tiene archivo.
  - `POST /api/tecnicos/me/documentos/{docId}/archivo` (`hasRole('TECNICO')`, multipart parte `archivo`) → `DocumentoTecnicoApiResponse`.
  - `GET /api/tecnicos/{id}/documentos/{docId}/archivo` (`hasAuthority('VALIDAR_DOCUMENTACION')`) → `EnlaceArchivoApiResponse`.

- [ ] **Step 1: Tests** (MockMvc + `AlmacenArchivosEnMemoria`): sin token 401 y rol cliente 403 en ambas rutas; técnico sube PDF válido → 200, `tieneArchivo=true`, clave guardada empieza por `documentos/tecnicos/{tecnicoId}/` y no aparece en el JSON; segunda subida con cuenta `PENDIENTE` reemplaza (hay 2 objetos en el almacén); segunda subida con cuenta `APROBADO` → 409; `docId` de otro técnico → 403 y almacén intacto; sin parte `archivo` → 400; archivo inválido → 400; RR. HH. con `VALIDAR_DOCUMENTACION` obtiene `{url, venceEn}` con `venceEn` ≈ ahora + 5 min; documento sin archivo → 404; bucket sin configurar → 503; la lista `GET /me/documentos` marca `tieneArchivo` correctamente.
- [ ] **Step 2:** Correr `--tests "*TecnicoArchivoControllerIT*"`; esperado: FAIL.
- [ ] **Step 3:** Implementar casos de uso (`@Transactional`; `readOnly` el de consulta). La clave se genera con `UUID.randomUUID()` + `extension` del `ArchivoValidado`. Guardar primero en el bucket y después persistir la clave; si la BD falla queda un objeto huérfano (aceptado: no se borra nada). El enlace no se loguea.
- [ ] **Step 4:** Correr el IT y `node scripts/check-backend-rules.mjs`; esperado: PASS / OK.
- [ ] **Step 5:** Commit: `feat(tecnicos): adjuntar y consultar el archivo de cada documento`.

---

### Task 5: Documentos de proveedor (subir y ver)

**Files:**
- Create: `proveedores/application/usecases/AdjuntarArchivoDocumentoProveedorUseCase.java`, `…/ObtenerArchivoDocumentoProveedorUseCase.java`
- Modify: `ProveedorController.java`, `DocumentoProveedorApiResponse.java` (`tieneArchivo`)
- Test: `proveedores/infrastructure/api/controllers/ProveedorArchivoControllerIT.java`

**Interfaces:**
- Consumes: igual que Task 4; el estado «aprobado» del proveedor es el que ya usa `Proveedor.aprobarValidacion`.
- Produces: `POST /api/proveedores/me/documentos/{docId}/archivo` (`hasRole('PROVEEDOR')`) y `GET /api/proveedores/{id}/documentos/{docId}/archivo` (`hasAuthority('VALIDAR_DOCUMENTACION')`), mismas reglas, claves `documentos/proveedores/{proveedorId}/{uuid}.{ext}`.

- [ ] **Step 1: Tests:** los mismos casos de Task 4 adaptados a proveedor (401, 403, camino feliz, reemplazo con cuenta pendiente, 409 con cuenta aprobada, documento ajeno, archivo inválido, 404 sin archivo, `tieneArchivo` en la lista).
- [ ] **Step 2:** Correr; esperado: FAIL.
- [ ] **Step 3:** Implementar reutilizando la misma lógica de Task 4: si las dos reglas de reemplazo son idénticas, extraer **una** clase compartida pequeña en `shared` en lugar de duplicar; si difieren, dejarlas separadas.
- [ ] **Step 4:** Correr el IT; esperado: PASS.
- [ ] **Step 5:** Commit: `feat(proveedores): adjuntar y consultar el archivo de cada documento`.

---

### Task 6: Comprobante de consignación (subir y ver)

**Files:**
- Create: `administracion/application/usecases/AdjuntarArchivoComprobanteUseCase.java`, `…/ObtenerArchivoComprobanteUseCase.java`
- Modify: `LiquidacionController.java`, `AdminController.java` (o el controlador de `/api/admin/liquidaciones` existente), `LiquidacionApiResponse.java` y `LiquidacionResponse.java` (`tieneArchivo`), `Liquidacion.java` (regla de estado)
- Test: `administracion/infrastructure/api/controllers/ComprobanteArchivoControllerIT.java`

**Interfaces:**
- Produces:
  - `POST /api/liquidaciones/{id}/comprobante/archivo` (`hasRole('TECNICO')`, multipart `archivo`): solo el técnico asignado (`TecnicoNoAsignadoException` como en `CargarComprobanteUseCase`); `Liquidacion.adjuntar(ArchivoAdjunto)` permite solo `PENDIENTE_CONSIGNACION` o `RECHAZADA`, si no lanza la misma excepción de estado que `cargarComprobante`.
  - `GET /api/admin/liquidaciones/{id}/comprobante/archivo` (cubierta por la regla `GESTIONAR_CONSIGNACIONES` ya existente de `/api/admin/liquidaciones/**`) → `EnlaceArchivoApiResponse`; 404 si no hay archivo.
  - No se envía ningún evento nuevo; `POST …/comprobante` (referencia) no cambia.

- [ ] **Step 1: Tests:** 401/403 en ambas rutas (técnico no puede usar el GET admin; contabilidad con `GESTIONAR_CONSIGNACIONES` sí; RR. HH. no); técnico asignado sube JPG → `tieneArchivo=true`, clave `comprobantes/{liquidacionId}/…`; técnico no asignado → rechazo y almacén intacto; liquidación `APROBADA` → 409 y almacén intacto; liquidación `RECHAZADA` permite reemplazar; sin archivo → 404 en el GET; `POST …/comprobante` solo con referencia sigue funcionando (compatibilidad).
- [ ] **Step 2:** Correr; esperado: FAIL.
- [ ] **Step 3:** Implementar. Comprobar que el matcher de `/api/admin/liquidaciones/**` ya cubre el GET; añadir regla en `SecurityConfig` solo si no.
- [ ] **Step 4:** Correr el IT; esperado: PASS.
- [ ] **Step 5:** Commit: `feat(administracion): archivo del comprobante de consignación`.

---

### Task 7: Cierre y verificación

**Files:**
- Modify: `docs/backend/GUIA-BACKEND.md` (última migración V24; sección breve de almacenamiento y variables), `docs/mobile-paridad.md` si lista contratos de API

- [ ] **Step 1:** `cd backend && node scripts/check-backend-rules.mjs`; esperado: OK y ningún techo sube. Pegar la salida.
- [ ] **Step 2:** `./gradlew build --console=plain` (Docker); esperado: BUILD SUCCESSFUL. Pegar el resumen de tests.
- [ ] **Step 3:** Con Docker y `DEV_AUTH_BYPASS` por defecto, `bootRun` sin variables del bucket: subir un archivo responde 503 y el resto de rutas funciona. Anotar el resultado.
- [ ] **Step 4:** Checklist de `GUIA-BACKEND.md` §7 marcado con evidencia. No verificable aquí: subida real contra el bucket de Railway (las llaves las pone el dueño en Railway); decirlo en la entrega.
- [ ] **Step 5:** Commit: `docs(backend): guía de archivos y migración V24`.

---

## Self-review

- **Cobertura de la spec (paso 1):** almacén/variables/503 (T1), validación 10 MB/JPG-PNG-PDF/contenido (T2), V24 (T3), 6 rutas (T4–T6), `tieneArchivo` sin clave (T4–T6), reglas de reemplazo (T4–T6), `.env.example` (T1), CI/verificadores (T7). Fuera de este plan por diseño: panel web y app.
- **Consistencia de tipos:** `AlmacenArchivos`, `ArchivoValidado`, `ArchivoAdjunto`, `EnlaceArchivoApiResponse` definidos en T1–T3 y usados igual en T4–T6.
- **Riesgo conocido:** objeto huérfano si la BD falla después de guardar en el bucket; aceptado hasta definir la política de retención.
