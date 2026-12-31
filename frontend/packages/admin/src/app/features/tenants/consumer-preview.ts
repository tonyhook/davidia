interface Grants {
  permissions: string[];
  roles: number[];
}

interface Catalog {
  permissions: Record<string, unknown>;
  roles: Record<number, { name: string; permissions: string[] }>;
  groups: Record<number, Grants & { name: string }>;
}

/** Preview only. The server rechecks the package, subject and tenant on every request. */
export function previewGrants(
  state: Catalog,
  user: Grants & { groups: number[]; userEnabled: boolean; grantsActive: boolean },
) {
  const sources = new Map<string, string[][]>();

  function include(keys: string[], path: string[]) {
    for (const key of keys) {
      if (!Object.hasOwn(state.permissions, key)) {
        continue;
      }
      const paths = sources.get(key) ?? [];
      paths.push(path);
      sources.set(key, paths);
    }
  }

  include(user.permissions, []);
  for (const id of user.roles) {
    const role = state.roles[id];
    include(role.permissions, ['role', role.name]);
  }

  for (const id of user.groups) {
    const group = state.groups[id];
    include(group.permissions, ['group', group.name]);
    for (const roleId of group.roles) {
      const role = state.roles[roleId];
      include(role.permissions, ['group', group.name, role.name]);
    }
  }

  return {
    sources,
    effectiveCount: user.userEnabled && user.grantsActive ? sources.size : 0,
  };
}
