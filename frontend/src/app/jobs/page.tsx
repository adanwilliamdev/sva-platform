'use client';

import { Briefcase, Building, Check, DollarSign, FileText, MapPin, Send } from 'lucide-react';
import Link from 'next/link';
import { useState } from 'react';

import { useMyApplications } from '@/api/applications';
import { useJobs } from '@/api/jobs';
import { useResumes } from '@/api/resumes';
import { EmptyState } from '@/components/common/empty-state';
import { Spinner } from '@/components/common/spinner';
import { ApplyDialog } from '@/components/jobs/apply-dialog';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { parseList } from '@/lib/format';
import { useAuth } from '@/providers/auth-provider';
import type { Job } from '@/types';

const MAX_SKILL_CHIPS = 6;

export default function JobsPage() {
  const { isCandidate } = useAuth();
  const [applyingTo, setApplyingTo] = useState<Job | null>(null);

  const jobsQuery = useJobs();
  // Currículos e candidaturas só existem para candidatos.
  const resumesQuery = useResumes(isCandidate);
  const applicationsQuery = useMyApplications(isCandidate);

  const resumes = resumesQuery.data ?? [];
  const appliedJobIds = new Set((applicationsQuery.data ?? []).map((application) => application.job_id));

  if (jobsQuery.isPending) return <Spinner />;
  const jobs = jobsQuery.data ?? [];

  return (
    <div className="mx-auto max-w-6xl px-4 py-8">
      <div className="mb-8">
        <h1 className="font-display text-3xl font-normal">Vagas Disponíveis</h1>
        <p className="text-sm text-muted-foreground">Encontre a oportunidade perfeita para você</p>
      </div>

      <div className="space-y-4">
        {jobs.map((job) => {
          const skills = parseList(job.skills_required);
          return (
            <Card key={job.id} interactive>
              <div className="flex flex-col justify-between gap-4 lg:flex-row">
                <div className="flex-1">
                  <div className="mb-2 flex items-start justify-between">
                    <h2 className="font-sans text-xl font-bold">{job.title}</h2>
                    {job.is_active && (
                      <Badge variant="success" className="ml-2">
                        Ativa
                      </Badge>
                    )}
                  </div>

                  <div className="mb-3 flex items-center gap-2 text-muted-foreground">
                    <Building className="size-4" aria-hidden />
                    <span className="text-sm font-medium">{job.company}</span>
                  </div>

                  <div className="mb-4 flex flex-wrap gap-4 text-sm text-muted-foreground">
                    {job.location && (
                      <span className="flex items-center gap-1">
                        <MapPin className="size-4" aria-hidden /> {job.location}
                      </span>
                    )}
                    {job.salary_range && (
                      <span className="flex items-center gap-1">
                        <DollarSign className="size-4" aria-hidden /> {job.salary_range}
                      </span>
                    )}
                  </div>

                  <p className="line-clamp-2 text-sm leading-relaxed text-muted-foreground">{job.description}</p>

                  {skills.length > 0 && (
                    <ul className="mt-4 flex flex-wrap gap-2" aria-label="Habilidades">
                      {skills.slice(0, MAX_SKILL_CHIPS).map((skill) => (
                        <li key={skill}>
                          <Badge variant="muted" className="normal-case">
                            {skill}
                          </Badge>
                        </li>
                      ))}
                      {skills.length > MAX_SKILL_CHIPS && <li className="self-center text-xs text-subtle">+{skills.length - MAX_SKILL_CHIPS}</li>}
                    </ul>
                  )}
                </div>

                {isCandidate && (
                  <div className="flex min-w-[160px] flex-col gap-2">
                    {appliedJobIds.has(job.id) ? (
                      <Button variant="secondary" disabled>
                        <Check /> Candidatura enviada
                      </Button>
                    ) : resumes.length > 0 ? (
                      <Button onClick={() => setApplyingTo(job)}>
                        <Send /> Candidatar-se
                      </Button>
                    ) : (
                      <Button asChild variant="outline">
                        <Link href="/resume">
                          <FileText /> Cadastrar Currículo
                        </Link>
                      </Button>
                    )}
                  </div>
                )}
              </div>
            </Card>
          );
        })}

        {jobs.length === 0 && (
          <EmptyState icon={Briefcase} title="Nenhuma vaga disponível" description="Volte em breve para novas oportunidades!" />
        )}
      </div>

      <ApplyDialog job={applyingTo} resumes={resumes} onOpenChange={(open) => !open && setApplyingTo(null)} />
    </div>
  );
}
