import { HttpErrorResponse, HttpInterceptorFn, HttpStatusCode } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { ApiError } from '../models/common.models';
import { AuthService } from '../service/auth.service';
import { TokenStorageService } from '../service/token-storage.service';
import { ToastService } from '../alertas/toast.service';

import { ApiHttpError } from '../alertas/api-http.error';

export { ApiHttpError } from '../alertas/api-http.error';

/**
 * Convierte la respuesta de error del backend (ApiError.java) en un Error con
 * mensaje legible.
 *
 * El backend devuelve `{status, message, fieldErrors}`; los handlers de seguridad
 * y el de Maps devuelven un ARRAY con un único ApiError.
 */
const MENSAJES_POR_STATUS: Record<number, string> = {
  [HttpStatusCode.Unauthorized]: 'Sesión inválida o expirada. Inicia sesión de nuevo.',
  [HttpStatusCode.Forbidden]: 'No tienes permisos para realizar esta acción.',
  0: 'No se pudo conectar con el servidor. Verifica que el backend esté en ejecución.',
};

/** Copy neutra: status sin cuerpo legible y sin causa conocida. Sin detalles de URL ni de red. */
const MENSAJE_SIN_DETALLE = 'Ocurrió un error inesperado. Inténtalo de nuevo.';

function mensajeFallback(err: HttpErrorResponse): string {
  // PENDIENTE corregido: acá se filtraba `err.message` crudo ("Http failure
  // response for http://...") al usuario. El status sin body tampoco expone
  // detalles: copy neutra status-agnóstica.
  return MENSAJES_POR_STATUS[err.status] || MENSAJE_SIN_DETALLE;
}

function normalizarError(err: unknown): ApiHttpError | Error {
  if (!(err instanceof HttpErrorResponse)) {
    return err instanceof Error ? err : new Error('Ocurrió un error inesperado');
  }

  const body = err.error as ApiError | ApiError[] | string | null | undefined;
  const apiError = Array.isArray(body) ? body[0] : body;

  if (apiError && typeof apiError === 'object' && 'message' in apiError && apiError.message) {
    const fieldErrors = apiError.fieldErrors ?? [];
    const detalle = fieldErrors.length ? ` (${fieldErrors.join('; ')})` : '';
    return new ApiHttpError(`${apiError.message}${detalle}`, err.status, fieldErrors);
  }

  if (typeof body === 'string' && body.trim()) {
    return new ApiHttpError(body.trim(), err.status);
  }

  return new ApiHttpError(mensajeFallback(err), err.status);
}

/** Endpoints de autenticación: un 401 aquí significa credenciales inválidas, no sesión expirada. */
const AUTH_ENDPOINTS = /\/usuarios\/(login|refresh|recuperar-contrasena|reset-contrasena)/;

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const toast = inject(ToastService);
  const tokenStorage = inject(TokenStorageService);

  return next(req).pipe(
    catchError((err) => {
      // 401 con refresh token disponible: se renueva la sesión y se reintenta UNA vez.
      if (
        err instanceof HttpErrorResponse &&
        err.status === HttpStatusCode.Unauthorized &&
        !AUTH_ENDPOINTS.test(req.url) &&
        tokenStorage.getRefreshToken() &&
        auth.isAuthenticated()
      ) {
        return auth.renovarSesion().pipe(
          switchMap((ok) => {
            const nuevo = tokenStorage.getRawToken();
            if (!ok || !nuevo) return throwError(() => err);
            return next(req.clone({ setHeaders: { Authorization: `Bearer ${nuevo}` } }));
          }),
          catchError((e) => manejarError(e)),
        );
      }
      return manejarError(err);
    }),
  );

  function manejarError(err: unknown) {
      const normalizado = normalizarError(err);

      // Sesión inválida/expirada: se limpia la sesión y se vuelve al login para
      // no seguir disparando peticiones que el backend rechaza con 401. Este
      // aviso es el ÚNICO del fallo: el error sale marcado para que la página
      // que lo reciba no lo vuelva a notificar.
      if (
        normalizado instanceof ApiHttpError &&
        normalizado.status === HttpStatusCode.Unauthorized &&
        !AUTH_ENDPOINTS.test(req.url) &&
        auth.isAuthenticated()
      ) {
        toast.warning('Sesión expirada', 'Inicia sesión de nuevo para continuar.');
        normalizado.sesionNotificada = true;
        auth.logout();
      }

      return throwError(() => normalizado);
  }
};
