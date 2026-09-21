'use client';

import { ArrowLeft, Briefcase } from 'lucide-react';
import Link from 'next/link';

import { useMyApplications } from '@/api/applications';
import { ApplicationCard } from '@/components/applications/application-card';
import { EmptyState } from '@/components/common/empty-state';
import { Spinner } from '@/components/common/spinner';

export function CandidateApplications() {
  const { data, isPending } = useMyApplications();

  if (isPending) return <Spinner />;
  const applications = data ?? [];

  return (
    <div className="mx-auto max-w-6xl px-4 py-8">
      <div className="mb-6 flex items-center gap-4">
        <Link href="/dashboard" className="flex items-center gap-2 text-muted-foreground transition-colors hover:text-foreground">
          <ArrowLeft className="size-4" aria-hidden /> Voltar
        </Link>
        <div>
          <h1 className="font-display text-3xl font-normal">Minhas Candidaturas</h1>
          <p className="text-sm text-muted-foreground">{applications.length} candidatura(s) encontrada(s)</p>
        </div>
      </div>

      {applications.length === 0 ? (
        <EmptyState
          icon={Briefcase}
          title="Nenhuma candidatura encontrada"
          description="Você ainda não se candidatou a nenhuma vaga."
          actionText="Buscar Vagas"
          actionHref="/jobs"
        />
      ) : (
        <div className="space-y-4">
          {[...applications].reverse().map((application) => (
            <ApplicationCard
              key={application.id}
              title={application.job_title}
              subtitle={[application.job_company, application.job_location].filter(Boolean).join(' • ')}
              application={application}
            />
          ))}
        </div>
      )}
    </div>
  );
}
