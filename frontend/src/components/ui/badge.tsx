import * as React from 'react';
import { cva, type VariantProps } from 'class-variance-authority';

import { cn } from '@/lib/utils';

const badgeVariants = cva(
  'inline-flex w-fit shrink-0 items-center justify-center gap-1 rounded-sm border px-3 py-1 text-xs font-bold tracking-wide whitespace-nowrap uppercase [&_svg]:size-3',
  {
    variants: {
      variant: {
        default: 'border-primary/25 bg-primary/12 text-warning',
        success: 'border-[rgba(52,199,120,0.25)] bg-[rgba(52,199,120,0.12)] text-success',
        warning: 'border-[rgba(217,184,74,0.25)] bg-[rgba(217,184,74,0.12)] text-warning',
        danger: 'border-[rgba(239,68,68,0.25)] bg-[rgba(239,68,68,0.12)] text-destructive',
        info: 'border-[rgba(181,83,60,0.3)] bg-[rgba(181,83,60,0.14)] text-info',
        muted: 'border-border bg-secondary text-muted-foreground',
      },
    },
    defaultVariants: { variant: 'default' },
  },
);

function Badge({ className, variant, ...props }: React.ComponentProps<'span'> & VariantProps<typeof badgeVariants>) {
  return <span data-slot="badge" className={cn(badgeVariants({ variant }), className)} {...props} />;
}

export { Badge, badgeVariants };
