import { computed, inject, Injectable, InjectionToken, type Provider } from '@angular/core';
import { Router } from '@angular/router';

import { activeLanguage } from '@davidia/plugin-api';

import { AuthService, type PlatformRole } from '@core/auth/auth.service';

import { assembleNavigation, type NavigationItem } from './items';

interface AdminMenu extends NavigationItem {
  readonly role: PlatformRole;
}

const adminMenus = new InjectionToken<readonly AdminMenu[]>('Core admin menus');

export function provideAdminMenu(item: AdminMenu): Provider {
  return {
    provide: adminMenus,
    multi: true,
    useValue: item,
  };
}

@Injectable({ providedIn: 'root' })
export class Navigation {
  private readonly auth = inject(AuthService);
  private readonly language = inject(activeLanguage);
  private readonly router = inject(Router);
  private readonly menus = assembleNavigation([
    {
      owner: 'core',
      items: inject(adminMenus, { optional: true }) ?? [],
    },
  ]);

  readonly items = computed(() => {
    const role = this.auth.adminRole();
    const language = this.language();
    return this.menus
      .filter((item) => item.role === role)
      .map(({ id, icon, path, queryParams, label }) => ({
        id,
        icon,
        path,
        queryParams,
        label: label(language),
      }));
  });

  home() {
    const first = this.items()[0];
    return first
      ? this.router.createUrlTree([first.path], { queryParams: first.queryParams })
      : this.router.parseUrl('/account');
  }
}
