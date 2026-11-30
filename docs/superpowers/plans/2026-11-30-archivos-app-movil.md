# Archivos: panel (aprobados), app móvil (subir) y acceso a los propios documentos — Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (inline) o superpowers:subagent-driven-development. Steps con checkbox (`- [ ]`).

**Goal:** (1) Que el panel permita ver los documentos de cuentas ya aprobadas; (2) que técnico y proveedor adjunten archivos desde la app (documentos y comprobante de consignación); (3) que puedan abrir sus propios archivos.

**Architecture:** El backend de subida/lectura para roles internos ya existe (`V24`). (1) es solo frontend web. (2) añade a `@core` tres llamadas multipart, un componente móvil de selección con validación local y su uso en tres pantallas. (3) añade tres rutas `GET` de lectura para el dueño en el backend y reutiliza el abridor de enlaces temporales en la app.

**Tech Stack:** Angular 21 + Ionic 9 + Capacitor 8 (móvil), Angular 21 (web consola), Spring Boot 4 (backend), Vitest / JUnit + Testcontainers.

**Spec:** `docs/superpowers/specs/2026-11-27-archivos-bucket-design.md`. Esta entrega **amplía** su alcance: el punto «Que el técnico o el proveedor vuelvan a descargar sus archivos» pasa de «fuera de alcance» a la Parte C (decisión del dueño, 2026-11-30).

## Global Constraints

- Formatos JPG, PNG, PDF; máximo 10 MB. La app valida tipo y tamaño **antes** de subir y el servidor vuelve a validar por contenido.
- Subir y declarar es **un solo botón** (el archivo es opcional para no romper el flujo antiguo); si la subida falla, el documento queda «Sin archivo» con «Adjuntar archivo».
- Consignación: se sube **primero** el archivo y solo si sale bien se envía la referencia. La app exige archivo **y** referencia; el servidor sigue aceptando solo la referencia (apps antiguas).
- Reemplazo: el servidor responde 409 con cuenta aprobada y documento con archivo; la app lo explica con el mensaje del servidor.
- Copy en tuteo, es-CO; sin inventar plazos ni políticas. Texto ≥12 px, target ≥44 px, foco visible, `aria-*` en iconos y botones solo-icono (DESIGN §6).
- Móvil: usar clases `cd-*` y tokens existentes; una sola acción primaria rellena por pantalla; tarjetas no anidadas; 3 estados (cargando/vacío/error) intactos.
- Un commit por tarea: `tipo(ámbito): mensaje` en español. Verificadores: `cd frontend && npm run ui:check` (nada sube, no tocar el baseline), `npm run mobile:test`, `npm run mobile:build`, `npx ng test app --watch=false`, y en backend `node scripts/check-backend-rules.mjs` + `./gradlew build`.
- `MOBILE_API_ORIGIN` debe quedar en producción antes de `mobile:apk`. El enlace temporal no se guarda ni se registra.

## Review Focus

- Subida del archivo falla **después** de declarar el documento: el documento existe «Sin archivo» y la app ofrece reintentar sin duplicarlo (B3, B4).
- Archivo elegido de otro tipo o >10 MB: mensaje claro y no se hace ninguna petición (B2).
- Subir el comprobante OK pero la referencia falla: el archivo queda y la pantalla permite reintentar solo la referencia (B5).
- Doble toque en «Adjuntar»/«Enviar»: una sola petición (B3–B5).
- Un técnico/proveedor intenta abrir el archivo de **otro** (C1): 404, sin revelar existencia.

## File Structure

- Web: `pages/validacion-tecnicos-page`, `pages/proveedores-admin-page` (filtro).
- `@core`: `core/service/{tecnicos,proveedores,liquidacion}-api.ts` (+specs), `core/models/backend.dto.ts`.
- Móvil: `shared/ui/selector-archivo/` (nuevo), `shared/ui/documento-form`, `shared/ui/documentos-lista`, `pages/documentos-proveedor`, `pages/liquidaciones-tecnico`.
- Backend (Parte C): casos de uso y controladores de `tecnicos`, `proveedores`, `administracion`.
- Docs: `NAVEGACION.md` (F10), `GUIA-BACKEND.md`.

---

## Parte A — Panel: documentos de cuentas aprobadas

### Task A1: Filtro Pendientes/Aprobados en Auditoría de técnicos
**Files:** `validacion-tecnicos-page.{ts,html,spec.ts}`.
**Interfaces — Produces:** `vista = signal<'PENDIENTES' | 'APROBADOS'>('PENDIENTES')`; `visibles = computed(() => …)`; `cambiarVista(v)`. Los expedientes de los aprobados se cargan al abrir esa vista (no antes).

- [ ] Tests: por defecto lista pendientes; «Aprobados» lista los `APROBADO` con sus documentos y «Ver archivo»; las acciones Aprobar/Rechazar no aparecen en aprobados; vacío propio («Todavía no hay técnicos aprobados.»); `aria-pressed` en los dos botones del filtro.
- [ ] Implementar y `npx ng test app --watch=false --include` de la página; `ui:check` sin subidas. Commit `feat(web): ver documentos de técnicos aprobados`.

### Task A2: Lo mismo en Proveedores
**Files:** `proveedores-admin-page.{ts,html,spec.ts}`. Mismo patrón y copy («Todavía no hay proveedores aprobados.»). Commit `feat(web): ver documentos de proveedores aprobados`.

---

## Parte B — App móvil: subir archivos

### Task B1: API de subida en `@core`
**Files:** `tecnicos-api.ts`, `proveedores-api.ts`, `liquidacion-api.ts` (+ specs).
**Interfaces — Produces:**
- `TecnicosApi.declararDocumento(tecnicoId, tipo, fechaExpedicion, fechaVencimiento?): Observable<DocumentoTecnicoResponse>` (devuelve el documento creado con su id; `subirDocumento` descartaba la respuesta).
- `TecnicosApi.subirArchivoDocumento(documentoId: string, archivo: File): Observable<DocumentoTecnicoResponse>` → `POST /api/tecnicos/me/documentos/{id}/archivo` (multipart, parte `archivo`).
- `ProveedoresApi.subirArchivoDocumento(documentoId: number | string, archivo: File): Observable<DocumentoProveedorResponse>` → `POST /api/proveedores/me/documentos/{id}/archivo`.
- `LiquidacionApi.subirArchivoComprobante(liquidacionId: string, archivo: File): Observable<LiquidacionResponse>` → `POST /api/liquidaciones/{id}/comprobante/archivo`.
- En modo demo (mock): se resuelven con el documento/liquidación con `tieneArchivo: true`.
- [ ] Tests: URL exacta, cuerpo `FormData` con la parte `archivo` y **sin** `Content-Type` manual; traducción de la respuesta (`tieneArchivo`); mock devuelve `tieneArchivo: true`.
- [ ] Implementar. Commit `feat(movil): API de subida de archivos de documentos y comprobantes`.

### Task B2: Selector de archivo con validación local
**Files:** `shared/ui/selector-archivo/selector-archivo.ts` (+ spec).
**Interfaces — Produces:** `<cd-selector-archivo [etiqueta]="'Adjuntar archivo'" [deshabilitado]="…" (elegido)="…" (rechazado)="…">`; `validarArchivo(file: File): string | null` exportada (mensajes: «Solo se aceptan archivos JPG, PNG o PDF», «El archivo supera 10 MB», «El archivo está vacío»). Input `type="file"` `accept="image/jpeg,image/png,application/pdf"` (sin `capture`: permite cámara, galería o PDF), botón ≥44 px, estado del archivo elegido (nombre y tamaño) con «Quitar».
- [ ] Tests: archivo válido emite `elegido`; tipo inválido/vacío/>10 MB emite `rechazado` con el mensaje y no emite `elegido`; «Quitar» limpia; `aria-label` y foco.
- [ ] Implementar. Commit `feat(movil): selector de archivo con validación de tipo y tamaño`.

### Task B3: Documentos del proveedor
**Files:** `documento-form.ts`, `documentos-lista.ts`, `documentos-proveedor.page.{ts,html,spec.ts}`.
**Interfaces:** `DeclaracionDocumento` gana `archivo?: File`; `DocumentoVista` gana `tieneArchivo?: boolean`; `cd-documentos-lista` gana `@Input() puedeAdjuntar` y `output adjuntar<{ id: string; archivo: File }>`, chip «Archivo cargado» / «Sin archivo» y el selector por documento sin archivo.
- [ ] Tests: declarar con archivo → `registrarDocumento` y luego `subirArchivoDocumento(id, file)`; si la subida falla: toast «Documento declarado, pero no pudimos subir el archivo. Adjúntalo desde la lista.» y el documento aparece «Sin archivo»; declarar sin archivo sigue funcionando; «Adjuntar archivo» en la lista sube y refresca; doble toque = una petición; 409 muestra el mensaje del servidor; se quita el texto «Todavía no se sube el archivo…».
- [ ] Implementar. Commit `feat(movil): adjuntar archivo a los documentos del proveedor`.

### Task B4: Documentos del técnico (Gestión)
**Files:** `liquidaciones-tecnico.page.{ts,html,spec.ts}`. Mismo comportamiento que B3 usando `subirDocumento` + `subirArchivoDocumento`.
- [ ] Tests equivalentes a B3 (declarar con archivo, fallo de subida, adjuntar desde la lista, doble toque). Commit `feat(movil): adjuntar archivo a los documentos del técnico`.

### Task B5: Consignación con archivo
**Files:** `liquidaciones-tecnico.page.{ts,html,spec.ts}`.
**Interfaces:** por liquidación (pendiente/rechazada): selector de archivo + referencia; «Enviar consignación» exige ambos.
- [ ] Tests: sube el archivo y **solo si sale bien** envía la referencia (orden verificado); si falla el archivo no se envía la referencia; si el archivo sube y la referencia falla, el archivo queda y se permite reintentar solo la referencia; el botón está deshabilitado sin archivo o sin referencia; doble toque = una secuencia.
- [ ] Implementar. Commit `feat(movil): el técnico adjunta el comprobante de la consignación`.

### Task B6: Cierre de la Parte B
- [ ] `npm run ui:check` sin subidas; `npm run mobile:test`; `npm run mobile:build`; `npx ng test app --watch=false` (por `@core`). Pegar salidas.
- [ ] Actualizar `NAVEGACION.md` (F10: subida hecha; falta el acceso a los propios archivos si la Parte C no está) y `docs/mobile-paridad.md`.
- [ ] No verificable aquí: render a 320–768 px (`ui-audit.mjs`), selector de archivos/cámara en Android real y generar el APK (`mobile:apk`, requiere el SDK de Android con `MOBILE_API_ORIGIN` de producción).
- [ ] Commit `docs(movil): archivos adjuntos desde la app`.

---

## Parte C — Acceso a los propios documentos (planificada)

### Task C1: Backend — lectura para el dueño
**Files:** `AdjuntarArchivo…`/`ObtenerArchivo…` (casos de uso nuevos `ObtenerMiArchivoDocumentoTecnicoUseCase`, `…Proveedor…`, `ObtenerMiArchivoComprobanteUseCase`), los tres controladores de archivo, tests IT.
**Interfaces — Produces:**
- `GET /api/tecnicos/me/documentos/{docId}/archivo` (`hasRole('TECNICO')`), `GET /api/proveedores/me/documentos/{docId}/archivo` (`hasRole('PROVEEDOR')`), `GET /api/liquidaciones/{id}/comprobante/archivo` (`hasRole('TECNICO')`, técnico asignado). Devuelven `EnlaceArchivo {url, venceEn}` (5 min).
- 404 si el documento es de otro o no tiene archivo (sin revelar existencia); 403 para otro rol; 401 sin sesión.
- [ ] Tests IT por ruta: 401, 403, camino feliz, documento ajeno → 404, sin archivo → 404, bucket sin configurar → 503. `check-backend-rules` y `./gradlew build`.
- [ ] Commit `feat(archivos): el dueño abre sus propios archivos`.

### Task C2: App — «Ver archivo» en los propios documentos
**Files:** `@core` APIs (`getMiArchivo…`), abridor de enlaces para móvil, `documentos-lista`, páginas de proveedor y técnico (+ specs).
- [ ] El abridor reutiliza `crearAbridorArchivos` de `@core/ui`; en Capacitor se abre con `window.open(url, '_blank')` (navegador externo) — **por verificar en Android real**.
- [ ] Tests: «Ver archivo» solo si `tieneArchivo`, pide el enlace, aviso si falla, doble toque. Commit `feat(movil): abrir los propios archivos`.
