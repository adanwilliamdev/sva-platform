'use client';

import { ArrowLeft, Briefcase, CalendarClock, FileText, MessageCircle } from 'lucide-react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { useState } from 'react';
import { toast } from 'sonner';

import { useJobApplications, useUpdateApplicationStatus } from '@/api/applications';
import { useStartConversation } from '@/api/chat';
import { useRecruiterJobs } from '@/api/jobs';
import { ApplicationCard } from '@/components/applications/application-card';
import { CloseJobButton } from '@/components/applications/close-job-button';
import { InterviewDialog } from '@/components/applications/interview-dialog';
import { ResumeDialog } from '@/components/applications/resume-dialog';
import { EmptyState } from '@/components/common/empty-state';
import { Spinner } from '@/components/common/spinner';
import { Button } from '@/components/ui/button';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import type { ApplicationStatus, JobApplication } from '@/types';

/** Próximas ações permitidas a partir de cada status. */
const TRANSITIONS: Partial<Record<ApplicationStatus, Array<{ status: ApplicationStatus; label: string; variant: 'outline' | 'default' | 'destructive' }>>> = {
  pending: [
    { status: 'reviewed', label: 'Analisar', variant: 'outline' },
    { status: 'rejected', label: 'Recusar', variant: 'destructive' },
  ],
  reviewed: [
    { status: 'accepted', label: 'Aprovar', variant: 'default' },
    { status: 'rejected', label: 'Recusar', variant: 'destructive' },
  ],
};

export function RecruiterApplications() {
  const router = useRouter();
  const jobIdParam = Number.parseInt(useSearchParams().get('jobId') ?? '', 10);

  const jobsQuery = useRecruiterJobs();
  const jobs = jobsQuery.data ?? [];
  // Sem ?jobId na URL, usa a primeira vaga ativa (ou a primeira vaga, se todas estiverem encerradas).
  const jobId = Number.isNaN(jobIdParam) ? (jobs.find((job) => job.is_active) ?? jobs[0])?.id ?? null : jobIdParam;
  const currentJob = jobs.find((job) => job.id === jobId);

  const applicationsQuery = useJobApplications(jobId);
  const updateStatus = useUpdateApplicationStatus();
  const startConversation = useStartConversation();

  const [resumeTarget, setResumeTarget] = useState<JobApplication | null>(null);
  const [interviewTarget, setInterviewTarget] = useState<JobApplication | null>(null);

  if (jobsQuery.isPending || (jobId !== null && applicationsQuery.isPending)) return <Spinner />;

  const applications = applicationsQuery.data ?? [];

  const startChat = (application: JobApplication) => {
    if (jobId === null) return;
    startConversation.mutate(
      { jobId, candidateId: application.candidate_id },
      { onSuccess: () => toast.success('💬 Chat iniciado! Abra o widget de mensagens para conversar.') },
    );
  };

  return (
    <div className="mx-auto max-w-6xl px-4 py-8">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-4">
          <Link href="/dashboard" className="flex items-center gap-2 text-muted-foreground transition-colors hover:text-foreground">
            <ArrowLeft className="size-4" aria-hidden /> Voltar
          </Link>
          <div>
            <h1 className="font-display text-3xl font-normal">Candidaturas{currentJob ? ` - ${currentJob.title}` : ''}</h1>
            <p className="text-sm text-muted-foreground">{applications.length} candidatura(s) encontrada(s)</p>
          </div>
        </div>

        <div className="flex items-center gap-3">
          {jobs.length > 1 && jobId !== null && (
            <Select value={String(jobId)} onValueChange={(value) => router.replace(`/applications?jobId=${value}`)}>
              <SelectTrigger className="w-64" aria-label="Trocar de vaga">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                {jobs.map((job) => (
                  <SelectItem key={job.id} value={String(job.id)}>
                    {job.title}
                    {job.is_active ? '' : ' (encerrada)'}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          )}
          {currentJob?.is_active && <CloseJobButton jobId={currentJob.id} />}
        </div>
      </div>

      {applications.length === 0 ? (
        <EmptyState
          icon={Briefcase}
          title="Nenhuma candidatura encontrada"
          description={jobId === null ? 'Você ainda não publicou nenhuma vaga.' : 'Esta vaga ainda não recebeu candidaturas.'}
          actionText="Publicar Nova Vaga"
          actionHref="/post-job"
        />
      ) : (
        <div className="space-y-4">
          {applications.map((application) => (
            <ApplicationCard
              key={application.id}
              title={application.candidate_name}
              application={application}
              highlightNew
              actions={
                <>
                  <Button size="sm" variant="secondary" onClick={() => setResumeTarget(application)}>
                    <FileText /> Currículo
                  </Button>
                  <Button size="sm" variant="secondary" onClick={() => startChat(application)} disabled={startConversation.isPending}>
                    <MessageCircle /> Chat
                  </Button>

                  {TRANSITIONS[application.status]?.map(({ status, label, variant }) => (
                    <Button
                      key={status}
                      size="sm"
                      variant={variant}
                      disabled={updateStatus.isPending}
                      onClick={() => updateStatus.mutate({ id: application.id, status, jobId: application.job_id })}
                    >
                      {label}
                    </Button>
                  ))}

                  {(application.status === 'reviewed' || application.status === 'accepted') && (
                    <Button size="sm" variant="outline" onClick={() => setInterviewTarget(application)}>
                      <CalendarClock /> Agendar Entrevista
                    </Button>
                  )}
                </>
              }
            />
          ))}
        </div>
      )}

      <ResumeDialog
        resumeId={resumeTarget?.resume_id ?? null}
        candidateName={resumeTarget?.candidate_name}
        onOpenChange={(open) => !open && setResumeTarget(null)}
      />
      <InterviewDialog
        target={interviewTarget ? { applicationId: interviewTarget.id, candidateName: interviewTarget.candidate_name } : null}
        onOpenChange={(open) => !open && setInterviewTarget(null)}
      />
    </div>
  );
}
