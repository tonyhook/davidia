import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  inject,
  provideAppInitializer,
  type ApplicationConfig,
  type Provider,
} from '@angular/core';
import { provideRouter, Router, ROUTES, type Routes } from '@angular/router';

import { activeLanguage, type PluginResource, type PluginResourceMap } from '@davidia/plugin-api';

import { accountTranslations } from '#core/auth/account-translations';
import { authInterceptor } from '#core/auth/auth.interceptor';
import { AuthService } from '#core/auth/auth.service';
import { provideRequestErrors } from '#core/http/request-errors';
import { timeoutInterceptor } from '#core/http/timeout.interceptor';
import { LanguageService } from '#core/i18n/language.service';
import { providePluginTranslations } from '#core/i18n/plugin-translations';
import { shellTranslations } from '#core/i18n/shell-translations';
import { Navigation } from '#core/navigation/navigation';
import { admitPlugins, type SelectedPlugin } from '#core/plugins/registry';
import { AccountPanel } from '#features/auth/account-panel';

const resourceProviders: {
  [K in keyof PluginResourceMap]: (slug: string, value: PluginResourceMap[K]) => Provider;
} = {
  routes: providePluginRoutes,
  translations: providePluginTranslations,
};

export function adminConfig(plugins: readonly SelectedPlugin[]): ApplicationConfig {
  const pluginProviders = admitPlugins(plugins).flatMap(({ descriptor, resources }) =>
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
      ...pluginProviders,
      providePluginTranslations('core', shellTranslations),
      providePluginTranslations('core', accountTranslations),
      provideRequestErrors(),
      // Angular matches routes in registration order. Keep the wildcard last.
      provideRouter([
        {
          path: '',
          pathMatch: 'full',
          redirectTo: () => inject(Navigation).home(),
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

function requirePlugin(slug: string) {
  return () => inject(AuthService).user()?.pluginSlug === slug || inject(Router).parseUrl('/');
}

function providePluginRoutes(slug: string, children: Routes): Provider {
  const routes: Routes = [
    {
      path: 'biz/' + slug,
      children,
      canMatch: [requirePlugin(slug)],
    },
  ];

  return {
    provide: ROUTES,
    multi: true,
    useValue: routes,
  };
}
