import type { Route } from '@angular/router';

import type { Language } from '@davidia/plugin-api';

import type { AdminRole } from '#core/auth/auth.service';

export interface Page extends Route {
  access: { audience: AdminRole | readonly AdminRole[] };
  menu?: Omit<NavigationItem, 'path'>;
}

export function canOpen(access: Page['access'], role: AdminRole | null) {
  const { audience } = access;
  return typeof audience === 'string'
    ? audience === role
    : role !== null && audience.includes(role);
}

export interface NavigationItem {
  readonly id: string;
  readonly icon: string;
  readonly label: (language: Language) => string;
  readonly path: string;
  readonly queryParams?: Readonly<Record<string, string>>;
}

export interface NavigationSource<T extends NavigationItem> {
  readonly owner: string;
  readonly items: readonly T[];
}

export function assembleNavigation<T extends NavigationItem>(
  sources: readonly NavigationSource<T>[],
) {
  const ids = new Set<string>();
  return sources.flatMap(({ owner, items }) =>
    items.map((item) => {
      if (!item.id.trim() || item.id.includes(':')) {
        throw new Error(`Invalid local menu ID: ${item.id}`);
      }

      const id = owner + ':' + item.id;
      if (ids.has(id)) {
        throw new Error(`Duplicate menu ID: ${id}`);
      }
      ids.add(id);

      return {
        ...item,
        id,
      };
    }),
  );
}
