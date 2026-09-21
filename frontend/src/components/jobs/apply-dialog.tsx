'use client';

import { FileText, Loader2, Send } from 'lucide-react';
import { useState } from 'react';

import { useApply } from '@/api/applications';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import type { Job, Resume } from '@/types';

interface ApplyDialogProps {
  job: Job | null;
  resumes: Resume[];
  onOpenChange: (open: boolean) => void;
}

/** Escolha do currículo + confirmação (evita candidaturas acidentais). */
export function ApplyDialog({ job, resumes, onOpenChange }: ApplyDialogProps) {
  return (
    <Dialog open={job !== null} onOpenChange={onOpenChange}>
      <DialogContent>
        {/* Remontado a cada vaga: o currículo escolhido começa sempre no primeiro. */}
        {job && <ApplyForm key={job.id} job={job} resumes={resumes} onDone={() => onOpenChange(false)} />}
      </DialogContent>
    </Dialog>
  );
}

function ApplyForm({ job, resumes, onDone }: { job: Job; resumes: Resume[]; onDone: () => void }) {
  const [resumeId, setResumeId] = useState(String(resumes[0]?.id ?? ''));
  const apply = useApply();

  return (
    <>
      <DialogHeader>
        <DialogTitle>Candidatar-se</DialogTitle>
        <DialogDescription>
          {job.title} • {job.company}
        </DialogDescription>
      </DialogHeader>

      <div className="space-y-2">
        <Label htmlFor="resume">Currículo que será enviado</Label>
        <Select value={resumeId} onValueChange={setResumeId}>
          <SelectTrigger id="resume">
            <SelectValue placeholder="Escolha um currículo" />
          </SelectTrigger>
          <SelectContent>
            {resumes.map((resume) => (
              <SelectItem key={resume.id} value={String(resume.id)}>
                <FileText className="size-4" aria-hidden /> {resume.title}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        <p className="text-xs text-subtle">O recrutador verá este currículo e o seu score de compatibilidade com a vaga.</p>
      </div>

      <DialogFooter>
        <Button variant="ghost" onClick={onDone}>
          Cancelar
        </Button>
        <Button
          disabled={!resumeId || apply.isPending}
          onClick={() => apply.mutate({ job_id: job.id, resume_id: Number(resumeId) }, { onSuccess: onDone })}
        >
          {apply.isPending ? <Loader2 className="animate-spin" /> : <Send />}
          Enviar candidatura
        </Button>
      </DialogFooter>
    </>
  );
}
