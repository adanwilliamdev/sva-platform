import type { Interview, InterviewInput, InterviewStatus } from '@/types';
import api from './api';

export const interviewsAPI = {
  schedule: (data: InterviewInput) => api.post<Interview>('/interviews/', data),
  getMy: () => api.get<Interview[]>('/interviews/my'),
  update: (id: number, data: Partial<Omit<InterviewInput, 'application_id'>> & { status?: InterviewStatus }) =>
    api.put<Interview>(`/interviews/${id}`, data),
  cancel: (id: number) => api.delete<{ message: string }>(`/interviews/${id}`),
};
