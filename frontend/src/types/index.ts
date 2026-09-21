/** Contrato da API (JSON em snake_case), espelhando os schemas Pydantic do backend. */

export type UserType = 'candidate' | 'recruiter';
export type ApplicationStatus = 'pending' | 'reviewed' | 'accepted' | 'rejected';
export type InterviewStatus = 'scheduled' | 'completed' | 'cancelled';

export interface User {
  id: number;
  email: string;
  username: string;
  full_name: string;
  user_type: UserType;
  is_active: boolean;
  created_at: string;
}

export interface RegisterData {
  email: string;
  username: string;
  full_name: string;
  password: string;
  user_type: UserType;
}

export interface Job {
  id: number;
  recruiter_id: number;
  title: string;
  company: string;
  description: string;
  /** Lista JSON (`["a","b"]`) ou texto livre. */
  requirements: string | null;
  /** Lista JSON (`["Python","SQL"]`) ou CSV. */
  skills_required: string | null;
  location: string | null;
  salary_range: string | null;
  is_active: boolean;
  created_at: string;
}

export type JobInput = Pick<Job, 'title' | 'company' | 'description'> &
  Partial<Pick<Job, 'requirements' | 'skills_required' | 'location' | 'salary_range'>>;

export interface Resume {
  id: number;
  user_id: number;
  title: string;
  skills: string | null;
  experience: string | null;
  education: string | null;
  raw_text: string | null;
  file_name: string | null;
  created_at: string;
}

export interface Application {
  id: number;
  job_id: number;
  resume_id: number;
  candidate_id: number;
  status: ApplicationStatus;
  compatibility_score: number | null;
  applied_at: string;
}

/** Candidatura do candidato logado (GET /applications/my), já com dados da vaga. */
export interface MyApplication extends Application {
  job_title: string;
  job_company: string;
  job_location: string | null;
}

/** Candidatura vista pelo recrutador (GET /applications/job/:id). */
export interface JobApplication extends Application {
  candidate_name: string;
}

export interface Conversation {
  id: number;
  job_id: number;
  job_title: string | null;
  candidate_id: number;
  candidate_name: string | null;
  recruiter_id: number;
  recruiter_name: string | null;
  last_message: string | null;
  last_message_time: string | null;
  unread_count: number;
  created_at: string;
}

export interface Message {
  id: number;
  conversation_id: number;
  sender_id: number;
  message: string;
  is_read: boolean;
  created_at: string;
}

export interface Interview {
  id: number;
  application_id: number;
  job_id: number;
  candidate_id: number;
  recruiter_id: number;
  scheduled_at: string;
  location: string | null;
  notes: string | null;
  status: InterviewStatus;
  created_at: string;
  job_title: string | null;
  candidate_name: string | null;
}

export interface InterviewInput {
  application_id: number;
  scheduled_at: string;
  location?: string | null;
  notes?: string | null;
}

export interface JobSummary {
  job_id: number;
  title: string;
  company: string;
  is_active: boolean;
  applications: number;
  avg_score: number;
}

export interface TopCandidate {
  application_id: number;
  candidate_name: string;
  job_title: string | null;
  job_id: number;
  status: ApplicationStatus;
  compatibility_score: number;
}

export interface RecruiterAnalytics {
  total_jobs: number;
  active_jobs: number;
  total_applications: number;
  approval_rate: number;
  avg_compatibility_score: number;
  status_breakdown: Record<ApplicationStatus, number>;
  applications_trend_7d: Array<{ date: string; count: number }>;
  top_jobs: JobSummary[];
  top_candidates: TopCandidate[];
  jobs: JobSummary[];
}
