'use client';

import { useResume } from '@/api/resumes';
import { Spinner } from '@/components/common/spinner';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { parseList } from '@/lib/format';

const RAW_TEXT_PREVIEW_CHARS = 1000;

/** Experiência/formação vêm como lista JSON; se for texto livre, mostra como um único item. */
function asItems(value: string | null): string[] {
  if (!value) return [];
  try {
    const parsed: unknown = JSON.parse(value);
    if (Array.isArray(parsed)) return parsed.map(String).filter(Boolean);
  } catch {
    /* texto livre */
  }
  return [value];
}

interface ResumeDialogProps {
  resumeId: number | null;
  candidateName?: string;
  onOpenChange: (open: boolean) => void;
}

export function ResumeDialog({ resumeId, candidateName, onOpenChange }: ResumeDialogProps) {
  const { data: resume, isPending } = useResume(resumeId);

  const skills = parseList(resume?.skills);
  const experience = asItems(resume?.experience ?? null);
  const education = asItems(resume?.education ?? null);
  const rawText = resume?.raw_text ?? '';

  return (
    <Dialog open={resumeId !== null} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>📄 Currículo{candidateName ? ` - ${candidateName}` : ''}</DialogTitle>
          <DialogDescription>{resume?.title ?? 'Carregando...'}</DialogDescription>
        </DialogHeader>

        {isPending ? (
          <Spinner />
        ) : resume ? (
          <div className="space-y-5 text-sm">
            <div>
              <p className="text-muted-foreground">Arquivo</p>
              <p>{resume.file_name ?? 'Não informado'}</p>
            </div>

            {skills.length > 0 && (
              <div>
                <p className="mb-2 text-muted-foreground">📌 Habilidades</p>
                <ul className="flex flex-wrap gap-2">
                  {skills.map((skill) => (
                    <li key={skill}>
                      <Badge variant="default" className="normal-case">
                        {skill}
                      </Badge>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            {experience.length > 0 && (
              <div>
                <p className="mb-2 text-muted-foreground">💼 Experiência</p>
                <ul className="list-disc space-y-1 pl-5">
                  {experience.map((item) => (
                    <li key={item}>{item}</li>
                  ))}
                </ul>
              </div>
            )}

            {education.length > 0 && (
              <div>
                <p className="mb-2 text-muted-foreground">🎓 Formação</p>
                <ul className="list-disc space-y-1 pl-5">
                  {education.map((item) => (
                    <li key={item}>{item}</li>
                  ))}
                </ul>
              </div>
            )}

            <div>
              <p className="mb-2 text-muted-foreground">📄 Texto completo</p>
              <div className="max-h-72 overflow-y-auto rounded-sm border bg-secondary/40 p-4 whitespace-pre-wrap">
                {rawText ? `${rawText.slice(0, RAW_TEXT_PREVIEW_CHARS)}${rawText.length > RAW_TEXT_PREVIEW_CHARS ? '...' : ''}` : 'Nenhum conteúdo disponível'}
              </div>
            </div>
          </div>
        ) : (
          <p className="text-sm text-muted-foreground">Não foi possível carregar o currículo.</p>
        )}

        <DialogFooter>
          <Button variant="secondary" onClick={() => onOpenChange(false)}>
            Fechar
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
