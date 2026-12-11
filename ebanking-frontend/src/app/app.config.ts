import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter } from '@angular/router';

import { routes } from './app.routes';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { authInterceptor } from './interceptors/auth.interceptor';
import Keycloak from 'keycloak-js';

const keycloak = new Keycloak({
  url: 'http://localhost:8180',
  realm: 'ebanking',
  clientId: 'ebanking-angular',
});

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    { provide: Keycloak, useValue: keycloak },
    provideAppInitializer(() =>
      inject(Keycloak).init({
        onLoad: 'login-required',
        pkceMethod: 'S256',
        checkLoginIframe: false,
      }),
    ),
    provideRouter(routes),
    provideHttpClient(withInterceptors([authInterceptor])),
  ],
};
