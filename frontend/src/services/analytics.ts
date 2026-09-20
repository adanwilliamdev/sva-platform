import type { RecruiterAnalytics } from '@/types';
import api from './api';

export const analyticsAPI = {
  getRecruiterAnalytics: () => api.get<RecruiterAnalytics>('/analytics/recruiter'),
};
