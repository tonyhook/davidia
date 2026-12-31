import { inject } from '@angular/core';

import type { BusinessPlugin } from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';
import type { Page } from '#core/navigation/items';

import { tenantTranslations } from './translations';

export function consumerPages(plugins: readonly BusinessPlugin[]): Page[] {
  const formsByPlugin = new Map(
    plugins.flatMap(({ descriptor, consumerUsers }) =>
      consumerUsers ? [[descriptor.slug, consumerUsers] as const] : [],
    ),
  );
  if (!formsByPlugin.size) {
    return [];
  }

  const access = {
    audience: 'TENANT_ADMIN',
    plugins: [...formsByPlugin.keys()],
  } as const;
  const pages = [
    {
      path: 'consumer-users',
      kind: 'subject',
      icon: 'badge',
      title: 'consumerUsers',
    },
    {
      path: 'consumer-roles',
      kind: 'role',
      icon: 'verified_user',
      title: 'consumerRoles',
    },
    {
      path: 'consumer-groups',
      kind: 'group',
      icon: 'groups',
      title: 'consumerGroups',
    },
  ] as const;

  return pages.map(({ path, kind, icon, title }) => ({
    path,
    access,
    menu: {
      id: path,
      icon,
      label: (language) => tenantTranslations.messages[language][title],
    },
    ...(kind === 'subject'
      ? {
          resolve: {
            forms: () => formsByPlugin.get(inject(AuthService).access().pluginSlug ?? ''),
          },
          loadComponent: () => import('./consumers').then((m) => m.Consumers),
        }
      : {
          data: { kind },
          loadComponent: () => import('./consumer-access-list').then((m) => m.ConsumerAccessList),
        }),
  }));
}
