import { Loader2 } from 'lucide-react';

import { cn } from '@/lib/utils';

export function Spinner({ className, label = 'Carregando' }: { className?: string; label?: string }) {
  return (
    <div className="flex h-64 items-center justify-center" role="status">
      <Loader2 className={cn('size-8 animate-spin text-primary', className)} aria-hidden />
      <span className="sr-only">{label}</span>
    </div>
  );
}
