import { inject, InjectionToken, type Provider } from '@angular/core';
import { Router, ROUTES, type Routes } from '@angular/router';

import { AuthService } from '#core/auth/auth.service';

import {
  canOpen,
  inScope,
  pageMenus,
  type NavigationSource,
  type Page,
  type PageAccess,
} from './items';

export const menus = new InjectionToken<readonly NavigationSource[]>('Page menus');

export function providePages(owner: string, pages: readonly Page[], section?: string): Provider {
  const prefix = owner === 'core' ? '' : 'biz/' + owner;
  const children: Routes = pages.map(({ access, menu: _menu, ...route }) => ({
    ...route,
    canMatch: [requireAccess(access), ...(route.canMatch ?? [])],
  }));
  const routes: Routes = prefix
    ? [
        {
          path: prefix,
          // Redirects and unmatched child paths must also stay in the current plugin.
          canMatch: [requireAccess({ plugins: [owner] })],
          children,
        },
      ]
    : children;
  const source: NavigationSource = {
    owner,
    section,
    items: pageMenus(pages, prefix ? prefix + '/' : ''),
  };
  return [
    {
      provide: ROUTES,
      multi: true,
      useValue: routes,
    },
    {
      provide: menus,
      multi: true,
      useValue: source,
    },
  ];
}

function requireAccess(access: PageAccess) {
  return async () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (access.key && inScope(access, auth.access()) && !(await auth.refreshAccess())) {
      return router.parseUrl('/account');
    }
    return canOpen(access, auth.access()) || router.parseUrl('/account');
  };
}
