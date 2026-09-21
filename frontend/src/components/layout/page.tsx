import type { ReactNode } from 'react';

import { cn } from '@/lib/utils';

/** Contêiner padrão do conteúdo das páginas (a Navbar é global, no layout raiz). */
export function PageContainer({ children, className, narrow = false }: { children: ReactNode; className?: string; narrow?: boolean }) {
  return <main className={cn('mx-auto px-4 py-8', narrow ? 'max-w-3xl' : 'max-w-7xl', className)}>{children}</main>;
}
