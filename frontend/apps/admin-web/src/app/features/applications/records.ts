import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

export interface TenantApp {
  id: number;
  version: number;
  name: string;
  enabled: boolean;
  clientCount: number;
}

export function failure(
  error: unknown,
): 'invalid' | 'duplicate' | 'denied' | 'failed' | 'missing' | 'changed' {
  if (!(error instanceof HttpErrorResponse)) {
    return 'failed';
  }
  const { status } = error;
  if (status === HttpStatusCode.NotFound) {
    return 'missing';
  }
  if (status === HttpStatusCode.Conflict) {
    return error.error?.code === 'staleVersion' ? 'changed' : 'duplicate';
  }
  if (status === HttpStatusCode.BadRequest) {
    return 'invalid';
  }
  if (status === HttpStatusCode.Unauthorized || status === HttpStatusCode.Forbidden) {
    return 'denied';
  }
  return 'failed';
}
