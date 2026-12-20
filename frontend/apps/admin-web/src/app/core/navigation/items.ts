import type { Language, PluginMenu } from '@davidia/plugin-api';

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

export function workspaceNavigation(
  sources: readonly NavigationSource<PluginMenu>[],
  permissions: readonly string[],
) {
  const allowed = new Set(permissions);
  const owners = new Set(permissions.map((key) => key.split(':')[0]));
  const visible: NavigationSource<PluginMenu>[] = [];
  for (const owner of owners) {
    for (const source of sources) {
      if (source.owner !== owner) {
        continue;
      }
      const items = source.items
        .filter((item) => allowed.has(owner + ':' + item.permission))
        .map((item) => ({
          ...item,
          path: '/biz/' + owner + '/' + item.path,
        }));
      visible.push({
        owner,
        items,
      });
    }
  }
  return assembleNavigation(visible);
}
