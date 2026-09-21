import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { analyticsKeys } from '@/api/analytics';
import { api } from '@/lib/api-client';
import type { Job, JobInput } from '@/types';

export const jobKeys = {
  all: ['jobs'] as const,
  list: ['jobs', 'list'] as const,
  recruiter: ['jobs', 'recruiter'] as const,
};

export function useJobs() {
  return useQuery({
    queryKey: jobKeys.list,
    queryFn: ({ signal }) => api.get<Job[]>('/jobs/', { signal }),
    meta: { errorMessage: 'Erro ao carregar vagas' },
  });
}

export function useRecruiterJobs(enabled = true) {
  return useQuery({
    queryKey: jobKeys.recruiter,
    queryFn: ({ signal }) => api.get<Job[]>('/jobs/recruiter', { signal }),
    enabled,
    meta: { errorMessage: 'Erro ao carregar suas vagas' },
  });
}

export function useCreateJob() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (data: JobInput) => api.post<Job>('/jobs/', data),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: jobKeys.all });
      void queryClient.invalidateQueries({ queryKey: analyticsKeys.all });
    },
    meta: { successMessage: 'Vaga publicada com sucesso!', errorMessage: 'Erro ao publicar vaga' },
  });
}

export function useSetJobActive() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, isActive }: { id: number; isActive: boolean }) =>
      api.put<{ message: string }>(`/jobs/${id}`, undefined, { params: { is_active: isActive ? 1 : 0 } }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: jobKeys.all });
      void queryClient.invalidateQueries({ queryKey: analyticsKeys.all });
    },
    meta: { errorMessage: 'Erro ao atualizar a vaga' },
  });
}
