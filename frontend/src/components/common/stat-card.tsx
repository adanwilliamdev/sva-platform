import type { LucideIcon } from 'lucide-react';
import Link from 'next/link';
import type { ReactNode } from 'react';

import { Card } from '@/components/ui/card';
import { cn } from '@/lib/utils';

const ICON_TONE = {
  gold: 'bg-[#241D10] text-[#D9B84A]',
  green: 'bg-[#1C2620] text-[#8FA98C]',
  terracotta: 'bg-[#261915] text-[#B5533C]',
  blue: 'bg-[#1A1F26] text-[#7C93AD]',
} as const;

export type StatTone = keyof typeof ICON_TONE;

interface StatCardProps {
  label: string;
  value: ReactNode;
  icon: LucideIcon;
  tone: StatTone;
  /** Linha auxiliar abaixo do valor. */
  sub?: string;
  href?: string;
  linkText?: string;
}

export function StatCard({ label, value, icon: Icon, tone, sub, href, linkText }: StatCardProps) {
  return (
    <Card interactive className="gap-1 p-5">
      <div className="flex items-center justify-between">
        <div>
          <p className="text-sm font-medium text-muted-foreground">{label}</p>
          <p className="mt-1 text-3xl font-bold">{value}</p>
          {sub && <p className="mt-1 text-xs text-muted-foreground">{sub}</p>}
        </div>
        <div className={cn('flex size-12 items-center justify-center rounded-sm', ICON_TONE[tone])}>
          <Icon className="size-6" aria-hidden />
        </div>
      </div>
      {href && (
        <Link href={href} className="mt-2 inline-block text-xs text-accent-foreground hover:underline">
          {linkText} →
        </Link>
      )}
    </Card>
  );
}
