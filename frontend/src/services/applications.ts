import type { Application, ApplicationStatus, JobApplication, MyApplication } from '@/types';
import api from './api';

export const applicationsAPI = {
  apply: (data: { job_id: number; resume_id: number }) => api.post<Application>('/applications/', data),
  // A API já devolve título/empresa/local da vaga (antes eram N requisições extras)
  getMy: () => api.get<MyApplication[]>('/applications/my'),
  getByJob: (jobId: number) => api.get<JobApplication[]>(`/applications/job/${jobId}`),
  updateStatus: (applicationId: number, status: ApplicationStatus) =>
    api.put<{ message: string }>(`/applications/${applicationId}/status`, undefined, { params: { status } }),
};
