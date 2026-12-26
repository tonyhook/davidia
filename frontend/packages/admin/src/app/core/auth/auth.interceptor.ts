import type { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';

import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const path = request.url.split(/[?#]/, 1)[0];
  if (!path.startsWith('/api/') || path === '/api/login' || request.headers.has('Authorization')) {
    return next(request);
  }

  const token = inject(AuthService).authorization();
  if (!token) {
    return next(request);
  }

  return next(request.clone({ setHeaders: { Authorization: token } }));
};
