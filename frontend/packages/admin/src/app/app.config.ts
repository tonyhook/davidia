import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  computed,
  inject,
  provideAppInitializer,
  type ApplicationConfig,
  type Provider,
} from '@angular/core';
import { provideRouter, Router } from '@angular/router';

import {
  activeLanguage,
  activeTenantId,
  type PluginResource,
  type PluginResourceMap,
} from '@davidia/plugin-api';

import { accountTranslations } from '#core/auth/account-translations';
import { authInterceptor } from '#core/auth/auth.interceptor';
import { AuthService } from '#core/auth/auth.service';
import { provideDialogs } from '#core/dialogs/dialogs';
import { provideRequestErrors } from '#core/http/request-errors';
import { timeoutInterceptor } from '#core/http/timeout.interceptor';
import { LanguageService } from '#core/i18n/language.service';
import { providePagination } from '#core/i18n/paginator';
import { providePluginTranslations } from '#core/i18n/plugin-translations';
import { shellTranslations } from '#core/i18n/shell-translations';
import { pluginPages, type Page } from '#core/navigation/items';
import { Navigation } from '#core/navigation/navigation';
import { providePages } from '#core/navigation/pages';
import { admitPlugins, type SelectedPlugin } from '#core/plugins/registry';
import { AccountPanel } from '#features/auth/account-panel';
import { BusinessDomains } from '#features/business-domains/business-domains';
import { businessDomainTranslations } from '#features/business-domains/translations';
import { ClientDeployments } from '#features/clients/client-deployments';
import { ClientEntries } from '#features/clients/client-entries';
import { clientTranslations } from '#features/clients/translations';
import { AccessList } from '#features/tenants/access-list';
import { BusinessAccounts } from '#features/tenants/business-accounts';
import { consumerPages } from '#features/tenants/consumer-pages';
import { Members } from '#features/tenants/members';
import { Packages } from '#features/tenants/packages';
import { TenantPermissions } from '#features/tenants/tenant-permissions';
import { Tenants } from '#features/tenants/tenants';
import { tenantTranslations } from '#features/tenants/translations';

const accessAudience = ['BIZ_ADMIN', 'TENANT_ADMIN'] as const;

const adminPages: Page[] = [
  {
    path: 'domains',
    access: { audience: 'GLOBAL_ADMIN' },
    menu: {
      id: 'domains',
      icon: 'domain',
      label: (language) => businessDomainTranslations.messages[language].domains,
    },
    component: BusinessDomains,
  },
  {
    path: 'tenants',
    access: { audience: 'BIZ_ADMIN' },
    menu: {
      id: 'tenants',
      icon: 'storefront',
      label: (language) => tenantTranslations.messages[language].tenants,
    },
    component: Tenants,
  },
  {
    path: 'accounts',
    access: { audience: 'BIZ_ADMIN' },
    menu: {
      id: 'accounts',
      icon: 'manage_accounts',
      label: (language) => tenantTranslations.messages[language].accounts,
    },
    component: BusinessAccounts,
  },
  {
    path: 'packages',
    access: { audience: 'BIZ_ADMIN' },
    menu: {
      id: 'packages',
      icon: 'inventory_2',
      label: (language) => tenantTranslations.messages[language].packages,
    },
    component: Packages,
  },
  {
    path: 'client-entries',
    access: { audience: 'BIZ_ADMIN' },
    menu: {
      id: 'client-entries',
      icon: 'dns',
      label: (language) => clientTranslations.messages[language].entries,
    },
    component: ClientEntries,
  },
  {
    path: 'client-deployments',
    access: { audience: 'BIZ_ADMIN' },
    menu: {
      id: 'client-deployments',
      icon: 'devices',
      label: (language) => clientTranslations.messages[language].deployments,
    },
    component: ClientDeployments,
  },
  {
    path: 'members',
    access: { audience: 'TENANT_ADMIN' },
    menu: {
      id: 'members',
      icon: 'group',
      label: (language) => tenantTranslations.messages[language].members,
    },
    component: Members,
  },
  {
    path: 'invitations',
    access: { audience: 'TENANT_MEMBER' },
    menu: {
      id: 'invitations',
      icon: 'group_add',
      label: (language) => tenantTranslations.messages[language].invitations,
    },
    loadComponent: () => import('#features/tenants/invitations').then((m) => m.Invitations),
  },
  {
    path: 'permissions',
    access: { audience: 'TENANT_ADMIN' },
    menu: {
      id: 'permissions',
      icon: 'verified_user',
      label: (language) => tenantTranslations.messages[language].availablePermissions,
    },
    component: TenantPermissions,
  },
  {
    path: 'roles',
    access: { audience: accessAudience },
    menu: {
      id: 'roles',
      icon: 'badge',
      label: (language) => tenantTranslations.messages[language].roles,
    },
    component: AccessList,
    data: { kind: 'roles' },
  },
  {
    path: 'groups',
    access: { audience: accessAudience },
    menu: {
      id: 'groups',
      icon: 'groups',
      label: (language) => tenantTranslations.messages[language].groups,
    },
    component: AccessList,
    data: { kind: 'groups' },
  },
];

const resourceProviders: {
  [K in keyof PluginResourceMap]: (slug: string, value: PluginResourceMap[K]) => Provider;
} = {
  routes: (slug, routes) => providePages(slug, pluginPages(slug, routes)),
  translations: providePluginTranslations,
};

export function adminConfig(plugins: readonly SelectedPlugin[]): ApplicationConfig {
  const admitted = admitPlugins(plugins);
  const pluginProviders = admitted.flatMap(({ descriptor, resources }) =>
    resources.map((resource) => registerResource(descriptor.slug, resource)),
  );

  return {
    providers: [
      provideHttpClient(withInterceptors([timeoutInterceptor, authInterceptor])),
      provideAppInitializer(() => inject(AuthService).restore()),
      {
        provide: activeLanguage,
        useFactory: () => inject(LanguageService).activeLanguage,
      },
      {
        provide: activeTenantId,
        useFactory: () => {
          const auth = inject(AuthService);
          return computed(() => auth.workspace()?.id);
        },
      },
      providePluginTranslations('core', shellTranslations),
      providePluginTranslations('core', accountTranslations),
      providePluginTranslations('core', businessDomainTranslations),
      providePluginTranslations('core', clientTranslations),
      providePluginTranslations('core', tenantTranslations),
      providePages('core', adminPages),
      providePages('core', consumerPages(admitted), 'business-users'),
      ...pluginProviders,
      provideDialogs(),
      providePagination(),
      provideRequestErrors(),
      // Angular matches routes in registration order. Keep the wildcard last.
      provideRouter([
        {
          path: '',
          pathMatch: 'full',
          redirectTo: () => inject(Navigation).home(),
        },
        {
          path: 'workspaces',
          canMatch: [
            () => inject(AuthService).businessAccount() || inject(Router).parseUrl('/account'),
          ],
          loadComponent: () => import('#features/tenants/workspaces').then((m) => m.Workspaces),
        },
        {
          path: 'join',
          loadComponent: () => import('#features/tenants/join-tenant').then((m) => m.JoinTenant),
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
          redirectTo: () => inject(Navigation).home(),
        },
      ]),
    ],
  };
}

function registerResource<K extends keyof PluginResourceMap>(
  slug: string,
  resource: PluginResource<K>,
) {
  if (!Object.hasOwn(resourceProviders, resource.type)) {
    throw new Error(`Unsupported resource for ${slug}: ${resource.type}`);
  }

  return resourceProviders[resource.type](slug, resource.value);
}
