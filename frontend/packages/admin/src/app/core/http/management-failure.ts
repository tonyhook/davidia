import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

export function managementFailure(
  error: unknown,
): 'duplicateKey' | 'invalid' | 'denied' | 'failed' | 'staleVersion' {
  const status = error instanceof HttpErrorResponse ? error.status : undefined;
  if (status === HttpStatusCode.Conflict) {
    return error instanceof HttpErrorResponse && error.error?.code === 'staleVersion'
      ? 'staleVersion'
      : 'duplicateKey';
  }
  if (status === HttpStatusCode.BadRequest) {
    return 'invalid';
  }
  if (status === HttpStatusCode.Unauthorized || status === HttpStatusCode.Forbidden) {
    return 'denied';
  }
  return 'failed';
}
