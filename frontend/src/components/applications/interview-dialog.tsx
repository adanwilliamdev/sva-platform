'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { CalendarClock, Loader2 } from 'lucide-react';
import { useForm } from 'react-hook-form';

import { useScheduleInterview } from '@/api/interviews';
import { FormField } from '@/components/common/form-field';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { interviewSchema, type InterviewValues } from '@/lib/schemas';

interface InterviewDialogProps {
  /** Candidatura a agendar; `null` = fechado. */
  target: { applicationId: number; candidateName: string } | null;
  onOpenChange: (open: boolean) => void;
}

export function InterviewDialog({ target, onOpenChange }: InterviewDialogProps) {
  return (
    <Dialog open={target !== null} onOpenChange={onOpenChange}>
      <DialogContent>
        {/* `key`: o formulário começa limpo a cada candidato. */}
        {target && <InterviewForm key={target.applicationId} target={target} onDone={() => onOpenChange(false)} />}
      </DialogContent>
    </Dialog>
  );
}

function InterviewForm({ target, onDone }: { target: { applicationId: number; candidateName: string }; onDone: () => void }) {
  const schedule = useScheduleInterview();
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<InterviewValues>({
    resolver: zodResolver(interviewSchema),
    defaultValues: { scheduled_at: '', location: '', notes: '' },
  });

  const onSubmit = (values: InterviewValues) =>
    schedule.mutate(
      {
        application_id: target.applicationId,
        // datetime-local não tem fuso: o navegador interpreta como horário local e enviamos em UTC.
        scheduled_at: new Date(values.scheduled_at).toISOString(),
        location: values.location.trim() || null,
        notes: values.notes.trim() || null,
      },
      { onSuccess: onDone },
    );

  return (
    <>
      <DialogHeader>
        <DialogTitle className="flex items-center gap-2">
          <CalendarClock className="size-5 text-info" aria-hidden /> Agendar Entrevista
        </DialogTitle>
        <DialogDescription>{target.candidateName}</DialogDescription>
      </DialogHeader>

      <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
        <FormField label="Data e horário *" htmlFor="scheduled_at" error={errors.scheduled_at?.message}>
          <Input id="scheduled_at" type="datetime-local" aria-invalid={!!errors.scheduled_at} {...register('scheduled_at')} />
        </FormField>
        <FormField label="Local ou link da videochamada" htmlFor="location">
          <Input id="location" placeholder="https://meet.google.com/... ou endereço" {...register('location')} />
        </FormField>
        <FormField label="Observações" htmlFor="notes">
          <Textarea id="notes" rows={3} {...register('notes')} />
        </FormField>

        <DialogFooter>
          <Button type="button" variant="ghost" onClick={onDone}>
            Cancelar
          </Button>
          <Button type="submit" disabled={schedule.isPending}>
            {schedule.isPending && <Loader2 className="animate-spin" />}
            Confirmar Agendamento
          </Button>
        </DialogFooter>
      </form>
    </>
  );
}
