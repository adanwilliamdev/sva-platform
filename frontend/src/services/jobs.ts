import type { Job, JobInput } from '@/types';
import api from './api';

export const jobsAPI = {
  getAll: () => api.get<Job[]>('/jobs/'),
  getById: (id: number) => api.get<Job>(`/jobs/${id}`),
  create: (data: JobInput) => api.post<Job>('/jobs/', data),
  /** isActive: 1 = reabrir, 0 = encerrar */
  updateStatus: (id: number, isActive: 0 | 1) =>
    api.put<{ message: string }>(`/jobs/${id}`, undefined, { params: { is_active: isActive } }),
  getRecruiterJobs: () => api.get<Job[]>('/jobs/recruiter'),
};
