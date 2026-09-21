import { useQuery } from '@tanstack/react-query';

import { api } from '@/lib/api-client';
import type { RecruiterAnalytics } from '@/types';

export const analyticsKeys = { all: ['analytics'] as const, recruiter: ['analytics', 'recruiter'] as const };

export function useRecruiterAnalytics(enabled = true) {
  return useQuery({
    queryKey: analyticsKeys.recruiter,
    queryFn: ({ signal }) => api.get<RecruiterAnalytics>('/analytics/recruiter', { signal }),
    enabled,
    meta: { errorMessage: 'Erro ao carregar métricas' },
  });
}
