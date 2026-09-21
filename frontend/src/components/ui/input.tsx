import * as React from 'react';

import { cn } from '@/lib/utils';

function Input({ className, type, ...props }: React.ComponentProps<'input'>) {
  return (
    <input
      type={type}
      data-slot="input"
      className={cn(
        'flex h-10 w-full min-w-0 rounded-sm border border-input bg-card px-3 py-2 text-sm text-foreground transition-colors outline-none',
        'placeholder:text-subtle focus-visible:border-ring focus-visible:bg-[#1a1820] focus-visible:ring-2 focus-visible:ring-ring/30',
        'file:mr-3 file:border-0 file:bg-transparent file:text-sm file:font-semibold file:text-accent-foreground',
        'disabled:cursor-not-allowed disabled:opacity-50 aria-invalid:border-destructive aria-invalid:ring-destructive/30',
        className,
      )}
      {...props}
    />
  );
}

export { Input };
