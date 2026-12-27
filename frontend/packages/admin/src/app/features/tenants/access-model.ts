import type { Language } from '@davidia/plugin-api';

export const packagesPath = '/api/packages';

export interface Plan {
  id: number;
  name: string;
  permissions: string[];
  tenantIds: number[];
  version: number;
}

export type PermissionCatalog = Record<string, { en: string; zh: string }>;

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
