import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

export interface BusinessDomain {
  id: number;
  name: string;
  enabled: boolean;
  version: number;
  host?: string;
  description?: string;
  code?: string;
}

export function failure(error: unknown): 'duplicate' | 'invalid' | 'denied' | 'failed' | 'changed' {
  const status = error instanceof HttpErrorResponse ? error.status : undefined;
  if (status === HttpStatusCode.Conflict) {
    return error instanceof HttpErrorResponse && error.error?.code === 'staleVersion'
      ? 'changed'
      : 'duplicate';
  }
  if (status === HttpStatusCode.BadRequest) {
    return 'invalid';
  }
  if (status === HttpStatusCode.Unauthorized || status === HttpStatusCode.Forbidden) {
    return 'denied';
  }
  return 'failed';
}
