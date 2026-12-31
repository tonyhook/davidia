import type { Language } from '@davidia/plugin-api';

export const packagesPath = '/api/packages';

export interface Plan {
  id: number;
  name: string;
  permissions: string[];
  tenantIds: number[];
  version: number;
}

export type PermissionCatalog = Record<
  string,
  { scope: 'BUSINESS' | 'TENANT' | 'CONSUMER'; en: string; zh: string }
>;

export function permissionLabels(catalog: PermissionCatalog, language: Language) {
  return Object.entries(catalog).map(([key, names]) => ({
    key,
    name: language === 'zh-CN' ? names.zh : names.en,
  }));
}

export function packageEdit(
  name: string,
  permissions: string[],
  tenantIds: number[],
  item: Plan | 'new',
) {
  return {
    name: name.trim(),
    permissions,
    tenantIds,
    ...(item === 'new' ? {} : { version: item.version }),
  };
}

export type AccessKind = 'roles' | 'groups';
export type ItemId = string | number;

export interface AccessEntry<T extends ItemId = ItemId> {
  id: number;
  name: string;
  version: number;
  items: T[];
}

export interface Person {
  id: number;
  username: string | null;
  host: string | null;
  enabled: boolean;
}

export type Directory =
  | { roles: AccessEntry<string>[]; permissions: PermissionCatalog }
  | { groups: AccessEntry<number>[]; people: Person[] };

export interface Choice {
  id: ItemId;
  name: string;
  hint: string;
  disabled: boolean;
}

export function accessPath(kind: AccessKind, tenantId?: number) {
  return (tenantId === undefined ? '/api' : '/api/workspaces/' + tenantId) + '/access/' + kind;
}

export function choices(directory: Directory, language: Language): Choice[] {
  if ('roles' in directory) {
    return permissionLabels(directory.permissions, language).map(({ key, name }) => ({
      id: key,
      name,
      hint: key,
      disabled: false,
    }));
  }

  return directory.people.map(({ id, username, host, enabled }) => ({
    id,
    name: username ?? '#' + id,
    hint: host ?? '',
    disabled: !enabled,
  }));
}

export function accessEdit(
  kind: AccessKind,
  name: string,
  selected: Set<ItemId>,
  item: AccessEntry | 'new',
) {
  return {
    name: name.trim(),
    ...(kind === 'roles' ? { permissions: [...selected] } : { people: [...selected] }),
    ...(item === 'new' ? {} : { version: item.version }),
  };
}

export interface RoleGrants {
  role: Pick<AccessEntry, 'id' | 'name' | 'version'>;
  people: Person[];
  groups: { id: number; name: string }[];
  directIds: number[];
  groupIds: number[];
}

export function grantSelections(grants: RoleGrants) {
  const direct = new Set(grants.directIds);
  const groups = new Set(grants.groupIds);

  return {
    direct,
    groups,
    people: grants.people.filter((person) => person.enabled || direct.has(person.id)),
  };
}
