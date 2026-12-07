# Consignación con validación automática y revocación Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** (Modo desarrollo, hasta integrar Wompi u otra pasarela) Que el técnico suba el comprobante (PDF o imagen) y el backend lo dé por bueno y lo desbloquee solo; y que Admin/Contable puedan revocar esa aprobación y volver a bloquearlo.

**Architecture:** Hoy el flujo es manual: el técnico adjunta el archivo y envía la referencia (`CargarComprobanteUseCase` → `EN_VERIFICACION`) y el admin aprueba (`VerificarComprobanteUseCase.aprobar`, que llama `Tecnico.desbloquearTrasConsignacion`). Se añade un listener asíncrono sobre `ComprobanteCargado` que, **solo si `app.consignacion.autoaprobar=true`** (por defecto `false`), comprueba que la liquidación tenga un archivo PDF/imagen adjunto (ya validado por contenido al subirlo) y la aprueba como `SISTEMA`. **No hay OCR ni lectura del contenido** (se descartó: es un atajo de desarrollo). Un caso de uso nuevo permite revocar una aprobación (`APROBADA → RECHAZADA` + `bloquearPorLiquidacion`).

**Tech Stack:** Spring Boot 4, Flyway (V26), JUnit 5/Testcontainers (PostGIS).

**Spec:** petición del usuario del 2026-12-03 y su corrección en sesión (sin OCR, solo desarrollo). Código base: `Liquidacion.java`, `CargarComprobanteUseCase`, `VerificarComprobanteUseCase`, `AdminController`, `Tecnico.bloquearPorLiquidacion`.

**Advertencia:** con la bandera encendida cualquier archivo desbloquea al técnico. Nunca en producción; la protección real es la revocación por Admin/Contable y, más adelante, la verificación del pago por la pasarela.

**Decisión 2026-12-07 (dueño):** la bandera se enciende también en producción (`CONSIGNACION_AUTOAPROBAR=true` en Railway) mientras pocas personas prueban la app. Sustituye el «nunca en producción» de arriba. Solo se enciende cuando la revocación (Task 6) y su pantalla (Task 7) estén desplegadas.

**Ajuste 2026-12-07 (Task 6):** al revocar, `aprobada_por` queda en `REVOCADA` y ese comprobante ya no se aprueba solo (si no, subir cualquier archivo anularía la revocación). Se reutiliza `RechazoLiquidacionApiRequest` para el motivo. `FinalizarOtUseCase` no bloqueaba sin cobro nuevo: ahora sí bloquea si hay deuda.

## Global Constraints

- `docs/backend/GUIA-BACKEND.md` completo; `node backend/scripts/check-backend-rules.mjs` antes/después sin subir techos; Flyway append-only: la migración es `V26__liquidacion_validacion_automatica.sql`.
- `app.consignacion.autoaprobar=${CONSIGNACION_AUTOAPROBAR:false}`: apagado por defecto y fuera de `application-prod.properties`.
- Nunca registrar la referencia completa (dato financiero); solo `liquidacionId` y el resultado.
- Nunca rechazar automáticamente. Cualquier fallo = se deja en `EN_VERIFICACION`.
- Endpoints nuevos exigen `hasAuthority('GESTIONAR_CONSIGNACIONES')` (lo tienen ADMIN y CONTABLE: `PermisosPorRol.java:19`) y tests 401/403.
- Copy en tuteo, español de Colombia. Tareas de `frontend/` solo en la Task 6.

## Review Focus

- Bandera apagada (defecto): nada cambia, el flujo manual sigue igual.
- Bandera encendida y el admin aprueba/rechaza a la vez: gana el humano (bloqueo optimista, el listener se descarta sin error).
- Liquidación sin archivo adjunto: no se aprueba sola (el dominio ya impide enviar la referencia sin archivo; el listener lo revalida).
- Revocar a un técnico con una OT en curso (`OCUPADO`) no corta la OT; queda bloqueado al cerrarla.
- Revocar una liquidación que no está `APROBADA` responde 409, no 500.

---

### Task 1: Leer archivos del bucket

**Files:** Modify `shared/domain/AlmacenArchivos.java`, `shared/infrastructure/storage/S3AlmacenArchivos.java`, `backend/src/test/java/com/sena/cold_day/support/AlmacenArchivosEnMemoria.java`; Test: el test existente del adaptador S3 o uno nuevo `S3AlmacenArchivosLeerTest`.

**Interfaces:** Produces `byte[] leer(String clave)` en `AlmacenArchivos` (lanza `ArchivoNoEncontradoException` si no existe; límite defensivo de 10 MB, el mismo del selector).

- [ ] **Step 1:** Test: guardar en `AlmacenArchivosEnMemoria` y `leer` devuelve los mismos bytes; clave inexistente lanza `ArchivoNoEncontradoException`. Para S3, mismo contrato contra el cliente simulado que ya usa el test del adaptador.
- [ ] **Step 2:** Correr `.\gradlew.bat test --tests "*AlmacenArchivos*"` → FAIL (no compila).
- [ ] **Step 3:** Implementar en el puerto, el adaptador S3 (`GetObject` → bytes, mapear `NoSuchKey`) y el fake.
- [ ] **Step 4:** mismo comando → PASS. **Step 5: Commit** `feat(archivos): leer archivos del bucket`.

### Task 2: Analizador de comprobante (HECHA, ya sin uso)

Entregada antes del cambio de rumbo (`AnalizadorComprobante`). El flujo actual no la usa; se conserva hasta que el dueño decida si la deja para cuando haya OCR/pasarela o la borra.

### Task 3: (ANULADA) Lector OCR

Descartada por el usuario: sin OCR en este alcance.

### Task 4: Migración y dominio

**Files:** Create `backend/src/main/resources/db/migration/V26__liquidacion_aprobada_por.sql`; Modify `Liquidacion.java`, `LiquidacionJpaEntity.java`; Test `LiquidacionTest.java`, `LiquidacionRepositoryAdapterIT.java`.

**Interfaces:** Columna `aprobada_por varchar(10) null` (`SISTEMA`|`PERSONA`). Produces en `Liquidacion`: `void aprobarAutomaticamente(Instant ahora)` (desde `EN_VERIFICACION`, marca `SISTEMA`), `void revocar(String motivo, Instant ahora)` (solo desde `APROBADA` → `RECHAZADA` con motivo; `IllegalStateException` si no; motivo vacío → `IllegalArgumentException`), `String getAprobadaPor()`. `aprobar(Instant)` existente fija `PERSONA`.

- [ ] **Step 1: Tests** de dominio: `aprobarAutomaticamente_marcaSistema`, `aprobar_marcaPersona`, `revocar_desdeAprobada_pasaARechazadaConMotivo`, `revocar_desdeEnVerificacion_lanza`, `revocar_sinMotivo_lanza`; IT: `aprobadaPor` se guarda y se lee.
- [ ] **Step 2:** `.\gradlew.bat test --tests "*Liquidacion*"` → FAIL. **Step 3:** Implementar migración (nullable), dominio y mapeo. **Step 4:** PASS. **Step 5: Commit** `feat(administracion): liquidación aprobada por el sistema y revocable`.

### Task 5: Aprobación automática (solo desarrollo)

**Files:** Create `administracion/application/usecases/AutoAprobarComprobanteUseCase.java`, `administracion/infrastructure/listeners/AutoAprobarComprobanteListener.java`, `ComprobanteAsyncConfig` (executor `comprobanteExecutor`, pool 2/4, cola 20, con `@EnableAsync`); Modify `VerificarComprobanteUseCase.java` (extraer el desbloqueo a un método reutilizable), `application.properties` (`app.consignacion.autoaprobar=${CONSIGNACION_AUTOAPROBAR:false}`), `backend/.env.example`; Test `AutoAprobarComprobanteUseCaseTest.java`, `AutoAprobarComprobanteListenerIT.java`.

**Interfaces:** Produces `void aprobarSiCorresponde(LiquidacionId id)`; listener `@Async("comprobanteExecutor")` + `@TransactionalEventListener(AFTER_COMMIT)` sobre `ComprobanteCargado`. Consumes `Liquidacion.aprobarAutomaticamente`, `Liquidacion.tieneArchivo()`.

- [ ] **Step 1: Tests de caso de uso:** `banderaApagada_noHaceNada`; `banderaEncendida_conArchivo_aprueba_y_desbloqueaAlTecnico`; `sinArchivo_noAprueba`; `yaNoEstaEnVerificacion_noHaceNada` (el admin ganó); `falla_noPropagaYQuedaEnVerificacion`. IT: con la bandera encendida, subir archivo y enviar referencia por la API real deja la liquidación `APROBADA` y al técnico fuera de `BLOQUEADO_POR_LIQUIDACION`.
- [ ] **Step 2:** `.\gradlew.bat test --tests "*AutoAprobarComprobante*"` → FAIL. **Step 3:** Implementar; publicar `LiquidacionAprobada`; ignorar `OptimisticLockingFailureException`. **Step 4:** PASS. **Step 5: Commit** `feat(administracion): aprobar el comprobante automáticamente en desarrollo`.

### Task 6: Revocar y volver a bloquear

**Files:** Create `administracion/application/usecases/RevocarAprobacionUseCase.java`, `RevocarAprobacionApiRequest`; Modify `AdminController.java` (nuevo `POST /api/admin/liquidaciones/{id}/revocar`), `LiquidacionApiResponse` (exponer `aprobadaPor`); Test `RevocarAprobacionUseCaseTest.java`, `AdminControllerRevocarIT.java`.

**Interfaces:** `LiquidacionResponse revocar(LiquidacionId id, String motivo)` en una transacción: `liquidacion.revocar`, `tecnico.bloquearPorLiquidacion()` salvo `OCUPADO` (en ese caso `FinalizarOtUseCase` ya bloquea al cerrar si hay liquidación bloqueadora: confirmar y cubrir con test), publicar `LiquidacionRechazada(id, motivo)` para el aviso push existente.

- [ ] **Step 1: Tests:** `revocar_aprobada_bloqueaAlTecnicoYPublicaRechazo`; `revocar_noAprobada_409`; `revocar_sinMotivo_400`; `revocar_tecnicoOcupado_noCambiaSuEstadoOperativo`; IT de seguridad: sin token 401, `TECNICO` 403, `CONTABLE` 200.
- [ ] **Step 2:** FAIL. **Step 3:** Implementar y mapear `IllegalStateException` al 409 como ya hace el advice de la guía §3. **Step 4:** PASS. **Step 5: Commit** `feat(administracion): revocar aprobación y bloquear al técnico`.

### Task 7: Pantallas (frontend)

**Files:** Modify `frontend/src/app/core/service/liquidacion-api.ts` (+spec), `frontend/src/app/pages/consignaciones-admin-page/*` (botón «Revocar y bloquear» con motivo en las aprobadas; etiqueta «Aprobada automáticamente» cuando `aprobadaPor === 'SISTEMA'`), `frontend/projects/mobile/src/app/pages/liquidaciones-tecnico/*` (mensaje de estado: «Estamos revisando tu comprobante» → «Aprobado, ya puedes trabajar»).

**Interfaces:** Consumes `POST /api/admin/liquidaciones/{id}/revocar {motivo}` y `aprobadaPor` de la Task 6. Seguir `DESIGN.md` y correr `npm run ui:check`.

- [ ] **Step 1:** Specs: el botón solo aparece en `APROBADA`, exige motivo, llama al endpoint; el texto móvil cambia con el estado. **Step 2:** FAIL. **Step 3:** Implementar. **Step 4:** `cd frontend; npx ng test app --watch=false` y `npm run mobile:test` → PASS; `npm run ui:check` sin subir techos. **Step 5: Commit** `feat(consignaciones): revocar aprobación y estado automático en la UI`.
