'use client';

import { Briefcase, LogOut, User } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';

import { Button } from '@/components/ui/button';
import { useAuth } from '@/providers/auth-provider';

const navLink = 'text-sm text-muted-foreground transition-colors hover:text-foreground';

export function Navbar() {
  const { user, isAuthenticated, logout } = useAuth();
  const router = useRouter();

  const handleLogout = () => {
    logout();
    router.push('/');
  };

  return (
    <nav className="sticky top-0 z-40 border-b bg-background/90 backdrop-blur">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4">
        <Link href="/" className="flex items-center gap-2.5">
          <span className="flex size-7 items-center justify-center rounded-full bg-brand">
            <Briefcase className="size-3.5 text-primary-foreground" aria-hidden />
          </span>
          <span className="font-display text-lg tracking-wide">SVA</span>
        </Link>

        <div className="flex items-center gap-6">
          <Link href="/jobs" className={navLink}>
            Vagas
          </Link>
          {isAuthenticated && (
            <Link href="/dashboard" className={navLink}>
              Dashboard
            </Link>
          )}
        </div>

        {isAuthenticated ? (
          <div className="flex items-center gap-2">
            <span className="flex items-center gap-2 rounded-sm border bg-secondary px-2 py-1 text-sm">
              <User className="size-4 text-muted-foreground" aria-hidden />
              {user?.full_name.split(' ')[0]}
            </span>
            <Button variant="ghost" size="icon" onClick={handleLogout} aria-label="Sair" className="border hover:border-destructive/40 hover:text-destructive">
              <LogOut />
            </Button>
          </div>
        ) : (
          <div className="flex items-center gap-2">
            <Button asChild variant="ghost" size="sm">
              <Link href="/login">Entrar</Link>
            </Button>
            <Button asChild size="sm">
              <Link href="/register">Cadastrar</Link>
            </Button>
          </div>
        )}
      </div>
    </nav>
  );
}
