import type { Route } from '@angular/router';

import type { Audience, Language, PluginRoute } from '@davidia/plugin-api';

import type { AccessContext } from '#core/auth/auth.service';

export interface PageAccess {
  readonly audience?: Audience;
  readonly plugin?: string;
  readonly key?: string;
}

export interface Page extends Route {
  access: PageAccess;
  menu?: Menu;
}

type Menu = NonNullable<PluginRoute['menu']> & {
  readonly queryParams?: Readonly<Record<string, string>>;
};

export interface NavigationItem extends Menu {
  readonly access: PageAccess;
  readonly path: string;
}

export interface NavigationSource {
  readonly owner: string;
  readonly items: readonly NavigationItem[];
}

export function canOpen(access: PageAccess, context: AccessContext) {
  return (
    inScope(access, context) && (access.key === undefined || context.permissions.has(access.key))
  );
}

export function inScope(access: PageAccess, context: AccessContext) {
  if (access.plugin && context.pluginSlug !== access.plugin) {
    return false;
  }

  if (access.audience === undefined) {
    return true;
  }

  const roles = typeof access.audience === 'string' ? [access.audience] : access.audience;
  return roles.some((role) => context.audience.includes(role));
}

export function assembleNavigation(sources: readonly NavigationSource[]) {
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
        owner,
        id,
      };
    }),
  );
}

export function renderNavigation(items: ReturnType<typeof assembleNavigation>, language: Language) {
  return items.map(({ id, icon, path, queryParams, label, owner }, index) => ({
    dividerBefore: index > 0 && owner !== items[index - 1].owner,
    id,
    icon,
    path,
    queryParams,
    label: label(language),
  }));
}

export function pluginPages(slug: string, routes: PluginRoute[]): Page[] {
  return routes.map(({ permission, audience, menu, ...route }) => {
    if (
      permission !== undefined &&
      (typeof permission !== 'string' || !/^[a-z][a-z0-9-]*:[a-z][a-z0-9-]*$/.test(permission))
    ) {
      throw new Error(`Invalid permission for ${slug}: ${permission}`);
    }
    if (
      menu &&
      (!route.path || route.path.split('/').some((segment) => !/^[a-zA-Z0-9_-]+$/.test(segment)))
    ) {
      throw new Error(`Invalid menu path for ${slug}: ${route.path}`);
    }
    return {
      ...route,
      menu,
      access: {
        plugin: slug,
        audience,
        key: permission === undefined ? undefined : slug + ':' + permission,
      },
    };
  });
}

export function pageMenus(pages: readonly Page[], prefix = ''): NavigationItem[] {
  const items: NavigationItem[] = [];
  for (const { menu, access, path } of pages) {
    if (menu) {
      if (!path) {
        throw new Error('A menu requires a page path');
      }
      items.push({
        ...menu,
        access,
        path: '/' + prefix + path,
      });
    }
  }
  return items;
}
