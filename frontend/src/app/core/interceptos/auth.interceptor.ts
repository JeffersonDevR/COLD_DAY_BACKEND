import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { API_ORIGIN } from '../service/api.config';
import { TokenStorageService } from '../service/token-storage.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const tokenStorage = inject(TokenStorageService);
  const token = tokenStorage.getRawToken();

  // El JWT solo viaja a nuestra API: un host de terceros (api.*) tambien contiene '/api'.
  const propia = `${inject(API_ORIGIN)}/api/`;
  if (token && req.url.startsWith(propia)) {
    const authReq = req.clone({
      setHeaders: {
        Authorization: `Bearer ${token}`
      }
    });
    return next(authReq);
  }

  return next(req);
};
