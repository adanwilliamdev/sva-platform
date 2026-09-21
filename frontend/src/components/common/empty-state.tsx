import type { LucideIcon } from 'lucide-react';
import Link from 'next/link';

import { Button } from '@/components/ui/button';

interface EmptyStateProps {
  icon?: LucideIcon;
  title: string;
  description: string;
  actionText?: string;
  actionHref?: string;
  actionIcon?: LucideIcon;
}

export function EmptyState({ icon: Icon, title, description, actionText, actionHref, actionIcon: ActionIcon }: EmptyStateProps) {
  return (
    <div className="rounded-md border border-dashed p-12 text-center">
      {Icon && <Icon className="mx-auto mb-4 size-16 text-subtle" strokeWidth={1.25} aria-hidden />}
      <h3 className="mb-2 font-display text-2xl font-normal">{title}</h3>
      <p className="mx-auto mb-6 max-w-md text-muted-foreground">{description}</p>
      {actionText && actionHref && (
        <Button asChild>
          <Link href={actionHref}>
            {ActionIcon && <ActionIcon />}
            {actionText}
          </Link>
        </Button>
      )}
    </div>
  );
}
