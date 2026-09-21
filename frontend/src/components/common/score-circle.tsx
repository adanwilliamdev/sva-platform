import { scoreTone, type Tone } from '@/lib/format';
import { cn } from '@/lib/utils';

const TONE_CLASS: Record<Tone, string> = {
  success: 'border-success/40 bg-success/10 text-success',
  warning: 'border-warning/40 bg-warning/10 text-warning',
  danger: 'border-destructive/40 bg-destructive/10 text-destructive',
  info: 'border-info/40 bg-info/10 text-info',
  muted: 'border-border bg-secondary text-muted-foreground',
};

/** Círculo com o score de compatibilidade (0–100), colorido pela faixa. */
export function ScoreCircle({ score, className }: { score: number | null; className?: string }) {
  const value = Math.round(score ?? 0);
  return (
    <div
      role="img"
      aria-label={`Compatibilidade de ${value}%`}
      className={cn('flex size-14 shrink-0 items-center justify-center rounded-full border-2 text-sm font-bold', TONE_CLASS[scoreTone(score)], className)}
    >
      {value}%
    </div>
  );
}
