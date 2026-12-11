import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import Keycloak from 'keycloak-js';

import { authInterceptor } from './auth.interceptor';

describe('authInterceptor', () => {
  const keycloak = { token: 'abc', updateToken: vi.fn(), login: vi.fn() };

  beforeEach(() => {
    vi.resetAllMocks();
    TestBed.configureTestingModule({
      providers: [
        { provide: Keycloak, useValue: keycloak },
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
  });

  const get = (url: string) => TestBed.inject(HttpClient).get(url).subscribe();

  it('adds the token to API calls only', async () => {
    keycloak.updateToken.mockResolvedValue(true);
    const backend = TestBed.inject(HttpTestingController);

    get('/api/accounts');
    get('https://example.test/x');
    await Promise.resolve();

    expect(backend.expectOne('/api/accounts').request.headers.get('Authorization')).toBe(
      'Bearer abc',
    );
    expect(backend.expectOne('https://example.test/x').request.headers.has('Authorization')).toBe(
      false,
    );
  });

  it('sends the user to login when the session cannot be refreshed', async () => {
    keycloak.updateToken.mockRejectedValue(new Error('expired'));

    get('/api/accounts');
    await new Promise((resolve) => setTimeout(resolve));

    expect(keycloak.login).toHaveBeenCalled();
    TestBed.inject(HttpTestingController).expectNone('/api/accounts');
  });
});
