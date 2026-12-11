import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import Keycloak from 'keycloak-js';
import { EMPTY, catchError, from, switchMap } from 'rxjs';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const keycloak = inject(Keycloak);

  const isApiRequest =
    req.url.startsWith('/api/') || req.url.startsWith('http://localhost:8888/api/');

  if (!isApiRequest) return next(req);

  return from(keycloak.updateToken(30)).pipe(
    catchError(() => {
      keycloak.login();
      return EMPTY;
    }),
    switchMap(() => next(req.clone({ setHeaders: { Authorization: `Bearer ${keycloak.token}` } }))),
  );
};
