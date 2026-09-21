'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { Briefcase, Building2, DollarSign, FileText, List, Loader2, MapPin, Send, Tag, X } from 'lucide-react';
import { useRouter } from 'next/navigation';
import { useForm } from 'react-hook-form';

import { useCreateJob } from '@/api/jobs';
import { AuthGuard } from '@/components/common/auth-guard';
import { FormField } from '@/components/common/form-field';
import { IconInput } from '@/components/common/icon-input';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { Textarea } from '@/components/ui/textarea';
import { linesToJsonList, toJsonList } from '@/lib/format';
import { jobSchema, type JobValues } from '@/lib/schemas';

function PostJobForm() {
  const router = useRouter();
  const createJob = useCreateJob();

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<JobValues>({
    resolver: zodResolver(jobSchema),
    defaultValues: { title: '', company: '', location: '', salary_range: '', description: '', requirements: '', skills_required: '' },
  });

  const onSubmit = (values: JobValues) => {
    createJob.mutate(
      {
        title: values.title,
        company: values.company,
        description: values.description,
        location: values.location.trim() || undefined,
        salary_range: values.salary_range.trim() || undefined,
        // A API guarda listas como JSON em texto: requisitos (um por linha) e habilidades (CSV).
        requirements: linesToJsonList(values.requirements),
        skills_required: toJsonList(values.skills_required),
      },
      { onSuccess: () => router.push('/dashboard') },
    );
  };

  return (
    <div className="mx-auto max-w-4xl px-4 py-8">
      <Card className="gap-6">
        <div className="flex items-center gap-3">
          <div className="flex size-12 items-center justify-center rounded-sm bg-brand">
            <Briefcase className="size-6 text-primary-foreground" aria-hidden />
          </div>
          <div>
            <h1 className="font-display text-3xl font-normal">Publicar Nova Vaga</h1>
            <p className="text-sm text-muted-foreground">Preencha os dados para criar uma nova oportunidade</p>
          </div>
        </div>

        <form onSubmit={handleSubmit(onSubmit)} className="space-y-6" noValidate>
          <div className="grid gap-6 md:grid-cols-2">
            <div className="md:col-span-2">
              <FormField label="Título da Vaga *" htmlFor="title" error={errors.title?.message}>
                <IconInput id="title" icon={Briefcase} placeholder="Ex: Desenvolvedor Full Stack" aria-invalid={!!errors.title} {...register('title')} />
              </FormField>
            </div>

            <div className="md:col-span-2">
              <FormField label="Empresa *" htmlFor="company" error={errors.company?.message}>
                <IconInput id="company" icon={Building2} placeholder="Nome da empresa" aria-invalid={!!errors.company} {...register('company')} />
              </FormField>
            </div>

            <FormField label="Localização" htmlFor="location">
              <IconInput id="location" icon={MapPin} placeholder="São Paulo, SP ou Remoto" {...register('location')} />
            </FormField>

            <FormField label="Faixa Salarial" htmlFor="salary_range">
              <IconInput id="salary_range" icon={DollarSign} placeholder="R$ 5.000 - R$ 8.000" {...register('salary_range')} />
            </FormField>

            <div className="md:col-span-2">
              <FormField label="Descrição da Vaga *" htmlFor="description" error={errors.description?.message}>
                <div className="relative">
                  <FileText className="pointer-events-none absolute top-3 left-3 size-4 text-subtle" aria-hidden />
                  <Textarea id="description" rows={5} className="pl-10" placeholder="Descreva as responsabilidades, atividades e benefícios..." aria-invalid={!!errors.description} {...register('description')} />
                </div>
              </FormField>
            </div>

            <div className="md:col-span-2">
              <FormField label="Requisitos (um por linha)" htmlFor="requirements">
                <div className="relative">
                  <List className="pointer-events-none absolute top-3 left-3 size-4 text-subtle" aria-hidden />
                  <Textarea id="requirements" rows={4} className="pl-10" placeholder={'Experiência com Python\nConhecimento em React\nInglês avançado'} {...register('requirements')} />
                </div>
              </FormField>
            </div>

            <div className="md:col-span-2">
              <FormField label="Habilidades (separadas por vírgula)" htmlFor="skills_required" hint="Usadas no cálculo de compatibilidade com os currículos.">
                <IconInput id="skills_required" icon={Tag} placeholder="Python, React, SQL, Docker" {...register('skills_required')} />
              </FormField>
            </div>
          </div>

          <div className="flex gap-3 border-t pt-4">
            <Button type="button" variant="outline" className="flex-1" onClick={() => router.push('/dashboard')}>
              <X /> Cancelar
            </Button>
            <Button type="submit" className="flex-1" disabled={createJob.isPending}>
              {createJob.isPending ? <Loader2 className="animate-spin" /> : <Send />}
              Publicar Vaga
            </Button>
          </div>
        </form>
      </Card>
    </div>
  );
}

export default function PostJobPage() {
  return (
    <AuthGuard role="recruiter">
      <PostJobForm />
    </AuthGuard>
  );
}
