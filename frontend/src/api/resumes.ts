import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api } from '@/lib/api-client';
import type { Resume } from '@/types';

export const resumeKeys = {
  all: ['resumes'] as const,
  list: ['resumes', 'list'] as const,
  detail: (id: number) => ['resumes', 'detail', id] as const,
};

export function useResumes(enabled = true) {
  return useQuery({
    queryKey: resumeKeys.list,
    queryFn: ({ signal }) => api.get<Resume[]>('/resumes/', { signal }),
    enabled,
    meta: { errorMessage: 'Erro ao carregar currículos' },
  });
}

/** Currículo por id (o recrutador só acessa quem se candidatou a uma vaga dele). */
export function useResume(id: number | null) {
  return useQuery({
    queryKey: resumeKeys.detail(id ?? 0),
    queryFn: ({ signal }) => api.get<Resume>(`/resumes/${id}`, { signal }),
    enabled: id !== null,
    meta: { errorMessage: 'Erro ao carregar o currículo' },
  });
}

export function useCreateResume() {
  const queryClient = useQueryClient();
  return useMutation({
    // multipart/form-data: title, skills, experience, education e o arquivo (opcional)
    mutationFn: (data: FormData) => api.post<Resume>('/resumes/', data),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: resumeKeys.all }),
    meta: { successMessage: 'Currículo salvo com sucesso!', errorMessage: 'Erro ao salvar currículo' },
  });
}

export function useDeleteResume() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => api.delete<{ message: string }>(`/resumes/${id}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: resumeKeys.all }),
    meta: { successMessage: 'Currículo excluído.', errorMessage: 'Erro ao excluir currículo' },
  });
}
