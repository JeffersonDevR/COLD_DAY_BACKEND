# iOS en un Mac con Xcode 15.2 (rama `ios/capacitor-6`)

Estado al 2026-11-30: proyecto generado con Capacitor 6.2 y CocoaPods. **No se ha compilado todavía en Xcode.**

## Esta rama NO se fusiona con `main`

`main` usa Capacitor 8. Aquí se bajó a Capacitor 6 y se quitó `frontend/android`: Capacitor 6 se queda en API 34 y Google Play exige una más reciente. Los APK se generan solo desde `main`. Para traer cambios nuevos: `git merge main` en esta rama y revisar `package.json` y `package-lock.json`.

## Límites

- Xcode 15.2 solo instala en iPhone con iOS 17.2 o anterior (o en el simulador).
- Cuenta gratuita: se instala desde Xcode en tu iPhone, la firma vence a los 7 días, máximo 3 apps, sin TestFlight y **sin notificaciones push**.

## En el Mac

Requisitos: macOS 13.5 o 14, Xcode 15.2, Node 20.19+ o 22.12+, CocoaPods (`brew install cocoapods`).

1. Clona la rama en una carpeta nueva (no reutilices la copia que tenía Capacitor 8) y copia a mano `frontend/.env`.
2. Desde `frontend/`: `npm install`
3. `npm run mobile:ios` (compila, copia a `ios/` y ejecuta `pod install`).
4. `npx cap open ios`, o abre `frontend/ios/App/App.xcworkspace`. **No** abras `App.xcodeproj`: sin el workspace faltan los Pods.
5. Xcode > Settings > Accounts: agrega tu Apple ID.
6. Target **App** > Signing & Capabilities: *Automatically manage signing* y tu *Personal Team*. Si `com.coldday.app` no está disponible, cámbialo.
7. Elige el simulador o tu iPhone y pulsa Run. En el iPhone, confía en el certificado en Ajustes > General > VPN y gestión de dispositivos.

Si Xcode arrastra restos de la versión anterior: Product > Clean Build Folder.

## Antes de probar contra producción

- Agrega `capacitor://localhost` a `CORS_ALLOWED_ORIGINS` del backend (sin quitar los valores actuales).
- Si el mapa no carga, revisa las restricciones por referente de la key de Maps.
