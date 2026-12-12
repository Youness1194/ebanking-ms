import { Injectable, computed, inject, signal } from '@angular/core';
import Keycloak from 'keycloak-js';

import { AppUser } from '../models/auth.model';

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private readonly keycloak = inject(Keycloak);

  currentUser = signal<AppUser | null>(this.readUser());

  isAuthenticated = computed(() => this.currentUser() !== null);

  logout(): void {
    this.keycloak.logout({ redirectUri: window.location.origin });
  }

  isLoggedIn(): boolean {
    return this.isAuthenticated();
  }

  isAdmin(): boolean {
    return this.currentUser()?.roles.includes('ADMIN') ?? false;
  }

  isAdvisor(): boolean {
    return this.currentUser()?.roles.includes('ADVISOR') ?? false;
  }

  isCustomer(): boolean {
    return this.currentUser()?.roles.includes('CUSTOMER') ?? false;
  }

  getDefaultRoute(): string {
    if (this.isAdmin()) return '/customers';
    if (this.isAdvisor()) return '/advisor/credits';
    return '/accounts';
  }

  private readUser(): AppUser | null {
    const token = this.keycloak.tokenParsed;

    if (!token) return null;

    const appRoles = ['ADMIN', 'CUSTOMER', 'ADVISOR'];

    return {
      username: token['preferred_username'],
      roles: ((token['roles'] as string[]) ?? []).filter((role) => appRoles.includes(role)),
      customerId: token['customerId'] ?? null,
    };
  }
}
