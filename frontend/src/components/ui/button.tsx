import * as React from 'react';
import { cva, type VariantProps } from 'class-variance-authority';
import { Slot } from 'radix-ui';

import { cn } from '@/lib/utils';

const buttonVariants = cva(
  "inline-flex shrink-0 items-center justify-center gap-2 rounded-sm text-sm font-bold whitespace-nowrap tracking-[0.01em] transition-all duration-300 outline-none focus-visible:ring-2 focus-visible:ring-ring/50 disabled:pointer-events-none disabled:opacity-50 aria-invalid:ring-destructive/40 [&_svg]:pointer-events-none [&_svg]:shrink-0 [&_svg:not([class*='size-'])]:size-4",
  {
    variants: {
      variant: {
        default:
          'bg-brand text-primary-foreground shadow-[0_4px_20px_rgba(201,162,39,0.18)] hover:-translate-y-0.5 hover:shadow-[0_10px_30px_rgba(201,162,39,0.3)]',
        outline:
          'border border-[#6b5518] bg-transparent text-accent-foreground hover:-translate-y-0.5 hover:border-accent-foreground hover:bg-accent',
        secondary: 'bg-secondary text-secondary-foreground hover:bg-input',
        ghost: 'text-muted-foreground hover:bg-secondary hover:text-foreground',
        destructive:
          'border border-destructive/30 bg-destructive/10 text-destructive hover:bg-destructive/20',
        link: 'text-accent-foreground underline-offset-4 hover:underline',
      },
      size: {
        default: 'h-10 px-6 py-2',
        sm: 'h-8 gap-1.5 px-3 text-xs',
        lg: 'h-12 px-8 text-base',
        icon: 'size-9',
      },
    },
    defaultVariants: { variant: 'default', size: 'default' },
  },
);

type ButtonProps = React.ComponentProps<'button'> &
  VariantProps<typeof buttonVariants> & { asChild?: boolean };

function Button({ className, variant, size, asChild = false, ...props }: ButtonProps) {
  const Comp = asChild ? Slot.Root : 'button';
  return <Comp data-slot="button" className={cn(buttonVariants({ variant, size, className }))} {...props} />;
}

export { Button, buttonVariants };
