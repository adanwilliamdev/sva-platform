import type { Resume } from '@/types';
import api from './api';

export const resumesAPI = {
  /** multipart/form-data: title, skills, experience, education e o arquivo (opcional) */
  create: (data: FormData) => api.post<Resume>('/resumes/', data),
  getAll: () => api.get<Resume[]>('/resumes/'),
  getById: (id: number) => api.get<Resume>(`/resumes/${id}`),
  delete: (id: number) => api.delete<{ message: string }>(`/resumes/${id}`),
};
