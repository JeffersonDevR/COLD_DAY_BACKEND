---
target: the mobile app
p3_count: 7
url: "http://localhost:4200"
pr: 
title: "Cold Day mobile"
total_score: 17
max_score: 40
na_heuristics: 
p0_count: 1
p1_count: 17
p2_count: 23
heuristics: [{"n":1,"score":2},{"n":2,"score":2},{"n":3,"score":2},{"n":4,"score":2},{"n":5,"score":1},{"n":6,"score":2},{"n":7,"score":1},{"n":8,"score":2},{"n":9,"score":2},{"n":10,"score":1}]
target_identity: "file:C:\\Users\\SENA\\Documents\\COLD_DAY_BACKEND\\frontend\\projects\\mobile"
timestamp: 2026-12-10T14-54-20Z
slug: frontend-projects-mobile
---
Method: dual-agent (A: design review · B: detector + browser), run sequentially (shared browser session)

# Critique: Cold Day mobile app (frontend/projects/mobile)

## Design Health Score
| # | Heuristic | Score | Key issue | Next point |
|---|---|---|---|---|
|1|Visibility of system status|2|Order, record and availability states contradict each other|F2, F9, F10, F36|
|2|Match with the real world|2|Voseo, Argentine terms, jargon|F5, F6, F30|
|3|User control and freedom|2|No exit on money actions, no post-service claim|F4, F11, F16|
|4|Consistency and standards|2|Two totals, mixed casing and headers|F1, F23, F25, F26|
|5|Error prevention|1|Finalize, approve and pay are one tap|F4, F15, F24|
|6|Recognition over recall|2|Needed data not on screen|F7, F8, F14|
|7|Flexibility and efficiency|1|No call/navigate, no repeat request|F7, F37, F38|
|8|Aesthetic and minimal design|2|Repeated states, competing CTAs, dead features|F19, F20, F27, F28|
|9|Error recovery|2|Transient toasts, scary 403, geolocation dead end|F12, F13, F33|
|10|Help and documentation|1|No help or contact anywhere|F17|
|**Total**||**17/40**|**Poor**||

## Design Specificity Verdict
Specific data model (OT code, visit/labor/parts breakdown, 90-day acta, commission blocking), generic experience (glow logo, "Sistema activo" pill, mono eyebrows, cyan on navy, stacked cards). Households see "Cold Day · Ops".

Deterministic scan: 5 `overused-font` findings (styles/pantallas.css 2801, 2816, 2866, 2877, 3245), all false positives (DESIGN.md mandates Space Grotesk). Browser: 1.2:1 contrast and text-occlusion warnings are false positives; low-contrast 4.1/4.2 is real. ui:check passes (UI-L1 voseo 5/5, D1 1/1, D2 4/4, D3 1/1).

## Overall Impression
Looks finished, breaks where trust matters: money and order status. Biggest opportunity: one honest account of each order (cost, paid, next step, who to call).

## What's Working
- Clear cost breakdown, including that the visit is charged on rejection.
- Consistent shell: labelled tabs, 48px thumb CTAs, 3-step wizard with editable review.
- Honest details: recovery does not reveal accounts; acta button explains why it is disabled.

## Priority Issues
1. [F1 · P0] Two totals for one OT ($180.000 vs $210.000). One shared "Total con visita". /impeccable harden
2. [F4, F15 · P1] Money actions are one tap. Confirmation sheet, no default method. /impeccable harden
3. [F7, F8 · P1] Technician cannot call/navigate, nor see where to pay commission. /impeccable shape
4. [F2, F9–F13 · P1] Statuses contradict or dead-end. Derive from real state; give a next step. /impeccable clarify, harden
5. [F3, F5, F6 · P1] Unsupported "póliza" claim, voseo, Argentine words. /impeccable clarify

## Persona Red Flags
- Técnico: F7, F4, F8, F9, F14, F37.
- Cliente: F1, F3, F10, F11, F17, F18.
- Casey: F12; wizard returns to step 1 after interruption, photo lost.
- Jordan: F21, F30, F24; "visita", "consignar", "auxiliares" unexplained.
- Sam: F23, F33; critical errors in toasts; custom radio group lacks arrow keys.

## Minor Observations
History overflows sideways (485px in 390px); consent checkbox 35px; signature placeholder 2.26:1; oversized faded icons in empty-state buttons.

Cognitive load: 4/8 fail (single focus, hierarchy, minimal choices, working memory). Emotional journey: polished entry, low point at tracking/payment, weak ending.

## Questions to Consider
- What if the job screen showed only where to go, who to call, what next?
- Where does the client tap on day 45 when the fault returns?
- Does a household need "Ops" and coordinates, or a name, face and phone?

## Not verified
Live offers, active/en-route OT, technician execution screen (code only), supplier offers, real Android device, large fonts, sunlight.

## All Findings
Paths relative to frontend/projects/mobile/src/app.

| ID | P | H | Where | What | Fix |
|---|---|---|---|---|---|
|F1|P0|4|seguimiento-ot.page.html:238-243,428; diagnostico.page.ts:120|Tracking total excludes visit; diagnosis/payment include it|One shared total with visit|
|F2|P1|1|ejecucion-ot.page.html:229; client OT|"Acta enviada" vs "Sin acta registrada"|Derive from real acta|
|F3|P1|2|pago-acta.page.html:165-170|Unsupported "póliza y auditoría" claim in signed acta|Confirm with owner or remove|
|F4|P1|5|ejecucion-ot.page.html:360; .ts:131,537|Finalize and charge in one tap, cash default|Confirm sheet, no default|
|F5|P1|2|login.page.ts:133; solicitar; calificar; app.routes.ts:35,228; solo-web|Voseo|Tuteo|
|F6|P1|2|solicitar-servicio.page.ts:58,64|"Heladeras y freezers", "Tableros y tomas"|Colombian terms|
|F7|P1|7|ejecucion-ot.page.html|No call or maps link|"Llamar", "Cómo llegar" 48px|
|F8|P1|6|liquidaciones-tecnico.page.html:30,193|Consignment has no payee data|Show account with copy|
|F9|P1|1|panel-tecnico.page.html:7,92|"Disponible" while unreachable|One derived state|
|F10|P1|1|pago-acta.page.html:87|Finished order shows travel text; no payment status|State paid/how|
|F11|P1|3|seguimiento-ot.page.html:271|No claim after completion despite 90-day warranty|Add report/claim path|
|F12|P1|9|solicitar-servicio.page.ts:530,633|Location failure dead-ends, toast only|Inline error, manual fallback|
|F13|P1|9|solicitudes-proveedor.page.ts|Red 403 on first load for new supplier|Handle expected 403|
|F14|P1|6|ofertas-tecnico.page.html:119|Offer accepted without pay info; "Auxiliares" unexplained|Explain, show fee, confirm/undo|
|F15|P1|5|diagnostico.page.html:240; seguimiento-ot.page.ts:503|Approve and pay-visit are one tap, cash default|Confirm with total and method|
|F16|P1|3|orden-reglas.ts:13|"Sin técnicos" has no next step|Retry prefilled or contact|
|F17|P1|10|cuenta.page.ts:55|No help or support|Add help, warranty terms, policy|
|F18|P1|2|registro.page.ts:188|Data consent with no policy link|Link policy|
|F19|P2|8|shared/foto-local|Photo picker uploads nothing|Remove until upload exists|
|F20|P2|8|follow-up, execution|State repeated 2-3 times|One statement|
|F21|P2|4|solicitar-servicio.page.ts:140,252,278,304|Duplicated title, wrong numbering|Drop numbers|
|F22|P2|1|documentos-proveedor.page.ts|"Validación en curso" with zero documents|Tie to real status|
|F23|P2|4|styles/base.css:24; pantallas.css:1500,1954|Card text grey, 4.07-4.28:1|Use text tokens|
|F24|P2|5|login, registro, calificar, perfil, wizard|Disabled submit with no reason|Enable, show errors|
|F25|P2|4|multiple|Casing and button styles drift|Sentence case|
|F26|P2|4|detail headers|Mono eyebrows over titles|Remove|
|F27|P2|8|ofertas-tecnico.page.html:81|Two filled CTAs, duplicate route|Remove one|
|F28|P2|8|pantallas.css:241; panel-tecnico.page.html:191|Oversized faded button icons, blank empty-state icon|Scope selector, register icon|
|F29|P2|8|pantallas.css:1665,1765|History overflows to 485px|minmax(0,1fr)|
|F30|P2|2|login, panel, solicitar|"Ops", "B2C", "broadcast", coordinates|Plain language|
|F31|P2|1|cuenta.page.ts:155|Email lost after reload|Persist or fetch|
|F32|P2|4|cuenta.page.ts:77|Row promises documents the screen lacks|Match label|
|F33|P2|9|registro.page.ts:122|Field errors not associated or announced|aria-describedby, role=alert|
|F34|P2|5|registro.page.ts:269|Phone accepts any 7 characters|Digit pattern|
|F35|P2|3|diagnostico.page.html:165|Reject panel may open off screen|Bottom sheet|
|F36|P2|1|diagnostico.page.html:227|Approve CTA may show with no budget|Require presupuesto|
|F37|P2|7|ejecucion-ot.page.html:104|Mock catalog, typing-heavy diagnosis|Label or remove, steppers|
|F38|P2|7|solicitar|No repeat request or saved address|Repeat from history|
|F39|P2|8|login.page.ts:49,137|Static "Sistema activo", end-to-end encryption claim|Delete|
|F47|P2|5|registro .cd-legal|Checkbox 313x35, under 44px|Raise to 44px|
|F48|P2|4|pantallas.css:2444|Signature placeholder 2.26:1|Raise contrast|
|F40|P3|4|shared/ui/marca-barra|Role chip looks tappable|Neutral label|
|F41|P3|8|seguimiento-ot.page.html:249|Cancellation policy on finished orders|Only when cancellable|
|F42|P3|4|seguimiento-ot.page.html:204|Chat icon for diagnosis|Document icon|
|F43|P3|2|follow-up|Raw enum, seconds, ungrouped phone|Format|
|F44|P3|4|documentos, liquidaciones|"+ Cancelar" keeps plus icon|Swap icon|
|F45|P3|8|solicitar|Truncated placeholder|Helper text|
|F46|P3|4|multiple|Uneven loading/error states; documentos-proveedor has no error state|Standardize|
