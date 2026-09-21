import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { analyticsKeys } from '@/api/analytics';
import { api } from '@/lib/api-client';
import type { Application, ApplicationStatus, JobApplication, MyApplication } from '@/types';

export const applicationKeys = {
  all: ['applications'] as const,
  mine: ['applications', 'mine'] as const,
  byJob: (jobId: number) => ['applications', 'job', jobId] as const,
};

export function useMyApplications(enabled = true) {
  return useQuery({
    queryKey: applicationKeys.mine,
    queryFn: ({ signal }) => api.get<MyApplication[]>('/applications/my', { signal }),
    enabled,
    meta: { errorMessage: 'Erro ao carregar candidaturas' },
  });
}

export function useJobApplications(jobId: number | null) {
  return useQuery({
    queryKey: applicationKeys.byJob(jobId ?? 0),
    queryFn: ({ signal }) => api.get<JobApplication[]>(`/applications/job/${jobId}`, { signal }),
    enabled: jobId !== null,
    meta: { errorMessage: 'Erro ao carregar candidaturas da vaga' },
  });
}

export function useApply() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (data: { job_id: number; resume_id: number }) => api.post<Application>('/applications/', data),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: applicationKeys.mine }),
    meta: { successMessage: 'Candidatura enviada com sucesso!', errorMessage: 'Erro ao se candidatar' },
  });
}

export function useUpdateApplicationStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, status }: { id: number; status: ApplicationStatus; jobId: number }) =>
      api.put<{ message: string }>(`/applications/${id}/status`, undefined, { params: { status } }),
    onSuccess: (_data, { jobId }) => {
      void queryClient.invalidateQueries({ queryKey: applicationKeys.byJob(jobId) });
      void queryClient.invalidateQueries({ queryKey: analyticsKeys.all });
    },
    meta: { successMessage: 'Status atualizado!', errorMessage: 'Erro ao atualizar status' },
  });
}
