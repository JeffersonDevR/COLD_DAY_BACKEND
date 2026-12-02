# Pulido UX móvil + auditoría (Resend, Mapbox, pendientes) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** renombrar el estado `EN_REPARACION` a «Servicio en ejecución», plegar el «Ciclo del servicio» en un desplegable que solo muestra el paso actual, rediseñar las tarjetas del Historial del cliente, achicar los avisos (toasts), dar aire y jerarquía a la app móvil, añadir «¿Olvidaste tu contraseña?» en el móvil y dejar el correo de recuperación por Resend bien configurado.

**Architecture:** cambios de UI acotados a `frontend/projects/mobile` y a los labels compartidos de `frontend/src/app/core`; un ajuste de wiring en el módulo `usuarios` del backend (adaptadores de correo) más `render.yaml`. Sin endpoints nuevos ni migraciones.

**Tech Stack:** Angular 21 + Ionic 9 (Vitest) · Spring Boot 4 / Java 25 (JUnit 5, `ApplicationContextRunner`).

**Spec:** el pedido del usuario del 2026-12-02 (transcrito en «Pedido» abajo) + `DESIGN.md` (ley de UI) + `docs/backend/GUIA-BACKEND.md` (ley de backend). Este plan **enmienda** `docs/superpowers/specs/2026-11-27-observaciones-historial-recarga-design.md` (tarjeta del Historial) a pedido del dueño; la Tarea 3 lo anota en `DESIGN.md` §0.1.

### Pedido (2026-12-02)

1. Cambiar «Reparación» por «Servicio en ejecución».
2. Revisar si falta alguna implementación o tarea.
3. Revisar si el servicio de correo Resend está activo para restablecer contraseña.
4. Revisar si la migración de Google Maps a Mapbox está completa en todos los módulos.
5. La lista de estados de la OT («Ciclo del servicio») pasa a ser un desplegable que solo muestra el estado actual.
6. Cliente › Historial: mejorar las tarjetas (hoy planas, sin orden ni jerarquía).
7. Los avisos de la app son muy grandes: más claros y más pequeños.
8. En general falta aire y jerarquía: la app debe ser fácil de usar, limpia y atractiva para clientes y técnicos.

---

## Resultado de la auditoría (ítems 2, 3 y 4 — ya revisado, no hay que volver a investigarlo)

### Mapbox (ítem 4): migración completa en código; quedan docs viejos y verificación en dispositivo
- Backend: el único adaptador de `MapsPort` es `maps/infrastructure/mapbox/MapboxMapsAdapter.java`; `application.properties:87-125` solo tiene `MAPBOX_*` y `app.maps.proveedor=${MAPS_PROVEEDOR:mapbox}`; `render.yaml` declara `MAPBOX_ENABLED`, `MAPBOX_ACCESS_TOKEN` y `MAPBOX_BROWSER_TOKEN`. Ningún test del backend menciona Google Maps.
- Frontend: `core/maps/mapbox-motor.ts`, `core/service/mapbox-geocoder-cliente.ts`, `mapbox-gl ^3.36.0`; `@angular/google-maps` y `@types/google.maps` ya no están en `package.json`; los mapas web (`mapa-radar`, `mapa-seguimiento`, `selector-ubicacion-mapa`) ya no existen. El móvil (seguimiento y solicitar servicio) usa el motor y el geocodificador. Lo único «google» que queda es Google Fonts (`src/index.html`) y Firebase/FCM: no son mapas.
- **Queda:** (a) docs desactualizados: `docs/pendientes.md` §0 y §2.6 dicen que falta Mapbox y `ARQUITECTURA.md:292` nombra `GOOGLE_MAPS_API_KEY` → Tarea 8; (b) manual: el token público `pk.*` restringido por URL debe admitir el origen nativo de Capacitor (antes era B4 para la key de Google) y el render WebGL de `mapbox-gl` en el WebView de Android real no está probado (TU-09).

### Resend (ítem 3): el código existe y tiene tests, pero está APAGADO por defecto y prod no es verificable desde el repo
- `ResendNotificadorRecuperacion` solo se activa con `app.mail.provider=resend`; el default es `MAIL_PROVIDER:smtp` (`application.properties:221`) y `MAIL_ENABLED:false`. Sin ninguno de los dos, corre `LoggingNotificadorRecuperacion`: **no sale ningún correo**.
- `render.yaml` **no** declara `MAIL_PROVIDER`, `RESEND_API` ni `MAIL_FROM`. Si funcionan en prod es porque se pusieron a mano en Render; desde el repo no se puede saber → Tarea 7 los declara y el paso manual final lo comprueba.
- **Bug latente:** con `MAIL_ENABLED=true` y `MAIL_PROVIDER=resend` a la vez nacen dos beans `NotificadorRecuperacion` (`SmtpNotificadorRecuperacion` solo mira `app.mail.enabled`) y el arranque falla por ambigüedad → Tarea 7.
- **Hueco de producto:** la app móvil no tiene «¿Olvidaste tu contraseña?» (NAVEGACION F1). Cliente y técnico no pueden pedir el correo desde la app; solo la web `/recuperar`, que es la consola de admin → Tarea 6. El enlace del correo (`MAIL_RESET_URL_BASE`) sigue abriendo la web `/recuperar?token=…`, que es pública con token (`recuperarGuard`): no hace falta deep link.

### Pendientes (ítem 2) — fuente: `docs/design/NAVEGACION.md` §2, `TAREAS-UI.md`, `TAREAS-BACKEND.md`, `docs/pendientes.md`
- Lo cubre este plan: F1 (recuperar en móvil).
- Sigue abierto, fuera de este plan: F2 (editar datos y contraseña en Cuenta), F3 (perfil de empresa del proveedor), F4, F5 (countdown del radar), F6 (SSE del proveedor), F8 (push: falta `google-services.json` y `PUSH.habilitado`), F9 (chat), F10 (archivos en Android real); TU-03, TU-04, TU-05, TU-06, TU-07, TU-09, TU-10, TU-11, TU-12, TU-13, TU-14, TU-16 (F2/F5/F6); TB-01…TB-10; deuda de repuestos 2.5 (ETA sin sanción, proveedor sin SSE); registro SSE en memoria (1 instancia). No se re-verificó cada ítem contra el código; la Tarea 8 actualiza `docs/pendientes.md` con este resumen.

---

## Global Constraints

- Copy en **tuteo**, español de Colombia; nada de voseo nuevo (UI-L1). No inventar precios, SLA ni métricas (`PRODUCT.md`).
- Piso de texto **12 px** (UI-T1); techo de peso **700** (UI-T2); mono solo para datos (UI-T3); cifras y horas con `.tnum`.
- Targets táctiles **≥ 44×44 px**; gutter **16 px**; escala de espacio **4·8·12·16·24·32·48** (`DESIGN.md` §2.4).
- Sin hex nuevos: solo `var(--cd-*)` (UI-C5). Sin gradientes, blur ni halos (UI-D1/D2/D3). Estado = tinta sobre tinte y siempre con texto (UI-C3/C4). Cian solo para lo que se toca (UI-C2).
- Si una tarjeta navega, es `<a>` o `<button>` (UI-A3). Máx. 2 niveles de contenedor; sin tarjeta dentro de tarjeta.
- `prefers-reduced-motion` respetado en toda transición nueva.
- Verificadores obligatorios antes y después: `cd frontend && npm run ui:check`; backend `node backend/scripts/check-backend-rules.mjs`. Prohibido editar a mano los baseline o subir techos.
- Una tarea = un commit, mensaje `tipo(ámbito): mensaje` en español, terminando con `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`. No `--no-verify`.
- Ninguna tarea de UI toca `backend/`; la Tarea 7 no toca `frontend/`.
- `MOBILE_API_ORIGIN` restaurado a producción si se cambió para probar.

## Review Focus

1. **Estados fuera del ciclo** (`CANCELADA`, `DISPUTADA`, `SIN_TECNICOS_DISPONIBLES`) en el desplegable del ciclo: no hay paso actual; el resumen debe decir el estado real («Cancelada») y no «Paso 0 de 7» ni quedar vacío. → test en Tarea 2.
2. **Historial sin órdenes activas o sin anteriores:** no se pinta una sección vacía con título huérfano. → test en Tarea 3.
3. **Fecha ausente** (`fechaCreacion` nula) en una tarjeta del Historial: la tarjeta se ve completa, sin separador colgando, y queda al final del orden. → test en Tarea 3.
4. **Enumeración de cuentas en recuperar:** con un correo que no existe (el backend igual responde 202) o con error de red, la pantalla no revela si la cuenta existe; error de red ≠ éxito. → tests en Tarea 6.
5. **Texto largo en el resumen del ciclo** («Servicio en ejecución» + hora) a 320 px y con fuente del sistema al 130 %: no se recorta ni desborda. → verificación `ui:audit`/capturas en Tareas 1–2 (no hay test unitario posible para layout).

---

### Task 1: Renombrar `EN_REPARACION` a «Servicio en ejecución»

**Files:**
- Modify: `frontend/src/app/core/service/estado-ot.ts:18` (`EN_REPARACION: 'Servicio en ejecución'`)
- Modify: `frontend/src/app/core/ui/labels.ts:43` (`case 'EN_REPARACION': return 'Servicio en ejecución';`)
- Modify: `frontend/src/app/core/service/ot-timeline.ts:80` (`label: 'Servicio en ejecución'`)
- Modify: `frontend/src/app/shared/estado-badge/estado-badge.ts:27` (web: `'Servicio en ejecución'`)
- Test: `frontend/src/app/core/ui/labels.spec.ts:36`, `frontend/src/app/core/service/ot-timeline.spec.ts`, `frontend/projects/mobile/src/app/pages/ejecucion-ot/ejecucion-ot.page.spec.ts:473`, `frontend/projects/mobile/src/app/pages/seguimiento-ot/seguimiento-ot.page.spec.ts:778`

**Interfaces:**
- Produces: `ETIQUETA_ESTADO_OT.EN_REPARACION === 'Servicio en ejecución'`; paso `EN_REPARACION` de `calcularPasosTimeline` con `label === 'Servicio en ejecución'` (la Tarea 2 lo muestra).

Alcance: solo la **etiqueta del estado**. El enum `EN_REPARACION`, el icono `hammer` y la prosa que habla de «la reparación» del equipo (`diagnostico.page.ts:270`, `seguimiento-ot.page.html:254,304`, etc.) no cambian.

- [ ] **Step 1: Correr verificadores y anotar el resultado base:** `cd frontend && npm run ui:check`.
- [ ] **Step 2: Cambiar las expectativas de los 3 specs existentes** de `'En reparación'` a `'Servicio en ejecución'`, y añadir a `ot-timeline.spec.ts`:

```ts
it('nombra el paso EN_REPARACION como «Servicio en ejecución»', () => {
  const paso = calcularPasosTimeline('EN_REPARACION').find((p) => p.estado === 'EN_REPARACION')!;
  expect(paso.label).toBe('Servicio en ejecución');
  expect(paso.isCurrent).toBe(true);
});
```

- [ ] **Step 3: Correr y ver fallar:** `npx ng test app --watch=false` y `npm run mobile:test` → FAIL en esas 4 aserciones.
- [ ] **Step 4: Cambiar las 4 etiquetas** de la lista de Files. Luego `grep -rn "En reparación\|En Reparación\|'Reparación'" src projects` debe salir vacío.
- [ ] **Step 5: Correr y ver pasar:** `npx ng test app --watch=false`, `npm run mobile:test`, `npm run ui:check` → PASS, ninguna regla sube.
- [ ] **Step 6: Commit** `feat(ui): el estado EN_REPARACION se muestra como «Servicio en ejecución»`.

---

### Task 2: «Ciclo del servicio» como desplegable con solo el paso actual

**Files:**
- Modify: `frontend/projects/mobile/src/app/pages/seguimiento-ot/ot-timeline.component.ts`
- Modify: `frontend/projects/mobile/src/styles/pantallas.css` (bloque `.cd-timeline*`, ~l.1196-1365)
- Test: `frontend/projects/mobile/src/app/pages/seguimiento-ot/ot-timeline.component.spec.ts`

**Interfaces:**
- Consumes: `calcularPasosTimeline(estado): TimelinePaso[]`, `ETIQUETA_ESTADO_OT`, `tonoEstadoOt` (Task 1 ya cambió la etiqueta).
- Produces: mismo selector `app-ot-timeline`, mismos inputs (`estadoActual`, `historial`). Nuevos `data-testid`: `timeline-resumen` (botón), `timeline-actual` (etiqueta del paso actual), `timeline-progreso` («Paso N de 7»). `timeline-pasos` y `timeline-historial` solo existen con el desplegable abierto. Solo móvil: la web (`src/app/shared/ot-timeline`, admin) no cambia.

Diseño:
- Encabezado igual: `h2` «Ciclo del servicio» + nota. El chip de estado del encabezado se quita (lo repetía el resumen).
- Debajo, un `<button type="button" class="cd-timeline__resumen">` de ancho completo, ≥ 56 px de alto, con `aria-expanded` y `aria-controls="cd-timeline-detalle"`: nodo con el icono del paso actual (estilo `is-current`) · columna con la etiqueta del paso actual (Space Grotesk 15 px/700, `timeline-actual`) y debajo «Paso N de 7 · {hora del paso, `date:'short'`}» (12 px, `--cd-text-3`, `.tnum`; sin hora si el historial no la trae) · `chevron-down-outline` que rota 180° al abrir (sin transición con `prefers-reduced-motion`).
- Sin paso actual (`CANCELADA`, `DISPUTADA`, `SIN_TECNICOS_DISPONIBLES`): la etiqueta es `ETIQUETA_ESTADO_OT[estado]` dentro de un `cd-chip cd-chip--{tono}` y no hay «Paso N de 7».
- `FINALIZADA` es paso actual 7 de 7.
- Abierto: `<div id="cd-timeline-detalle">` con el `<ol>` de pasos actual y el `<details>` de historial, tal como hoy. Cerrado por defecto; estado en `readonly abierto = signal(false)`.
- Nuevos `computed` en la clase: `pasoActual(): TimelinePaso | null` y `numeroPaso(): number` (1-based, 0 si no hay paso actual).

- [ ] **Step 1: Escribir los tests nuevos** en `ot-timeline.component.spec.ts` (con el `montar` existente):

```ts
it('cerrado por defecto: muestra solo el paso actual', () => {
  const raiz = montar('EN_REPARACION', [entrada('EN_REPARACION', '2026-11-03T12:00:00Z')]);
  const resumen = raiz.querySelector('[data-testid="timeline-resumen"]')!;
  expect(resumen.getAttribute('aria-expanded')).toBe('false');
  expect(raiz.querySelector('[data-testid="timeline-actual"]')!.textContent).toContain('Servicio en ejecución');
  expect(raiz.querySelector('[data-testid="timeline-progreso"]')!.textContent).toContain('Paso 6 de 7');
  expect(raiz.querySelector('[data-testid="timeline-pasos"]')).toBeNull();
});

it('al tocar el resumen despliega los siete pasos', () => {
  const { fixture, raiz } = montar('EN_CAMINO', []);
  const resumen = raiz.querySelector<HTMLButtonElement>('[data-testid="timeline-resumen"]')!;
  resumen.click();
  fixture.detectChanges();
  expect(resumen.getAttribute('aria-expanded')).toBe('true');
  expect(raiz.querySelectorAll('[data-testid^="timeline-paso-"]').length).toBe(7);
});

it.each(['CANCELADA', 'DISPUTADA', 'SIN_TECNICOS_DISPONIBLES'] as EstadoOt[])(
  'fuera del ciclo (%s) nombra el estado y no muestra progreso', (estado) => {
    const raiz = montar(estado, []);
    expect(raiz.querySelector('[data-testid="timeline-actual"]')!.textContent).toContain(ETIQUETA_ESTADO_OT[estado]);
    expect(raiz.querySelector('[data-testid="timeline-progreso"]')).toBeNull();
  });
```

Cambiar `montar` para que devuelva `{ fixture, raiz }` (los tests de arriba que usan `const raiz = montar(...)` pasan a `const { raiz } = montar(...)`); importar `ETIQUETA_ESTADO_OT` de `@core/service/estado-ot`. Los 4 tests existentes (horas e historial plegado) abren el desplegable antes de asertar: cambian porque la tarea cambia la estructura (los pasos ya no están en el DOM cerrado).

- [ ] **Step 2: Correr y ver fallar:** `cd frontend && npm run mobile:test -- ot-timeline` → FAIL (no existe `timeline-resumen`).
- [ ] **Step 3: Implementar** plantilla, `abierto`, `pasoActual`, `numeroPaso` y `alternar(): void` en `ot-timeline.component.ts`; estilos `.cd-timeline__resumen`, `__resumen-texto`, `__resumen-progreso`, `__chevron` (+ `.is-abierto`) en `pantallas.css` con `var(--cd-*)` solamente; foco visible heredado (UI-A2).
- [ ] **Step 4: Correr y ver pasar:** `npm run mobile:test` (incluye `seguimiento-ot.page.spec.ts`) y `npm run ui:check` → PASS.
- [ ] **Step 5: Verificar layout:** `npm run ui:audit` (backend en 8090 + app en 4200; ver `DESIGN.md` §10) o capturas a 320/360/390/430/768 de `/cliente/ot/:id` cerrado y abierto, con una OT en `EN_REPARACION` (Review Focus 5).
- [ ] **Step 6: Commit** `feat(mobile): el ciclo del servicio se pliega y muestra solo el paso actual`.

---

### Task 3: Tarjetas del Historial con orden y jerarquía

**Files:**
- Modify: `frontend/projects/mobile/src/app/pages/equipos/equipos.page.ts`
- Modify: `frontend/projects/mobile/src/styles/pantallas.css` (bloque «Historial», ~l.1590-1615) y `frontend/projects/mobile/src/styles/componentes.css` (primitiva de sección)
- Modify: `DESIGN.md:36` (anotar la enmienda), `docs/superpowers/specs/2026-11-27-observaciones-historial-recarga-design.md:21` (línea tachada + nueva regla, fecha 2026-12-02)
- Test: `frontend/projects/mobile/src/app/pages/equipos/equipos.page.spec.ts`

**Interfaces:**
- Consumes: `esOtActiva(ot)`, `ETIQUETA_ESTADO_OT`, `tonoEstadoOt`, `categoriaLabel`, `iconoCategoria`, `PriorityChipComponent`.
- Produces: `readonly activas = computed<OtResponse[]>()` y `readonly anteriores = computed<OtResponse[]>()` (ambas de la más reciente a la más antigua, sin fecha al final; reemplazan a `ordenes`). Primitiva CSS reutilizable `.cd-seccion`, `.cd-seccion__titulo`, `.cd-seccion__conteo` (la usa también la Tarea 5). `data-testid`: `historial-seccion-activas`, `historial-seccion-anteriores`, `historial-ot` (ahora es el `<button>`).

Diseño:
- Dos secciones en este orden: **«En curso»** (`esOtActiva`) y **«Anteriores»** (el resto). Cada sección: `h2.cd-seccion__titulo` (Space Grotesk 16 px/700, frase) + conteo `.cd-seccion__conteo` (Space Mono 12 px `.tnum`, `--cd-text-4`). 24 px entre secciones, 12 px entre título y primera tarjeta. Una sección sin órdenes no se pinta.
- La tarjeta entera es `<button type="button" class="cd-historial-card" data-testid="historial-ot" (click)="abrir(ot)">` con `aria-label="Abrir {categoría} {código}"`; se quita el botón «Revisar» (un solo control por tarjeta, UI-A3). Fondo `--cd-surface`, borde 1 px `--cd-line`, radio `--cd-radius`, padding 16, `gap` 12 entre filas, `text-align:left`, `width:100%`; `:active` → `--cd-surface-2`.
  - Fila 1: icono de categoría en pozo 40×40 · título (categoría, Grotesk 16/700) con el código debajo (Space Mono 12, `--cd-text-4`) · `chevron-forward-outline` 20 px `--cd-text-4` a la derecha, `aria-hidden`.
  - Fila 2: chip de estado (+ `app-priority-chip` con palabra solo si activa — regla vigente).
  - Fila 3: falla, 14 px, `--cd-text-2`, máx. 2 líneas (clamp actual).
  - Fila 4 (pie), separada por borde superior 1 px `--cd-line` y 12 px de padding: `calendar-outline` + fecha (`date:'mediumDate'`, mono 12 `.tnum`) · `location-outline` + `direccion || barrio` en una línea con elipsis. Iconos 16 px `aria-hidden`. Si no hay fecha ni lugar, no hay pie ni borde.
- En `DESIGN.md:36` añadir: «Enmienda 2026-12-02 (dueño): tarjeta entera tocable con chevron, sin botón «Revisar», agrupada en «En curso» / «Anteriores»; ver plan `docs/superpowers/plans/2026-12-02-pulido-ux-auditoria.md` Tarea 3.»

- [ ] **Step 1: Escribir los tests** (reusar los fixtures de OT del spec actual):

```ts
it('agrupa en «En curso» y «Anteriores», cada una de la más reciente a la más antigua', () => {
  // 2 activas (2026-11-01, 2026-11-05) + 2 finalizadas (2026-10-01, 2026-10-10)
  const activas = raiz.querySelector('[data-testid="historial-seccion-activas"]')!;
  expect(activas.querySelector('h2')!.textContent).toContain('En curso');
  expect(codigosEn(activas)).toEqual(['OT-B' /*11-05*/, 'OT-A' /*11-01*/]);
  expect(codigosEn(raiz.querySelector('[data-testid="historial-seccion-anteriores"]')!)).toEqual(['OT-D', 'OT-C']);
});

it('no pinta una sección vacía', () => {
  // solo finalizadas
  expect(raiz.querySelector('[data-testid="historial-seccion-activas"]')).toBeNull();
});

it('la tarjeta entera abre el seguimiento', () => {
  (raiz.querySelector('[data-testid="historial-ot"]') as HTMLButtonElement).click();
  expect(router.navigate).toHaveBeenCalledWith(['/cliente/ot', 'ot-b']);
  expect(raiz.querySelector('[data-testid="historial-revisar"]')).toBeNull();
});

it('una orden sin fecha ni lugar va al final y no deja pie vacío', () => {
  const ultima = [...raiz.querySelectorAll('[data-testid="historial-ot"]')].at(-1)!;
  expect(ultima.querySelector('.cd-historial-card__pie')).toBeNull();
});
```

Los tests que usaban `historial-revisar` pasan a `historial-ot` (la tarea quita ese botón).

- [ ] **Step 2: Correr y ver fallar:** `npm run mobile:test -- equipos` → FAIL.
- [ ] **Step 3: Implementar** `activas`/`anteriores`, la plantilla y los estilos (`.cd-seccion*` en `componentes.css`; `.cd-historial-card*` en `pantallas.css` reemplazando `.cd-historial__*` que queden sin uso). Iconos nuevos (`chevron-forward-outline`, `calendar-outline`, `location-outline`): registrarlos en `main.ts` si no lo están.
- [ ] **Step 4: Correr y ver pasar:** `npm run mobile:test`, `npm run ui:check` → PASS.
- [ ] **Step 5: Verificar** a 320/360/390/430/768 (`ui:audit` o capturas de `/cliente/equipos`) con dirección larga: sin desborde, chevron visible, target ≥ 44.
- [ ] **Step 6: Actualizar** `DESIGN.md:36` y la línea 21 del spec del Historial.
- [ ] **Step 7: Commit** `feat(mobile): historial agrupado con tarjetas tocables y jerarquía clara`.

---

### Task 4: Avisos (toasts) compactos

**Files:**
- Modify: `frontend/projects/mobile/src/app/core/toast.service.ts`
- Modify: `frontend/projects/mobile/src/styles/pantallas.css:3420-3461`
- Test: `frontend/projects/mobile/src/app/core/toast.service.spec.ts`

**Interfaces:**
- Produces: misma API (`mostrar`, `success`, `error`, `info`, `warning`); `create()` recibe además `swipeGesture: 'vertical'` y `cssClass: ['cd-toast', CLASE_POR_TIPO[tipo]]` (sin cambio).

Diseño (valores fijos):
- `ion-toast.cd-toast`: `--width: calc(100% - 2rem)`, `--max-width: 24rem`, `--border-radius: var(--cd-radius-sm)` (12 px), `--min-height: 0`.
- `::part(container)`: `padding: 0.5rem 0.25rem 0.5rem 0.75rem; gap: 0.5rem`.
- `::part(header)`: `font-size: 0.875rem` (14 px), `line-height: 1.3`, peso 600.
- `::part(message)`: `font-size: 0.8125rem` (13 px), `line-height: 1.35`, `--cd-text-3`.
- `::part(icon)`: `font-size: 1.125rem` (18 px).
- El botón cerrar mantiene el target 44×44 (`::part(button)`), pero su icono baja a 18 px.
- Deslizar hacia arriba cierra el aviso (`swipeGesture: 'vertical'`).

- [ ] **Step 1: Test nuevo:** `it('el aviso se cierra deslizando', …)` → `expect(controller.create).toHaveBeenCalledWith(expect.objectContaining({ swipeGesture: 'vertical', position: 'top' }))`.
- [ ] **Step 2: Correr y ver fallar:** `npm run mobile:test -- toast` → FAIL.
- [ ] **Step 3: Implementar** la opción y los estilos de arriba.
- [ ] **Step 4: Correr y ver pasar:** `npm run mobile:test`, `npm run ui:check` (UI-T1: nada < 12 px) → PASS.
- [ ] **Step 5: Verificar** con captura a 360 px de un aviso con título + mensaje de dos líneas (p. ej. «Presupuesto enviado» en seguimiento): alto total ≤ ~64 px con una línea de mensaje.
- [ ] **Step 6: Commit** `feat(mobile): avisos más pequeños y claros, se cierran deslizando`.

---

### Task 5: Ritmo de espacio y jerarquía global (aire para respirar)

**Files:**
- Modify: `frontend/projects/mobile/src/styles/tokens.css` (tokens de espacio)
- Modify: `frontend/projects/mobile/src/styles/componentes.css` (`ion-card.cd-card`, `section.cd-card + section.cd-card`, `.cd-marca`)
- Modify: `frontend/projects/mobile/src/styles/pantallas.css` (`.cd-page .cd-hero`, `.cd-hero h1`, `.cd-hero__nota`, `ion-content.ion-padding`)

**Interfaces:**
- Consumes: `.cd-seccion*` de la Tarea 3.
- Produces: tokens `--cd-space-1: 0.25rem`, `--cd-space-2: 0.5rem`, `--cd-space-3: 0.75rem`, `--cd-space-4: 1rem`, `--cd-space-5: 1.5rem`, `--cd-space-6: 2rem`, `--cd-space-7: 3rem` (la escala de `DESIGN.md` §2.4), declarados una sola vez.

Cambios (y nada más):
| Selector | Hoy | Nuevo |
|---|---|---|
| `ion-card.cd-card` margin-bottom | `0.75rem` | `var(--cd-space-4)` |
| `section.cd-card + section.cd-card` margin-top | `0.75rem` | `var(--cd-space-4)` |
| `.cd-marca` margin-bottom | `0.75rem` | `var(--cd-space-5)` |
| `.cd-page .cd-hero` margin-bottom | `1rem` | `var(--cd-space-5)` |
| `.cd-hero` gap | `0.35rem` | `var(--cd-space-2)` |
| `.cd-hero h1` font-size | `1.35rem` | `1.375rem` (22 px, techo del rango) |
| `.cd-hero__nota` | `0.8rem`, `--cd-muted` | `0.875rem`, `var(--cd-text-3)` |
| `ion-content.ion-padding` `--padding-bottom` | `1rem` | `var(--cd-space-6)` |
| `.cd-seccion + .cd-seccion` margin-top | — | `var(--cd-space-5)` |

Además, en `DESIGN.md` §2.4 fila «Escala de espacio» añadir «tokens `--cd-space-1…7`».

- [ ] **Step 1: Medir antes:** `npm run ui:check` y `npm run ui:audit` (o capturas a 360 px de panel-cliente, equipos, panel-tecnico, ofertas-tecnico, cuenta, seguimiento) → guardar como «antes».
- [ ] **Step 2: Aplicar** la tabla.
- [ ] **Step 3: Verificar:** `npm run ui:check` (`check-styles` sin token duplicado, hex sin subir), `npm run mobile:test`, `npm run mobile:build` → PASS.
- [ ] **Step 4: Medir después:** `npm run ui:audit` a 320/360/390/430/768 → 0 hallazgos; capturas «después» de las mismas 6 pantallas adjuntas a la entrega.
- [ ] **Step 5: Commit** `style(mobile): escala de espacio en tokens y más aire entre bloques`.

---

### Task 6: «¿Olvidaste tu contraseña?» en el móvil (F1)

**Files:**
- Create: `frontend/projects/mobile/src/app/pages/recuperar/recuperar.page.ts`
- Create: `frontend/projects/mobile/src/app/pages/recuperar/recuperar.page.spec.ts`
- Modify: `frontend/projects/mobile/src/app/app.routes.ts` (ruta pública `recuperar` junto a `registro`)
- Modify: `frontend/projects/mobile/src/app/app.routes.spec.ts`
- Modify: `frontend/projects/mobile/src/app/pages/login/login.page.ts` (+ su spec) — enlace bajo el campo de contraseña
- Modify: `docs/design/NAVEGACION.md` (§1 fila Recuperar; §2 F1 → «Hecho 2026-12-02»; §3 fila en «login · registro · solo-web · recuperar»)

**Interfaces:**
- Consumes: `UsuariosApi.solicitarRecuperacion(correo: string): Observable<{ mensaje: string }>` (`frontend/src/app/core/service/usuarios-api.ts:91`), `mensajeErrorAccion`.
- Produces: `class RecuperarPage` (selector `app-mobile-recuperar`), ruta `/recuperar` sin `canActivate`, `title: 'Recuperar contraseña · Cold Day'`.

Diseño (plantilla **Auth** de `DESIGN.md` §5.1, misma piel que login):
- Título «Recupera tu contraseña»; texto «Escribe el correo de tu cuenta y te enviamos un enlace para crear una nueva.»
- Un campo `type="email"` con etiqueta visible «Correo», validación `required` + `email`, error inline con `aria-describedby`/`aria-invalid`.
- CTA «Enviar enlace» (carga: spinner + «Enviando…», `aria-busy`, sin doble envío).
- Éxito (`data-testid="recuperar-enviado"`, `role="status"`): «Si el correo está registrado, te llegará un enlace en unos minutos. Ábrelo y crea tu nueva contraseña.» + enlace «Volver a iniciar sesión». Mismo texto exista o no la cuenta.
- Error (`data-testid="recuperar-error"`, `role="alert"`): `mensajeErrorAccion(err)`; el formulario sigue editable.
- `ion-back-button` con `aria-label="Volver"` y `defaultHref="/login"` (UI-N2).
- Login: bajo el campo contraseña, `<a routerLink="/recuperar" data-testid="ir-recuperar">¿Olvidaste tu contraseña?</a>` (target ≥ 44 px de alto).

- [ ] **Step 1: Escribir los tests** de `recuperar.page.spec.ts` (con `UsuariosApi` mock):
  - `envía el correo y muestra el mensaje neutro` → `solicitarRecuperacion` llamado con `'ana@correo.co'`; `recuperar-enviado` contiene «Si el correo está registrado».
  - `no envía con un correo inválido` → con `'ana@'`, no llama a la API y el campo tiene `aria-invalid="true"`.
  - `un error de red no se muestra como éxito` → `throwError(() => new HttpErrorResponse({ status: 0 }))` ⇒ existe `recuperar-error`, no existe `recuperar-enviado`.
  - `bloquea el doble envío` → dos clics seguidos con la API pendiente ⇒ una sola llamada.
  - En `app.routes.spec.ts`: `keeps password recovery public` → ruta `recuperar` con `loadComponent` y sin `canActivate`.
  - En `login.page.spec.ts`: existe `[data-testid="ir-recuperar"]` con `href` que termina en `/recuperar`.
- [ ] **Step 2: Correr y ver fallar:** `npm run mobile:test` → FAIL (no existe la página).
- [ ] **Step 3: Implementar** página, ruta y enlace.
- [ ] **Step 4: Correr y ver pasar:** `npm run mobile:test` (incluye el spec de alcanzabilidad UI-N1 contra NAVEGACION §1), `npm run ui:check`, `npm run mobile:build` → PASS.
- [ ] **Step 5: Actualizar** `docs/design/NAVEGACION.md` §1–§3.
- [ ] **Step 6: Commit** `feat(mobile): recuperar contraseña desde el login`.

---

### Task 7: Correo de recuperación por Resend sin ambigüedad y declarado en el blueprint

**Files:**
- Modify: `backend/src/main/java/com/sena/cold_day/core/modules/usuarios/infrastructure/mail/SmtpNotificadorRecuperacion.java:27`
- Modify: `backend/src/main/java/com/sena/cold_day/core/modules/usuarios/infrastructure/mail/ResendNotificadorRecuperacion.java` (log de arranque)
- Modify: `render.yaml` (bloque `cold-day-backend.envVars`), `backend/.env.example` (bloque de correo, l.72-82)
- Create: `backend/src/test/java/com/sena/cold_day/core/modules/usuarios/infrastructure/mail/NotificadorRecuperacionSeleccionTest.java`

**Interfaces:**
- Produces: exactamente **un** bean `NotificadorRecuperacion` para cada combinación de `app.mail.enabled` × `app.mail.provider`.

Regla de selección:
| `app.mail.provider` | `app.mail.enabled` | Bean |
|---|---|---|
| `resend` | cualquiera | `ResendNotificadorRecuperacion` |
| `smtp` o ausente | `true` | `SmtpNotificadorRecuperacion` |
| `smtp` o ausente | `false`/ausente | `LoggingNotificadorRecuperacion` |

- [ ] **Step 1: Correr** `node backend/scripts/check-backend-rules.mjs` y anotar.
- [ ] **Step 2: Escribir el test** con `ApplicationContextRunner` (registrar `MailConfig` + los tres adaptadores, `MailProperties` con `from`/`resetUrlBase` válidos; para SMTP basta con `host`):

```java
@ParameterizedTest
@CsvSource({
    "resend, true,  ResendNotificadorRecuperacion",
    "resend, false, ResendNotificadorRecuperacion",
    "smtp,   true,  SmtpNotificadorRecuperacion",
    "smtp,   false, LoggingNotificadorRecuperacion",
})
void eligeUnSoloNotificador(String provider, boolean enabled, String esperado) {
    runner.withPropertyValues("app.mail.provider=" + provider, "app.mail.enabled=" + enabled, /* from, host, reset-url-base */)
          .run(ctx -> {
              assertThat(ctx).hasSingleBean(NotificadorRecuperacion.class);
              assertThat(ctx.getBean(NotificadorRecuperacion.class).getClass().getSimpleName()).isEqualTo(esperado);
          });
}
```

Más un caso sin `app.mail.provider` y con `enabled=true` ⇒ `SmtpNotificadorRecuperacion`.
- [ ] **Step 3: Correr y ver fallar:** `cd backend && .\gradlew.bat test --tests "*NotificadorRecuperacionSeleccion*"` → FAIL en `resend, true` (dos beans).
- [ ] **Step 4: Implementar:** a `SmtpNotificadorRecuperacion` sumarle la condición `app.mail.provider` = `smtp` con `matchIfMissing = true` (además de `app.mail.enabled=true`). En `ResendNotificadorRecuperacion`, un `log.info` al construirse: «Correo de cuenta: Resend activo (from={from}, api key {presente|ausente})» — nunca el valor de la key.
- [ ] **Step 5: Correr y ver pasar:** el test nuevo + `.\gradlew.bat build --console=plain` (Docker) + `node scripts/check-backend-rules.mjs` → PASS, ninguna regla sube.
- [ ] **Step 6: Declarar en `render.yaml`** (con comentario de una línea cada una): `MAIL_PROVIDER` `value: "resend"`; `RESEND_API` `sync: false`; `MAIL_FROM` `sync: false` (remitente de un dominio verificado en Resend). En `backend/.env.example`, documentar `MAIL_PROVIDER=resend` y `RESEND_API=` (vacío).
- [ ] **Step 7: Commit** `fix(usuarios): un solo notificador de correo y Resend declarado en render.yaml`.
- [ ] **Step 8 (manual, del dueño — el agente no toca el dashboard ni prod):** en Render confirmar `MAIL_PROVIDER=resend`, `RESEND_API`, `MAIL_FROM`, `MAIL_RESET_URL_BASE`; en Resend, dominio del `MAIL_FROM` verificado; tras el deploy, buscar en el log de arranque «Resend activo … api key presente» y pedir una recuperación con un correo propio desde la app (Tarea 6). Reportar al agente si llegó.

---

### Task 8: Documentos al día (Mapbox hecho, auditoría, pendientes)

**Files:**
- Modify: `docs/pendientes.md` (§0 y §2.6; fecha de estado 2026-12-02)
- Modify: `ARQUITECTURA.md:292`

- [ ] **Step 1:** En `docs/pendientes.md` §0, reemplazar la viñeta «Mapas (2.6)» por: «Mapas: migración a Mapbox cerrada en backend, core, móvil y web (la web ya no tiene mapas). Queda manual: restricción por URL del token `pk.*` para el origen nativo y WebGL en Android real.» Reemplazar «B4» por esa misma verificación del token de Mapbox. En §2.6, marcar la deuda (1)(2)(3)(5) como cerrada (2026-12-02) y conservar (4) como verificación en dispositivo. Añadir viñeta «Correo: Resend declarado (Tarea 7); verificación en prod pendiente del dueño» y la lista «Sigue abierto» de la sección *Pendientes* de este plan.
- [ ] **Step 2:** En `ARQUITECTURA.md:292`, cambiar `GOOGLE_MAPS_API_KEY` por `MAPBOX_ACCESS_TOKEN`, `MAPBOX_BROWSER_TOKEN`, `RESEND_API`.
- [ ] **Step 3: Verificar:** `grep -n -i "google_maps\|@angular/google-maps" docs/pendientes.md ARQUITECTURA.md` solo devuelve líneas marcadas como historia/cerradas.
- [ ] **Step 4: Commit** `docs: pendientes y arquitectura reflejan Mapbox y Resend`.

---

## Orden y dependencias

`1 → 2` (2 muestra la etiqueta de 1) · `3 → 5` (5 reutiliza `.cd-seccion`) · `4`, `6`, `7`, `8` independientes (7 es backend; 8 al final para reflejar lo hecho). Al cerrar todo: `npm run ui:check`, `npm run mobile:test`, `npm run mobile:build`, `npx ng test app --watch=false`, `node backend/scripts/check-backend-rules.mjs`, `.\gradlew.bat build`.

## Fuera de alcance (propuesto como siguiente paso)

Un rediseño pantalla por pantalla (seguimiento, panel técnico, ejecución, radar) con crítica de diseño sobre capturas reales. La Tarea 5 cambia el ritmo global; la jerarquía interna de cada pantalla merece su propio plan, una pantalla por commit (`DESIGN.md` §5.1).
