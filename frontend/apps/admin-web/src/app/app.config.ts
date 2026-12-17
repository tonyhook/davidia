import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  inject,
  provideAppInitializer,
  type ApplicationConfig,
  type Provider,
} from '@angular/core';
import { provideRouter, Router, ROUTES, type Routes } from '@angular/router';

import { plugins } from '@davidia/active-plugins';
import { activeLanguage, type PluginResource, type PluginResourceMap } from '@davidia/plugin-api';

import { accountTranslations } from '@core/auth/account-translations';
import { authInterceptor } from '@core/auth/auth.interceptor';
import { AuthService, type PlatformRole } from '@core/auth/auth.service';
import { provideRequestErrors } from '@core/http/request-errors';
import { timeoutInterceptor } from '@core/http/timeout.interceptor';
import { LanguagePreference } from '@core/i18n/language-preference';
import { providePluginTranslations } from '@core/i18n/plugin-translations';
import { shellTranslations } from '@core/i18n/shell-translations';
import { Navigation, provideAdminMenu } from '@core/navigation/navigation';
import { admitPlugins } from '@core/plugins/registry';
import { AccountPanel } from '@features/auth/account-panel/account-panel';
import { BusinessDomains } from '@features/business-domains/business-domains';
import { businessDomainTranslations } from '@features/business-domains/translations';
import { Tenants } from '@features/tenants/tenants';
import { tenantTranslations } from '@features/tenants/translations';

function requireLogin() {
  return !!inject(AuthService).user() || inject(Router).parseUrl('/');
}

function requireAdmin(role: PlatformRole) {
  return () => inject(AuthService).adminRole() === role || inject(Router).parseUrl('/account');
}

function providePluginRoutes(slug: string, children: Routes): Provider {
  const routes: Routes = [
    {
      path: 'biz/' + slug,
      children,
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
    provideAppInitializer(() => inject(AuthService).restore()),
    {
      provide: activeLanguage,
      useFactory: () => inject(LanguagePreference).language,
    },
    ...pluginProviders,
    providePluginTranslations('core', shellTranslations),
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
    provideRequestErrors(),
    // Angular matches routes in registration order. Keep the wildcard last.
    provideRouter([
      {
        path: '',
        pathMatch: 'full',
        redirectTo: () => inject(Navigation).home(),
      },
      {
        path: 'domains',
        component: BusinessDomains,
        canMatch: [requireAdmin('GLOBAL_ADMIN')],
      },
      {
        path: 'tenants',
        component: Tenants,
        canMatch: [requireAdmin('BIZ_ADMIN')],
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
