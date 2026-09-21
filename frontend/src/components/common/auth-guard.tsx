'use client';

import { useRouter } from 'next/navigation';
import { useEffect, type ReactNode } from 'react';

import { Spinner } from '@/components/common/spinner';
import { useAuth } from '@/providers/auth-provider';
import type { UserType } from '@/types';

interface AuthGuardProps {
  children: ReactNode;
  /** Restringe a página a um perfil; os demais são enviados ao /dashboard. */
  role?: UserType;
}

/** Protege páginas que exigem login (e, opcionalmente, um perfil específico). */
export function AuthGuard({ children, role }: AuthGuardProps) {
  const { user, loading } = useAuth();
  const router = useRouter();

  const allowed = user !== null && (role === undefined || user.user_type === role);

  useEffect(() => {
    if (loading) return;
    if (!user) router.replace('/login');
    else if (!allowed) router.replace('/dashboard');
  }, [loading, user, allowed, router]);

  if (loading || !allowed) return <Spinner className="size-10" />;
  return <>{children}</>;
}
