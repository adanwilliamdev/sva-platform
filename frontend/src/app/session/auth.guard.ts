import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { SessionService } from './session.service';

export const authGuard: CanActivateFn = async () => {
  const session = inject(SessionService);
  const router = inject(Router);
  try {
    await session.ensureLoaded();
  } catch {
    return router.parseUrl('/login');
  }
  return session.user() ? true : router.parseUrl('/login');
};
