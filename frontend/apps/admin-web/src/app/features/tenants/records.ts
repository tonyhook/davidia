import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

export const tenantsPath = '/api/tenants';

export interface TenantEntry {
  namespaceId: number;
  host: string;
  primaryEntry: boolean;
}

export interface Tenant {
  namespaceId: number;
  host: string;
  id: number;
  name: string;
  enabled: boolean;
  version: number;
}

export function failure(error: unknown): 'invalid' | 'denied' | 'failed' | 'changed' {
  const status = error instanceof HttpErrorResponse ? error.status : undefined;
  if (
    status === HttpStatusCode.Conflict &&
    error instanceof HttpErrorResponse &&
    error.error?.code === 'staleVersion'
  ) {
    return 'changed';
  }
  if (status === HttpStatusCode.BadRequest) {
    return 'invalid';
  }
  if (status === HttpStatusCode.Unauthorized || status === HttpStatusCode.Forbidden) {
    return 'denied';
  }
  return 'failed';
}
