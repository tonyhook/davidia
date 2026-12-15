import type { HttpInterceptorFn } from '@angular/common/http';

const defaultTimeoutMs = 15_000;

export const timeoutInterceptor: HttpInterceptorFn = (request, next) => {
  if (request.timeout !== undefined) {
    return next(request);
  }
  return next(request.clone({ timeout: defaultTimeoutMs }));
};
