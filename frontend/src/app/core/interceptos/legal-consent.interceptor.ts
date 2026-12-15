import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { ApiError } from '../models/common.models';
import { LegalConsentGateService } from '../service/legal-consent-gate.service';

const HTTP_PRECONDITION_REQUIRED = 428;

function esConsentimientoRequerido(err: unknown): boolean {
  if (!(err instanceof HttpErrorResponse)) return false;
  if (err.status === HTTP_PRECONDITION_REQUIRED) return true;
  const body = err.error as ApiError | ApiError[] | null | undefined;
  const apiError = Array.isArray(body) ? body[0] : body;
  return Boolean(apiError?.fieldErrors?.includes('CONSENTIMIENTO_REQUERIDO'));
}

export const legalConsentInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.url.includes('/legal/')) {
    return next(req);
  }
  const gate = inject(LegalConsentGateService);

  return next(req).pipe(
    catchError((err) => {
      if (!esConsentimientoRequerido(err)) {
        return throwError(() => err);
      }
      return gate.solicitarAceptacion().pipe(
        switchMap((aceptado) => (aceptado ? next(req) : throwError(() => err))),
      );
    }),
  );
};
