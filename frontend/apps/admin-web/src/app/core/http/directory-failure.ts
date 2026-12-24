import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

type Conflict = 'duplicate' | 'duplicateRole' | 'occupied' | 'conflict' | 'changed';

export function directoryFailure(error: unknown, conflict: Conflict = 'changed'): DirectoryFailure {
  if (!(error instanceof HttpErrorResponse)) {
    return 'failed';
  }
  switch (error.status) {
    case HttpStatusCode.BadRequest:
      return 'invalid';
    case HttpStatusCode.Unauthorized:
    case HttpStatusCode.Forbidden:
      return 'denied';
    case HttpStatusCode.NotFound:
      return 'missing';
    case HttpStatusCode.Conflict:
      if (error.error?.code === 'staleVersion') {
        return 'changed';
      }
      return error.error?.code === 'duplicateUsername' ? 'duplicate' : conflict;
    default:
      return 'failed';
  }
}

export type DirectoryFailure = Conflict | 'failed' | 'invalid' | 'denied' | 'missing';
