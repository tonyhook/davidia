import type { PermissionCatalog } from './access-model';

export type ConsumerKind = 'role' | 'group';

export interface ConsumerEntry {
  id: number;
  name: string;
  permissions: string[];
  roles: number[];
}

export interface ConsumerUser extends ConsumerEntry {
  key: string;
  userEnabled: boolean;
  grantsActive: boolean;
  groups: number[];
  effective: Record<string, string[][]>;
}

export interface ConsumerState {
  revision: number;
  permissions: PermissionCatalog;
  user: ConsumerUser | null;
  groups: Record<string, ConsumerEntry>;
  roles: Record<string, ConsumerEntry>;
}

export function consumerAccessPath(tenantId: number) {
  return '/api/workspaces/' + tenantId + '/consumer-access';
}
