'use client';

import { Calendar, CalendarClock, ClipboardList, FileText, Search, Star, TrendingUp, Upload } from 'lucide-react';
import Link from 'next/link';

import { useMyApplications } from '@/api/applications';
import { useMyInterviews } from '@/api/interviews';
import { useResumes } from '@/api/resumes';
import { ApplicationStatusBadge, InterviewStatusBadge } from '@/components/common/status-badge';
import { Spinner } from '@/components/common/spinner';
import { StatCard } from '@/components/common/stat-card';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { formatDate, formatDateTime } from '@/lib/format';
import { useAuth } from '@/providers/auth-provider';

export function CandidateDashboard() {
  const { user } = useAuth();
  const resumesQuery = useResumes();
  const applicationsQuery = useMyApplications();
  // As entrevistas são um extra: se falharem, o resto do dashboard continua funcionando.
  const interviewsQuery = useMyInterviews();

  if (resumesQuery.isPending || applicationsQuery.isPending) return <Spinner />;

  const resumes = resumesQuery.data ?? [];
  const applications = applicationsQuery.data ?? [];
  const upcomingInterviews = (interviewsQuery.data ?? [])
    .filter((interview) => interview.status === 'scheduled')
    .sort((a, b) => new Date(a.scheduled_at).getTime() - new Date(b.scheduled_at).getTime());

  const scores = applications.map((application) => application.compatibility_score ?? 0);
  const avgScore = scores.length ? Math.round(scores.reduce((sum, score) => sum + score, 0) / scores.length) : 0;
  const bestScore = scores.length ? Math.round(Math.max(...scores)) : 0;

  return (
    <div className="mx-auto max-w-6xl px-4 py-6">
      <div className="mb-6 flex items-center justify-between">
        <div>
          <h1 className="font-display text-3xl font-normal">Olá, {user?.full_name.split(' ')[0] ?? 'Candidato'}</h1>
          <p className="text-sm text-muted-foreground">Acompanhe suas candidaturas</p>
        </div>
        <div className="flex items-center gap-2 text-sm text-muted-foreground">
          <Calendar className="size-4" aria-hidden />
          <span>{new Date().toLocaleDateString('pt-BR')}</span>
        </div>
      </div>

      <div className="mb-6 grid grid-cols-2 gap-4 md:grid-cols-4">
        <StatCard label="Currículos" value={resumes.length} icon={FileText} tone="gold" href="/resume" linkText="Gerenciar" />
        <StatCard label="Candidaturas" value={applications.length} icon={ClipboardList} tone="green" href="/applications" linkText="Ver todas" />
        <StatCard label="Score Médio" value={`${avgScore}%`} icon={TrendingUp} tone="terracotta" />
        <StatCard label="Melhor Score" value={`${bestScore}%`} icon={Star} tone="blue" />
      </div>

      {upcomingInterviews.length > 0 && (
        <Card className="mb-6">
          <div className="flex items-center gap-2">
            <CalendarClock className="size-5 text-info" aria-hidden />
            <h2 className="font-sans text-base font-semibold">Próximas Entrevistas</h2>
          </div>
          <ul className="space-y-3">
            {upcomingInterviews.map((interview) => (
              <li key={interview.id} className="flex items-center justify-between rounded-sm bg-secondary p-3">
                <div>
                  <p className="font-medium">{interview.job_title ?? `Vaga #${interview.job_id}`}</p>
                  <p className="text-xs text-muted-foreground">
                    {formatDateTime(interview.scheduled_at)}
                    {interview.location ? ` • ${interview.location}` : ''}
                  </p>
                </div>
                <InterviewStatusBadge status={interview.status} />
              </li>
            ))}
          </ul>
        </Card>
      )}

      {applications.length > 0 ? (
        <Card>
          <div className="flex items-center justify-between">
            <div>
              <h2 className="font-sans text-base font-semibold">Últimas Candidaturas</h2>
              <p className="text-xs text-muted-foreground">Suas candidaturas mais recentes</p>
            </div>
            <Link href="/applications" className="text-sm font-medium text-accent-foreground hover:underline">
              Ver todas →
            </Link>
          </div>
          <ul className="space-y-3">
            {[...applications]
              .reverse()
              .slice(0, 5)
              .map((application) => (
                <li key={application.id} className="flex items-center justify-between rounded-sm bg-secondary p-3 transition-colors hover:bg-input">
                  <div>
                    <p className="font-medium">{application.job_title}</p>
                    <p className="text-xs text-muted-foreground">{formatDate(application.applied_at)}</p>
                  </div>
                  <div className="flex items-center gap-3">
                    <span className="text-sm font-bold text-accent-foreground">{application.compatibility_score ?? 0}%</span>
                    <ApplicationStatusBadge status={application.status} />
                  </div>
                </li>
              ))}
          </ul>
        </Card>
      ) : (
        <Card className="items-center p-12 text-center">
          <ClipboardList className="size-16 text-input" aria-hidden />
          <p className="text-lg text-muted-foreground">Nenhuma candidatura ainda</p>
          <p className="text-sm text-subtle">Comece a buscar vagas agora!</p>
          <Button asChild className="mt-2">
            <Link href="/jobs">
              <Search /> Buscar Vagas
            </Link>
          </Button>
        </Card>
      )}

      <div className="mt-6 flex flex-col gap-3 sm:flex-row">
        <Button asChild>
          <Link href="/jobs">
            <Search /> Buscar Vagas
          </Link>
        </Button>
        <Button asChild variant="outline">
          <Link href="/resume">
            <Upload /> Atualizar Currículo
          </Link>
        </Button>
      </div>
    </div>
  );
}
