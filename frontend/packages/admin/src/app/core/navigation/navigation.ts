import { computed, inject, Injectable } from '@angular/core';
import { Router } from '@angular/router';

import { activeLanguage } from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';

import { assembleNavigation, canOpen, renderNavigation } from './items';
import { menus } from './pages';

@Injectable({ providedIn: 'root' })
export class Navigation {
  private readonly auth = inject(AuthService);
  private readonly language = inject(activeLanguage);
  private readonly router = inject(Router);
  private readonly entries = assembleNavigation(inject(menus));

  readonly items = computed(() => {
    const context = this.auth.access();
    const visible = this.entries.filter((item) => canOpen(item.access, context));
    return renderNavigation(visible, this.language());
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
