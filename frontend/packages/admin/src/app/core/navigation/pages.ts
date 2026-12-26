import { inject, InjectionToken, type Provider } from '@angular/core';
import { Router, ROUTES, type Routes } from '@angular/router';

import { AuthService } from '#core/auth/auth.service';

import { canOpen, type NavigationItem, type NavigationSource, type Page } from './items';

interface AdminMenu extends NavigationItem {
  readonly access: Page['access'];
}

export const menus = new InjectionToken<readonly NavigationSource<AdminMenu>[]>('Page menus');

export function providePages(owner: string, pages: readonly Page[]): Provider {
  const items: AdminMenu[] = [];
  const routes: Routes = pages.map(({ access, menu, ...route }) => {
    if (menu) {
      if (!route.path) {
        throw new Error('A menu requires a page path');
      }
      items.push({
        ...menu,
        access,
        path: '/' + route.path,
      });
    }

    return {
      ...route,
      canMatch: [requireAccess(access), ...(route.canMatch ?? [])],
    };
  });

  return [
    {
      provide: ROUTES,
      multi: true,
      useValue: routes,
    },
    {
      provide: menus,
      multi: true,
      useValue: {
        owner,
        items,
      },
    },
  ];
}

function requireAccess(access: Page['access']) {
  return () =>
    canOpen(access, inject(AuthService).adminRole()) || inject(Router).parseUrl('/account');
}
