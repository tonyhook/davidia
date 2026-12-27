import { computed, inject, Injectable } from '@angular/core';
import { Router } from '@angular/router';

import { activeLanguage } from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';

import { assembleNavigation, canOpen } from './items';
import { menus } from './pages';

@Injectable({ providedIn: 'root' })
export class Navigation {
  private readonly auth = inject(AuthService);
  private readonly language = inject(activeLanguage);
  private readonly router = inject(Router);
  private readonly entries = assembleNavigation(inject(menus, { optional: true }) ?? []);

  readonly items = computed(() => {
    const role = this.auth.adminRole();
    const language = this.language();

    return this.entries
      .filter((item) => canOpen(item.access, role))
      .map(({ id, icon, path, queryParams, label }) => ({
        id,
        icon,
        path,
        queryParams,
        label: label(language),
      }));
  });

  home() {
    if (this.auth.businessAccount() && !this.auth.workspace() && !this.auth.canOperateBusiness()) {
      return this.router.parseUrl('/workspaces');
    }

    const first = this.items()[0];
    return first
      ? this.router.createUrlTree([first.path], { queryParams: first.queryParams })
      : this.router.parseUrl(this.auth.businessAccount() ? '/workspaces' : '/account');
  }
}
