export const tenantsPath = '/api/tenants';
export const tenantEntriesPath = tenantsPath + '/entries';

export const accountsPath = '/api/business-accounts';

export interface BusinessAccount {
  id: number;
  username: string | null;
  host: string;
  administrator: boolean;
  enabled: boolean;
  version: number;
}

export interface TenantEntry {
  namespaceId: number;
  host: string;
  primaryEntry: boolean;
}

export interface Tenant {
  activeAdministrators: number;
  namespaceId: number;
  host: string;
  id: number;
  name: string;
  enabled: boolean;
  version: number;
}

export interface Candidate {
  id: number;
  username: string | null;
}

export function entryEdit(item: TenantEntry | 'new', host: string) {
  return {
    host: host.trim(),
    ...(item === 'new' ? {} : { previousHost: item.host }),
  };
}

export function firstAdministrator(
  administratorId: number,
  credentials: { username?: string; password?: string },
) {
  if (administratorId) {
    return { administratorId };
  }

  return {
    username: credentials.username,
    password: credentials.password,
  };
}
