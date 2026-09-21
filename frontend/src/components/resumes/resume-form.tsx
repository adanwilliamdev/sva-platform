'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { CheckCircle, Loader2, Save, Upload, X } from 'lucide-react';
import { useState, type ChangeEvent } from 'react';
import { useForm } from 'react-hook-form';
import { toast } from 'sonner';

import { useCreateResume } from '@/api/resumes';
import { FormField } from '@/components/common/form-field';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { linesToJsonList, toJsonList } from '@/lib/format';
import { resumeSchema, type ResumeValues } from '@/lib/schemas';
import { cn } from '@/lib/utils';

const MAX_FILE_BYTES = 5 * 1024 * 1024; // mesmo limite padrão do backend (MAX_UPLOAD_SIZE_MB)
const ALLOWED_EXTENSIONS = ['.pdf', '.docx'];

interface ResumeFormProps {
  onClose: () => void;
}

export function ResumeForm({ onClose }: ResumeFormProps) {
  const [file, setFile] = useState<File | null>(null);
  const createResume = useCreateResume();

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<ResumeValues>({
    resolver: zodResolver(resumeSchema),
    defaultValues: { title: '', skills: '', experience: '', education: '' },
  });

  const onFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const selected = event.target.files?.[0];
    if (!selected) return;
    // Valida pela extensão: alguns sistemas enviam MIME vazio para .docx.
    if (!ALLOWED_EXTENSIONS.some((ext) => selected.name.toLowerCase().endsWith(ext))) {
      toast.error('Apenas arquivos PDF e DOCX são permitidos');
      event.target.value = '';
      return;
    }
    if (selected.size > MAX_FILE_BYTES) {
      toast.error('Arquivo muito grande. Máximo 5MB');
      event.target.value = '';
      return;
    }
    setFile(selected);
  };

  const onSubmit = (values: ResumeValues) => {
    const body = new FormData();
    body.append('title', values.title.trim());
    const skills = toJsonList(values.skills);
    const experience = linesToJsonList(values.experience);
    const education = linesToJsonList(values.education);
    if (skills) body.append('skills', skills);
    if (experience) body.append('experience', experience);
    if (education) body.append('education', education);
    if (file) body.append('file', file);

    createResume.mutate(body, { onSuccess: onClose });
  };

  return (
    <div className="mb-6 rounded-md border bg-secondary/40 p-6">
      <div className="mb-4 flex items-center justify-between">
        <h2 className="font-sans text-lg font-semibold">Novo Currículo</h2>
        <button type="button" onClick={onClose} aria-label="Fechar formulário" className="text-subtle transition-colors hover:text-foreground">
          <X className="size-5" />
        </button>
      </div>

      <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
        <FormField label="Título *" htmlFor="title" error={errors.title?.message}>
          <Input id="title" placeholder="Ex: Desenvolvedor Full Stack - 2024" aria-invalid={!!errors.title} {...register('title')} />
        </FormField>

        <div className="space-y-2">
          <span className="text-sm leading-none font-semibold">Upload do Currículo (PDF/DOCX)</span>
          <input id="file-upload" type="file" accept=".pdf,.docx" onChange={onFileChange} className="peer sr-only" />
          <label
            htmlFor="file-upload"
            className={cn(
              'flex cursor-pointer flex-col items-center rounded-sm border-2 border-dashed p-6 text-center transition-colors hover:border-primary/60',
              'peer-focus-visible:ring-2 peer-focus-visible:ring-ring/50',
            )}
          >
            <Upload className="mb-2 size-10 text-subtle" aria-hidden />
            <p className="text-muted-foreground">Clique para fazer upload</p>
            <p className="mt-1 text-xs text-subtle">PDF ou DOCX (máx. 5MB) — o texto é extraído para calcular a compatibilidade</p>
          </label>
          {file && (
            <p className="flex items-center gap-2 text-sm text-success">
              <CheckCircle className="size-4" aria-hidden /> {file.name}
            </p>
          )}
        </div>

        <FormField label="Habilidades (separadas por vírgula)" htmlFor="skills">
          <Input id="skills" placeholder="Python, React, SQL, Git" {...register('skills')} />
        </FormField>

        <FormField label="Experiência (uma por linha)" htmlFor="experience">
          <Textarea id="experience" rows={4} {...register('experience')} />
        </FormField>

        <FormField label="Formação (uma por linha)" htmlFor="education">
          <Textarea id="education" rows={3} {...register('education')} />
        </FormField>

        <Button type="submit" className="w-full" disabled={createResume.isPending}>
          {createResume.isPending ? (
            <>
              <Loader2 className="animate-spin" /> Enviando...
            </>
          ) : (
            <>
              <Save /> Salvar Currículo
            </>
          )}
        </Button>
      </form>
    </div>
  );
}
