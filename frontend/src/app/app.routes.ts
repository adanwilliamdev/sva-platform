import { Routes } from '@angular/router';
import {
  ForgotPassword,
  Home,
  Profile,
  Recruiters,
  Register,
  ResetPassword,
  VerifyEmail,
} from './pages/account';
import { Applications, Received } from './pages/applications';
import { Chat } from './pages/chat';
import { Dashboard } from './pages/dashboard';
import { JobDetail, JobForm, Jobs } from './pages/jobs';
import { Login } from './pages/login';
import { ResumeDetail, Resumes } from './pages/resumes';
import { authGuard } from './session/auth.guard';

const logged = { canActivate: [authGuard] };
const candidate = { canActivate: [authGuard], data: { role: 'candidate' } };
const recruiter = { canActivate: [authGuard], data: { role: 'recruiter' } };

export const routes: Routes = [
  { path: '', component: Home },
  { path: 'login', component: Login },
  { path: 'register', component: Register },
  { path: 'forgot-password', component: ForgotPassword },
  { path: 'reset-password', component: ResetPassword },
  { path: 'verify-email', component: VerifyEmail },
  { path: 'jobs', component: Jobs },
  { path: 'jobs/:id', component: JobDetail },
  { path: 'jobs/:id/edit', component: JobForm, ...recruiter },
  { path: 'post-job', component: JobForm, ...recruiter },
  { path: 'resume', component: Resumes, ...candidate },
  { path: 'resumes/:id', component: ResumeDetail, ...logged },
  { path: 'dashboard', component: Dashboard, ...logged },
  { path: 'applications', component: Applications, ...candidate },
  { path: 'received', component: Received, ...recruiter },
  { path: 'chat', component: Chat, ...logged },
  { path: 'chat/:id', component: Chat, ...logged },
  { path: 'profile', component: Profile, ...logged },
  { path: 'admin/recruiters', component: Recruiters, ...logged },
  { path: '**', redirectTo: '' },
];
