import type { ReactNode } from 'react';

import { ScoreCircle } from '@/components/common/score-circle';
import { ApplicationStatusBadge } from '@/components/common/status-badge';
import { Badge } from '@/components/ui/badge';
import { Card } from '@/components/ui/card';
import { Progress } from '@/components/ui/progress';
import { formatDate, scoreTone, type Tone } from '@/lib/format';
import type { Application } from '@/types';

const BAR_TONE: Record<Tone, string> = {
  success: 'bg-success',
  warning: 'bg-warning',
  danger: 'bg-destructive',
  info: 'bg-info',
  muted: 'bg-muted-foreground',
};

interface ApplicationCardProps {
  title: string;
  subtitle?: string;
  application: Application;
  /** Recrutador: destaca candidaturas ainda não analisadas. */
  highlightNew?: boolean;
  actions?: ReactNode;
}

export function ApplicationCard({ title, subtitle, application, highlightNew, actions }: ApplicationCardProps) {
  const score = application.compatibility_score ?? 0;

  return (
    <Card interactive>
      <div className="flex flex-col justify-between gap-4 md:flex-row">
        <div className="flex-1">
          <div className="mb-3 flex flex-wrap items-center gap-3">
            <h3 className="font-sans text-base font-semibold">{title}</h3>
            <ApplicationStatusBadge status={application.status} />
            {highlightNew && application.status === 'pending' && <Badge variant="warning">Novo</Badge>}
          </div>
          {subtitle && <p className="-mt-2 mb-3 text-sm text-muted-foreground">{subtitle}</p>}

          <div className="flex items-center gap-4">
            <ScoreCircle score={score} className="size-16 text-base" />
            <div>
              <p className="text-sm text-muted-foreground">Score de Compatibilidade</p>
              <Progress value={score} className="mt-1 w-48" indicatorClassName={BAR_TONE[scoreTone(score)]} aria-label={`Compatibilidade de ${Math.round(score)}%`} />
            </div>
          </div>

          <p className="mt-3 text-xs text-subtle">📅 {formatDate(application.applied_at)}</p>
        </div>

        {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
      </div>
    </Card>
  );
}
