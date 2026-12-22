import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

export const clientTypes = [
  'WECHAT_MINI_PROGRAM',
  'WECHAT_SUBSCRIPTION_ACCOUNT',
  'WECHAT_SERVICE_ACCOUNT',
] as const;
export type ClientType = (typeof clientTypes)[number];

export interface AppClient {
  id: number;
  version: number;
  name: string;
  enabled: boolean;
  clientType: ClientType;
  wechatAppId: string;
}

export function failure(
  error: unknown,
): 'invalidClient' | 'conflict' | 'denied' | 'failed' | 'missing' | 'changed' {
  if (!(error instanceof HttpErrorResponse)) {
    return 'failed';
  }
  const { status } = error;
  if (status === HttpStatusCode.NotFound) {
    return 'missing';
  }
  if (status === HttpStatusCode.Conflict) {
    return error.error?.code === 'staleVersion' ? 'changed' : 'conflict';
  }
  if (status === HttpStatusCode.BadRequest) {
    return 'invalidClient';
  }
  if (status === HttpStatusCode.Unauthorized || status === HttpStatusCode.Forbidden) {
    return 'denied';
  }
  return 'failed';
}
