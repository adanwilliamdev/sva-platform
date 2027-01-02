import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { SessionService } from './session.service';

/** data.role limita a rota a 'candidate' ou 'recruiter'; o backend confere de novo. */
export const authGuard: CanActivateFn = async (route) => {
  const session = inject(SessionService);
  const router = inject(Router);
  try {
    await session.ensureLoaded();
  } catch {
    return router.parseUrl('/login');
  }
  const user = session.user();
  if (!user) {
    return router.parseUrl('/login');
  }
  const role = route.data['role'];
  return !role || role === user.type ? true : router.parseUrl('/dashboard');
};
