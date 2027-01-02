import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { SessionService } from './session.service';

/** Pede JSON ao backend e envia o token CSRF nas requisições que alteram dados. */
export const apiInterceptor: HttpInterceptorFn = (request, next) => {
  const csrf = inject(SessionService).csrf;
  let headers = request.headers.set('Accept', 'application/json');
  if (csrf && request.method !== 'GET' && request.url.startsWith('/')) {
    headers = headers.set(csrf.header, csrf.token);
  }
  return next(request.clone({ headers }));
};
