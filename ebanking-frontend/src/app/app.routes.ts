import { Routes } from '@angular/router';

import { adminGuard, homeGuard } from './guards/auth.guard';

export const routes: Routes = [
  {
    path: 'customers',
    canActivate: [adminGuard],
    loadComponent: () => import('./components/customers/customers').then((m) => m.Customers),
  },
  {
    path: 'customers/new',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./components/customer-form/customer-form').then((m) => m.CustomerForm),
  },
  {
    path: 'customers/edit/:id',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./components/customer-form/customer-form').then((m) => m.CustomerForm),
  },
  {
    path: 'accounts',
    loadComponent: () => import('./components/accounts/accounts').then((m) => m.Accounts),
  },
  {
    path: 'chat',
    loadComponent: () => import('./components/chat/chat').then((m) => m.Chat),
  },
  {
    path: '',
    pathMatch: 'full',
    canActivate: [homeGuard],
    children: [],
  },
  {
    path: '**',
    redirectTo: '',
  },
];
