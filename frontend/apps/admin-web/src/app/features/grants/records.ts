export interface Definition {
  id: number;
  version: number;
  name: string;
  permissions: string[];
  targets: number[];
}

export interface Catalog {
  permissions: { key: string; plugin: string; en: string; zh: string; available: boolean }[];
  targets: { id: number; name: string; enabled: boolean }[];
  definitions: Definition[];
}

export interface EditorData {
  catalog: Catalog;
  item?: Definition;
  path: string;
  roles: boolean;
}

export function choices({ catalog, item }: EditorData) {
  return {
    permissions: catalog.permissions.filter(
      (p) => p.available || item?.permissions.includes(p.key),
    ),
    targets: catalog.targets.filter((t) => t.enabled || item?.targets.includes(t.id)),
  };
}
