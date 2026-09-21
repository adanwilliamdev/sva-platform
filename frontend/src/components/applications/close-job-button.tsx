'use client';

import { X } from 'lucide-react';
import { useRouter } from 'next/navigation';

import { useSetJobActive } from '@/api/jobs';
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
import { toast } from 'sonner';

export function CloseJobButton({ jobId }: { jobId: number }) {
  const router = useRouter();
  const setActive = useSetJobActive();

  const close = () =>
    setActive.mutate(
      { id: jobId, isActive: false },
      {
        onSuccess: () => {
          toast.success('✅ Vaga encerrada com sucesso!');
          router.push('/dashboard');
        },
      },
    );

  return (
    <AlertDialog>
      <AlertDialogTrigger asChild>
        <Button variant="destructive">
          <X /> Encerrar Vaga
        </Button>
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>Encerrar esta vaga?</AlertDialogTitle>
          <AlertDialogDescription>
            A vaga deixa de aparecer na listagem e não recebe novas candidaturas. As candidaturas existentes são mantidas e você pode reabri-la depois.
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>Cancelar</AlertDialogCancel>
          <AlertDialogAction onClick={close}>Encerrar vaga</AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
