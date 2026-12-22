import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  inject,
  provideAppInitializer,
  type ApplicationConfig,
  type Provider,
} from '@angular/core';
import { provideRouter, Router, ROUTES, type Routes } from '@angular/router';

import { plugins } from '@davidia/active-plugins';
import {
  activeLanguage,
  activeWorkspace,
  pluginApi,
  type PluginResource,
  type PluginResourceMap,
} from '@davidia/plugin-api';
import { createPluginApi } from '@davidia/plugin-api/api';

import { accountTranslations } from '@core/auth/account-translations';
import { authInterceptor } from '@core/auth/auth.interceptor';
import { AuthService, type PlatformRole } from '@core/auth/auth.service';
import { provideRequestErrors } from '@core/http/request-errors';
import { timeoutInterceptor } from '@core/http/timeout.interceptor';
import { directoryTranslations } from '@core/i18n/directory-translations';
import { LanguagePreference } from '@core/i18n/language-preference';
import { providePluginTranslations } from '@core/i18n/plugin-translations';
import { shellTranslations } from '@core/i18n/shell-translations';
import { Navigation, provideAdminMenu, providePluginMenu } from '@core/navigation/navigation';
import { TenantWorkspace } from '@core/navigation/tenant-workspace';
import { admitPlugins } from '@core/plugins/registry';
import { Accounts } from '@features/accounts/accounts';
import { Join } from '@features/accounts/join';
import { Applications } from '@features/applications/applications';
import { appTranslations } from '@features/applications/translations';
import { AccountPanel } from '@features/auth/account-panel/account-panel';
import { BusinessDomains } from '@features/business-domains/business-domains';
import { businessDomainTranslations } from '@features/business-domains/translations';
import { Clients } from '@features/clients/clients';
import { clientTranslations } from '@features/clients/translations';
import { EmptyWorkspace } from '@features/empty-workspace';
import { Grants } from '@features/grants/grants';
import { Tenants } from '@features/tenants/tenants';
import { tenantTranslations } from '@features/tenants/translations';

function requireTenantAdmin() {
  return inject(TenantWorkspace).administrator() || inject(Router).parseUrl('/workspace');
}

function requireLogin() {
  return !!inject(AuthService).user() || inject(Router).parseUrl('/');
}

function requireAdmin(role: PlatformRole) {
  return () => inject(AuthService).adminRole() === role || inject(Router).parseUrl('/account');
}

function providePluginRoutes(slug: string, pages: PluginResourceMap['routes']): Provider {
  const routes: Routes = [
    {
      path: 'biz/' + slug,
      providers: [
        {
          provide: pluginApi,
          useFactory: () =>
            createPluginApi({
              slug,
              tenantId: inject(TenantWorkspace).active()?.tenantId,
            }),
        },
      ],
      children: pages.map(({ permission, ...page }) => ({
        ...page,
        canMatch: [
          () =>
            inject(TenantWorkspace)
              .active()
              ?.permissions.includes(slug + ':' + permission) ||
            inject(Router).parseUrl('/workspace'),
          ...(page.canMatch ?? []),
        ],
      })),
      canMatch: [requireLogin],
    },
  ];
  return {
    provide: ROUTES,
    multi: true,
    useValue: routes,
  };
}

const resourceProviders: {
  [K in keyof PluginResourceMap]: (slug: string, value: PluginResourceMap[K]) => Provider;
} = {
  routes: providePluginRoutes,
  menu: providePluginMenu,
  translations: providePluginTranslations,
};

function registerResource<K extends keyof PluginResourceMap>(
  slug: string,
  resource: PluginResource<K>,
) {
  if (!Object.hasOwn(resourceProviders, resource.type)) {
    throw new Error(`Unsupported resource for ${slug}: ${resource.type}`);
  }
  return resourceProviders[resource.type](slug, resource.value);
}

const pluginProviders = admitPlugins(plugins).flatMap(({ descriptor, resources }) =>
  resources.map((resource) => registerResource(descriptor.slug, resource)),
);

export const appConfig: ApplicationConfig = {
  providers: [
    provideHttpClient(withInterceptors([timeoutInterceptor, authInterceptor])),
    provideAppInitializer(async () => {
      const workspace = inject(TenantWorkspace);
      await inject(AuthService).restore();
      await workspace.open();
    }),
    {
      provide: activeWorkspace,
      useFactory: () => {
        const workspace = inject(TenantWorkspace).active();
        if (!workspace) {
          throw new Error('No active tenant');
        }
        return workspace;
      },
    },
    {
      provide: activeLanguage,
      useFactory: () => inject(LanguagePreference).language,
    },
    ...pluginProviders,
    providePluginTranslations('core', shellTranslations),
    providePluginTranslations('core', directoryTranslations),
    providePluginTranslations('core', accountTranslations),
    providePluginTranslations('core', businessDomainTranslations),
    provideAdminMenu({
      id: 'domains',
      role: 'GLOBAL_ADMIN',
      path: '/domains',
      icon: 'domain',
      label: (language) => businessDomainTranslations.messages[language].domains,
    }),
    providePluginTranslations('core', tenantTranslations),
    provideAdminMenu({
      id: 'tenants',
      role: 'BIZ_ADMIN',
      path: '/tenants',
      icon: 'storefront',
      label: (language) => tenantTranslations.messages[language].tenants,
    }),
    providePluginTranslations('core', appTranslations),
    providePluginTranslations('core', clientTranslations),
    provideRequestErrors(),
    // Angular matches routes in registration order. Keep the wildcard last.
    provideRouter([
      {
        path: '',
        pathMatch: 'full',
        redirectTo: () => inject(Navigation).home(),
      },
      {
        path: 'workspace',
        pathMatch: 'full',
        component: EmptyWorkspace,
        canMatch: [requireLogin, () => inject(Navigation).matchWorkspace()],
      },
      {
        path: 'domains',
        component: BusinessDomains,
        canMatch: [requireAdmin('GLOBAL_ADMIN')],
      },
      {
        path: 'apps/:appId/clients',
        component: Clients,
        canMatch: [requireTenantAdmin],
      },
      {
        path: 'apps',
        component: Applications,
        canMatch: [requireTenantAdmin],
      },
      {
        path: 'tenants',
        component: Tenants,
        canMatch: [requireAdmin('BIZ_ADMIN')],
      },
      {
        path: 'join',
        component: Join,
      },
      {
        path: 'packages',
        component: Grants,
        canMatch: [requireAdmin('BIZ_ADMIN')],
      },
      {
        path: 'roles',
        component: Grants,
        data: { roles: true },
        canMatch: [requireTenantAdmin],
      },
      {
        path: 'accounts',
        component: Accounts,
        canMatch: [() => !!inject(AuthService).adminRole() || inject(Router).parseUrl('/account')],
      },
      {
        path: 'members',
        component: Accounts,
        data: { members: true },
        canMatch: [requireTenantAdmin],
      },
      {
        path: 'account',
        component: AccountPanel,
      },
      {
        path: 'preferences',
        pathMatch: 'full',
        redirectTo: 'account',
      },
      {
        path: '**',
        redirectTo: '',
      },
    ]),
  ],
};
