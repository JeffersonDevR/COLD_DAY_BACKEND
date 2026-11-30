# Archivos en el panel web Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (inline) or superpowers:subagent-driven-development. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Que Recursos Humanos abra el archivo de cada documento (técnico y proveedor) y Contabilidad el comprobante de cada consignación desde la consola web.

**Architecture:** Los DTOs de lista ya traen `tieneArchivo` (backend, `V24`). Tres métodos nuevos de API piden `{url, venceEn}` al backend; un helper abre la pestaña en el clic y le asigna el enlace al llegar (para que el navegador no la bloquee). Las tres pantallas muestran «Ver archivo» / «Ver comprobante» o «Sin archivo».

**Tech Stack:** Angular 21 (web consola, `frontend/src`), Tailwind v4, Vitest (`npx ng test app --watch=false`).

**Spec:** `docs/superpowers/specs/2026-11-27-archivos-bucket-design.md` (sección «Panel web»). Backend ya entregado (`docs/superpowers/plans/2026-11-28-archivos-bucket-backend.md`).

## Global Constraints

- Solo `frontend/src` (web). No tocar `backend/` ni `frontend/projects/mobile`. Los cambios en `@core` son aditivos (campos opcionales): la app móvil no cambia.
- Copy en tuteo, es-CO. Textos fijados: «Ver archivo», «Sin archivo», «Ver comprobante», error «No pudimos abrir el archivo. Inténtalo de nuevo.».
- Sin `dark:`, sin gris prohibido (`slate-500/600`), texto ≥12 px (`text-xs`), sin `font-extrabold`. `npm run ui:check` no puede subir ninguna regla; no editar el baseline.
- El enlace temporal no se guarda en estado ni se registra en consola.
- Una pantalla sin archivo muestra «Sin archivo» (no impide aprobar: lo decide quien valida).
- Un commit por tarea; `tipo(ámbito): mensaje` en español.

## Review Focus

- Pop-up bloqueado (`window.open` devuelve `null`): avisar con un toast, no fallar en silencio (Task 2).
- La petición del enlace falla: cerrar la pestaña en blanco y avisar (Task 2).
- Doble clic mientras llega el enlace: una sola petición/pestaña (Task 2).
- Documentos antiguos sin `tieneArchivo` en la respuesta (undefined): se muestra «Sin archivo» (Tasks 3–5).
- Un comprobante `http` heredado (referencia que es una URL) sigue funcionando como antes (Task 5).

## File Structure

- `core/models/backend.dto.ts`, `core/models/common.models.ts`, `core/service/backend.mappers.ts` — `tieneArchivo` y `EnlaceArchivoApiResponse`.
- `core/service/tecnicos-api.ts`, `proveedores-api.ts`, `liquidacion-api.ts` — `getArchivoDocumento` / `getArchivoComprobante`.
- `core/ui/abrir-archivo.ts` — helper que abre el enlace.
- Páginas: `validacion-tecnicos-page`, `proveedores-admin-page`, `consignaciones-admin-page`.
- `docs/design/NAVEGACION.md`, `docs/mobile-paridad.md` — hueco F10.

---

### Task 1: Datos y API

**Files:** modify los DTOs, modelos, mapper y las tres APIs; tests en `backend.mappers.spec.ts`, `tecnicos-api.spec.ts` (nuevo si no existe) o el spec de cada API.

**Interfaces — Produces:**
- `interface EnlaceArchivoApiResponse { url: string; venceEn: string }` (backend.dto).
- `tieneArchivo?: boolean` en `DocumentoTecnicoApiResponse`, `DocumentoProveedorApiResponse`, `LiquidacionApiResponse`; `tieneArchivo?: boolean` en `DocumentoTecnico`, `DocumentoProveedorResponse`, `LiquidacionResponse`.
- `TecnicosApi.getArchivoDocumento(tecnicoId: string, docId: string): Observable<EnlaceArchivoApiResponse>` → `GET /api/tecnicos/{id}/documentos/{docId}/archivo`.
- `ProveedoresApi.getArchivoDocumento(proveedorId: string, docId: number | string): Observable<EnlaceArchivoApiResponse>` → `GET /api/proveedores/{id}/documentos/{docId}/archivo`.
- `LiquidacionApi.getArchivoComprobante(liquidacionId: string): Observable<EnlaceArchivoApiResponse>` → `GET /api/admin/liquidaciones/{id}/comprobante/archivo`.

- [ ] **Step 1: Tests** — el mapper conserva `tieneArchivo` (true/false/undefined→false) en documento de técnico y liquidación; cada API pide la URL exacta indicada y devuelve `{url, venceEn}`; en modo mock devuelve un error controlado (`throwError`) porque los mocks no tienen archivos.
- [ ] **Step 2:** `npx ng test app --watch=false --include <specs>`; esperado: FAIL.
- [ ] **Step 3:** Implementar. En mock mode, `throwError(() => new Error('Sin archivos en modo demo'))`.
- [ ] **Step 4:** Los specs pasan. `npm run ui:check` sin subidas.
- [ ] **Step 5:** Commit `feat(web): API de archivos de documentos y comprobantes`.

### Task 2: Helper que abre el enlace

**Files:** create `core/ui/abrir-archivo.ts` y `core/ui/abrir-archivo.spec.ts`.

**Interfaces — Produces:** `abrirArchivoTemporal(obtener: () => Observable<{ url: string }>, avisar: (mensaje: string) => void, ventana: Window = window): { cancelar(): void }` — abre `about:blank` en el clic, pide el enlace y asigna `location.href`.

- [ ] **Step 1: Tests** — éxito: `window.open('', '_blank')` se llama una vez, el enlace se asigna y `opener` queda en `null`; error de red: la pestaña en blanco se cierra y `avisar('No pudimos abrir el archivo. Inténtalo de nuevo.')`; `window.open` devuelve `null`: `avisar('Tu navegador bloqueó la ventana. Permite las ventanas emergentes para este sitio.')` y no se llama a `obtener`; segundo clic con petición en curso: ignorado.
- [ ] **Step 2:** FAIL. **Step 3:** implementar. **Step 4:** PASS. **Step 5:** Commit `feat(web): abrir archivos con enlace temporal sin bloqueo del navegador`.

### Task 3: Documentos de técnico (Auditoría)

**Files:** `validacion-tecnicos-page.{ts,html,spec.ts}`.

- [ ] **Step 1: Tests** — por cada documento con `tieneArchivo` aparece el botón «Ver archivo» que llama `getArchivoDocumento(tec.id, doc.id)`; sin archivo (o `undefined`) aparece «Sin archivo» y ningún botón; el botón tiene `aria-label` «Ver archivo de {tipo}».
- [ ] **Step 2–4:** FAIL → implementar → PASS. Botón: `type="button"`, texto `text-xs`, borde sky, foco visible.
- [ ] **Step 5:** `npm run ui:check` sin subidas. Commit `feat(web): ver el archivo de cada documento de técnico`.

### Task 4: Documentos de proveedor

**Files:** `proveedores-admin-page.{ts,html,spec.ts}`. Mismo patrón que Task 3 con `ProveedoresApi.getArchivoDocumento`.

- [ ] Tests, implementación y commit `feat(web): ver el archivo de cada documento de proveedor`.

### Task 5: Comprobante de consignación

**Files:** `consignaciones-admin-page.{ts,html,spec.ts}`.

- [ ] **Step 1: Tests** — con `tieneArchivo` aparece «Ver comprobante» junto a la referencia y llama `getArchivoComprobante(liq.id)`; sin archivo y sin referencia sigue «Sin comprobante subido»; sin archivo pero con referencia muestra solo la referencia; un `comprobanteUrl` que empieza por `http` conserva «Ver Recibo Bancario».
- [ ] **Step 2–4:** FAIL → implementar → PASS (la condición `@if (liq.referenciaPago || liq.comprobanteUrl)` debe incluir `liq.tieneArchivo`).
- [ ] **Step 5:** Commit `feat(web): ver el comprobante de cada consignación`.

### Task 6: Cierre

- [ ] `npx ng test app --watch=false` completo y `npm run ui:check` sin subidas (pegar salida).
- [ ] Actualizar `docs/design/NAVEGACION.md` §2 F10 (web hecho; móvil pendiente) y `docs/mobile-paridad.md` si lista el contrato.
- [ ] Commit `docs(web): archivos de documentos y comprobantes en el panel`.
- [ ] No verificable aquí: render a 320–768 px con `ui-audit.mjs` (la consola web es de escritorio; las medidas web son 40/32 px) y la prueba contra el bucket real.
