import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api } from '@/lib/api-client';
import type { Interview, InterviewInput, InterviewStatus } from '@/types';

export const interviewKeys = { all: ['interviews'] as const, mine: ['interviews', 'mine'] as const };

export function useMyInterviews(enabled = true) {
  return useQuery({
    queryKey: interviewKeys.mine,
    queryFn: ({ signal }) => api.get<Interview[]>('/interviews/my', { signal }),
    enabled,
    meta: { errorMessage: 'Erro ao carregar entrevistas' },
  });
}

export function useScheduleInterview() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (data: InterviewInput) => api.post<Interview>('/interviews/', data),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: interviewKeys.all }),
    meta: { successMessage: 'Entrevista agendada! O candidato será notificado.', errorMessage: 'Erro ao agendar entrevista' },
  });
}

export function useUpdateInterview() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...data }: { id: number; status?: InterviewStatus } & Partial<Omit<InterviewInput, 'application_id'>>) =>
      api.put<Interview>(`/interviews/${id}`, data),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: interviewKeys.all }),
    meta: { successMessage: 'Entrevista atualizada.', errorMessage: 'Erro ao atualizar entrevista' },
  });
}

export function useCancelInterview() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => api.delete<{ message: string }>(`/interviews/${id}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: interviewKeys.all }),
    meta: { successMessage: 'Entrevista cancelada.', errorMessage: 'Erro ao cancelar entrevista' },
  });
}
