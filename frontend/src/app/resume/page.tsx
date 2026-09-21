'use client';

import { FileText, Plus } from 'lucide-react';
import { useState } from 'react';

import { useResumes } from '@/api/resumes';
import { AuthGuard } from '@/components/common/auth-guard';
import { Spinner } from '@/components/common/spinner';
import { DeleteResumeButton } from '@/components/resumes/delete-resume-button';
import { ResumeForm } from '@/components/resumes/resume-form';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { formatDate } from '@/lib/format';

function ResumeManager() {
  const [showForm, setShowForm] = useState(false);
  const { data: resumes, isPending } = useResumes();

  if (isPending) return <Spinner />;

  return (
    <div className="mx-auto max-w-4xl px-4 py-8">
      <Card>
        <div className="flex items-center justify-between">
          <div>
            <h1 className="font-display text-3xl font-normal">Meus Currículos</h1>
            <p className="text-sm text-muted-foreground">Gerencie seus currículos cadastrados</p>
          </div>
          {!showForm && (
            <Button onClick={() => setShowForm(true)}>
              <Plus /> Novo
            </Button>
          )}
        </div>

        {showForm && <ResumeForm onClose={() => setShowForm(false)} />}

        <div className="space-y-4">
          {(resumes ?? []).map((resume) => (
            <div key={resume.id} className="flex items-center justify-between rounded-sm border bg-secondary/40 p-4 transition-colors hover:bg-secondary">
              <div>
                <div className="flex items-center gap-2">
                  <FileText className="size-5 text-primary" aria-hidden />
                  <h2 className="font-sans text-base font-semibold">{resume.title}</h2>
                </div>
                {resume.file_name && <p className="mt-1 text-xs text-muted-foreground">📎 {resume.file_name}</p>}
                <p className="mt-1 text-xs text-subtle">📅 {formatDate(resume.created_at)}</p>
              </div>
              <DeleteResumeButton resume={resume} />
            </div>
          ))}

          {resumes?.length === 0 && !showForm && (
            <div className="py-12 text-center">
              <FileText className="mx-auto mb-4 size-16 text-input" aria-hidden />
              <p className="text-muted-foreground">Nenhum currículo cadastrado ainda.</p>
              <Button variant="link" onClick={() => setShowForm(true)} className="mt-2">
                Cadastrar meu primeiro currículo →
              </Button>
            </div>
          )}
        </div>
      </Card>
    </div>
  );
}

export default function ResumePage() {
  return (
    <AuthGuard role="candidate">
      <ResumeManager />
    </AuthGuard>
  );
}
