import { computed, inject, Injectable, InjectionToken, type Provider } from '@angular/core';
import { Router } from '@angular/router';

import { activeLanguage, type PluginMenu } from '@davidia/plugin-api';

import { AuthService, type PlatformRole } from '@core/auth/auth.service';
import { directoryTranslations } from '@core/i18n/directory-translations';
import { shellTranslations } from '@core/i18n/shell-translations';
import { appTranslations } from '@features/applications/translations';

import {
  assembleNavigation,
  workspaceNavigation,
  type NavigationItem,
  type NavigationSource,
} from './items';
import { TenantWorkspace } from './tenant-workspace';

interface AdminMenu extends NavigationItem {
  readonly role: PlatformRole;
}

const pluginMenus = new InjectionToken<readonly NavigationSource<PluginMenu>[]>('Plugin menus');

export function providePluginMenu(owner: string, items: readonly PluginMenu[]): Provider {
  return {
    provide: pluginMenus,
    multi: true,
    useValue: {
      owner,
      items,
    },
  };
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
  private readonly workspace = inject(TenantWorkspace);
  private readonly sources = inject(pluginMenus, { optional: true }) ?? [];
  private readonly business = computed(() =>
    workspaceNavigation(this.sources, this.workspace.active()?.permissions ?? []),
  );
  private readonly menus = assembleNavigation([
    {
      owner: 'core',
      items: inject(adminMenus, { optional: true }) ?? [],
    },
  ]);

  readonly items = computed(() => {
    const role = this.auth.adminRole();
    const language = this.language();
    const items: NavigationItem[] = [...this.menus.filter((item) => item.role === role)];
    const labels = directoryTranslations.messages;
    if (role) {
      items.push({
        id: 'core:accounts',
        path: '/accounts',
        icon: 'manage_accounts',
        label: (lang) => labels[lang].accounts,
      });
    }
    if (role === 'BIZ_ADMIN') {
      items.push({
        id: 'core:packages',
        path: '/packages',
        icon: 'inventory_2',
        label: (lang) => labels[lang].packages,
      });
    }
    if (this.workspace.administrator()) {
      items.push({
        id: 'core:apps',
        icon: 'apps',
        path: '/apps',
        label: (lang) => appTranslations.messages[lang].apps,
      });
      items.push({
        id: 'core:members',
        path: '/members',
        icon: 'group',
        label: (lang) => labels[lang].members,
      });
      items.push({
        id: 'core:roles',
        path: '/roles',
        icon: 'badge',
        label: (lang) => labels[lang].roles,
      });
    }
    const firstBusiness = items.length;
    items.push(...this.business());
    if (this.workspace.active() && !this.workspace.administrator() && !this.business().length) {
      items.push({
        id: 'core:workspace',
        icon: 'workspaces',
        path: '/workspace',
        label: (lang) => shellTranslations.messages[lang]['shell.workspace'],
      });
    }
    return items.map(({ id, icon, path, queryParams, label }, index) => ({
      separated: index > 0 && index === firstBusiness && this.business().length > 0,
      id,
      icon,
      path,
      queryParams,
      label: label(language),
    }));
  });

  matchWorkspace() {
    if (!this.workspace.active()) {
      return this.router.parseUrl('/account');
    }

    if (this.workspace.administrator()) {
      return this.router.parseUrl('/apps');
    }
    const first = this.business()[0];
    return first
      ? this.router.createUrlTree([first.path], { queryParams: first.queryParams })
      : true;
  }

  home() {
    const first = this.items()[0];
    return first
      ? this.router.createUrlTree([first.path], { queryParams: first.queryParams })
      : this.router.parseUrl(this.workspace.active() ? '/workspace' : '/account');
  }
}
