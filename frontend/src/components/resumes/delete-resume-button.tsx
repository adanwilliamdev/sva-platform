'use client';

import { Trash2 } from 'lucide-react';

import { useDeleteResume } from '@/api/resumes';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog';
import { Button } from '@/components/ui/button';
import type { Resume } from '@/types';

export function DeleteResumeButton({ resume }: { resume: Resume }) {
  const deleteResume = useDeleteResume();

  return (
    <AlertDialog>
      <AlertDialogTrigger asChild>
        <Button variant="ghost" size="icon" aria-label={`Excluir currículo ${resume.title}`} className="text-destructive hover:bg-destructive/10 hover:text-destructive">
          <Trash2 />
        </Button>
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>Excluir currículo?</AlertDialogTitle>
          <AlertDialogDescription>
            &ldquo;{resume.title}&rdquo; será removido definitivamente. Currículos já usados em candidaturas não podem ser excluídos.
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>Cancelar</AlertDialogCancel>
          <AlertDialogAction onClick={() => deleteResume.mutate(resume.id)}>Excluir</AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
