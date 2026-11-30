# iOS: compilar e instalar con cuenta gratuita de Apple

Estado al 2026-11-30: la plataforma `frontend/ios` está generada (Capacitor 8, Swift Package Manager). **No se ha compilado todavía en Xcode.** Publicar en la App Store sigue pendiente de validar con el jefe.

## Límites de la cuenta gratuita (Personal Team)

- Solo se instala desde Xcode en tu propio iPhone (cable o red local). No hay TestFlight, App Store ni IPA para repartir.
- La firma vence a los 7 días: se vuelve a instalar desde Xcode.
- Máximo 3 apps instaladas así por dispositivo.
- **No hay notificaciones push** (APNs exige la cuenta de pago). La app solo registra push en Android (`soportaPush` en `core/push.ts`).

## En el Mac

Requisitos: Xcode 26 o superior y Node 22 o superior.

1. Clona el repo y copia a mano `frontend/.env` (no está en git). Necesita `MOBILE_API_ORIGIN` (solo el host) y la key de Maps.
2. Desde `frontend/`: `npm install`
3. `npm run mobile:ios` (compila la app y la copia a `ios/`).
4. `npx cap open ios`
5. Xcode > Settings > Accounts: agrega tu Apple ID.
6. Target **App** > Signing & Capabilities: marca *Automatically manage signing* y elige tu *Personal Team*. Si el Bundle Identifier `com.coldday.app` no está disponible, cámbialo solo en Xcode (por ejemplo `com.coldday.app.dev`) y no lo subas.
7. En el iPhone: Ajustes > Privacidad y seguridad > Modo de desarrollador.
8. Elige tu iPhone arriba en Xcode y pulsa Run. La primera vez: Ajustes > General > VPN y gestión de dispositivos > confía en tu certificado.

Para probar sin iPhone ni firma, elige un simulador.

## Antes de probar contra producción

- Agrega `capacitor://localhost` a `CORS_ALLOWED_ORIGINS` del backend (sin quitar los valores actuales). El 2026-11-30 producción respondía 403 a ese origen, así que en iPhone no funcionaría ni el inicio de sesión.
- Si el mapa no carga, revisa las restricciones por referente de la key de Maps.

## Pendiente

- Revisar en iPhone: áreas seguras, teclado, navegación atrás, mapas, cámara, GPS y SSE en segundo plano.
- Con cuenta de pago: capacidad de push, clave APNs, Firebase para iOS (`GoogleService-Info.plist` y token FCM), plataforma `IOS` al registrar el dispositivo, TestFlight y ficha de la App Store.
