import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { inject, type ApplicationConfig, type Provider } from '@angular/core';
import { provideRouter, ROUTES, type Routes } from '@angular/router';

import { activeLanguage, type PluginResource, type PluginResourceMap } from '@davidia/plugin-api';

import { provideRequestErrors } from '#core/http/request-errors';
import { timeoutInterceptor } from '#core/http/timeout.interceptor';
import { LanguageService } from '#core/i18n/language.service';
import { providePluginTranslations } from '#core/i18n/plugin-translations';
import { shellTranslations } from '#core/i18n/shell-translations';
import { admitPlugins, type SelectedPlugin } from '#core/plugins/registry';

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
      provideHttpClient(withInterceptors([timeoutInterceptor])),
      {
        provide: activeLanguage,
        useFactory: () => inject(LanguageService).activeLanguage,
      },
      ...pluginProviders,
      providePluginTranslations('core', shellTranslations),
      provideRequestErrors(),
      // Angular matches routes in registration order. Keep the wildcard last.
      provideRouter([
        {
          path: '',
          pathMatch: 'full',
          children: [],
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

function providePluginRoutes(slug: string, children: Routes): Provider {
  const routes: Routes = [
    {
      path: 'biz/' + slug,
      children,
    },
  ];

  return {
    provide: ROUTES,
    multi: true,
    useValue: routes,
  };
}
