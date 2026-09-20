'use client';

import { Calendar, CalendarClock, ClipboardList, FileText, Star, TrendingUp, type LucideIcon } from 'lucide-react';
import Link from 'next/link';
import { useEffect, useState } from 'react';
import Spinner from '@/components/common/Spinner';
import { useAuth } from '@/context/AuthContext';
import { applicationsAPI } from '@/services/applications';
import { interviewsAPI } from '@/services/interviews';
import { resumesAPI } from '@/services/resumes';
import type { ApplicationStatus, Interview, MyApplication, Resume } from '@/types';

interface StatCard {
  title: string;
  value: number | string;
  icon: LucideIcon;
  color: string;
  link?: string;
  linkText?: string;
}

const STATUS_TEXT: Record<ApplicationStatus, string> = {
  accepted: 'Aprovado',
  rejected: 'Recusado',
  reviewed: 'Em análise',
  pending: 'Pendente',
};

const STATUS_COLOR: Record<ApplicationStatus, string> = {
  accepted: 'bg-green-100 text-green-700',
  rejected: 'bg-red-100 text-red-700',
  reviewed: 'bg-blue-100 text-blue-700',
  pending: 'bg-yellow-100 text-yellow-700',
};

export default function DashboardCandidato() {
  const { user } = useAuth();
  const [resumes, setResumes] = useState<Resume[]>([]);
  const [applications, setApplications] = useState<MyApplication[]>([]);
  const [interviews, setInterviews] = useState<Interview[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const fetchData = async () => {
      try {
        const [resumesRes, appsRes, interviewsRes] = await Promise.all([
          resumesAPI.getAll(),
          applicationsAPI.getMy(),
          interviewsAPI.getMy().catch(() => ({ data: [] as Interview[] })),
        ]);
        setResumes(resumesRes.data);
        setApplications(appsRes.data);
        setInterviews(
          interviewsRes.data
            .filter((i) => i.status === 'scheduled')
            .sort((a, b) => new Date(a.scheduled_at).getTime() - new Date(b.scheduled_at).getTime()),
        );
      } catch (error) {
        console.error('❌ Erro:', error);
      } finally {
        setLoading(false);
      }
    };
    void fetchData();
  }, []);

  if (loading) {
    return (
      <div className="flex justify-center items-center h-64">
        <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-blue-600" />
        <p className="ml-3 text-slate-500">Carregando...</p>
      </div>
    );
  }

  const scores = applications.map((a) => a.compatibility_score ?? 0);
  const avgScore = scores.length ? Math.round(scores.reduce((a, b) => a + b, 0) / scores.length) : 0;
  const bestScore = scores.length ? Math.max(...scores) : 0;

  const stats: StatCard[] = [
    { title: 'Currículos', value: resumes.length, icon: FileText, color: 'bg-blue-50 text-blue-600', link: '/resume', linkText: 'Gerenciar' },
    { title: 'Candidaturas', value: applications.length, icon: ClipboardList, color: 'bg-emerald-50 text-emerald-600', link: '/applications', linkText: 'Ver todas' },
    { title: 'Score Médio', value: `${avgScore}%`, icon: TrendingUp, color: 'bg-purple-50 text-purple-600' },
    { title: 'Melhor Score', value: `${bestScore}%`, icon: Star, color: 'bg-orange-50 text-orange-600' },
  ];

  return (
    <div className="max-w-6xl mx-auto px-4 py-6">
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="font-display text-3xl font-normal text-slate-900">Olá, {user?.full_name?.split(' ')[0] || 'Candidato'}</h1>
          <p className="text-slate-500 text-sm">Acompanhe suas candidaturas</p>
        </div>
        <div className="flex items-center gap-2 text-sm text-slate-500">
          <Calendar className="w-4 h-4" />
          <span>{new Date().toLocaleDateString('pt-BR')}</span>
        </div>
      </div>

      <div className="grid grid-cols-2 md:grid-cols-4 gap-4 mb-6">
        {stats.map((stat) => (
          <div key={stat.title} className="bg-[#16141B] rounded p-5 border border-slate-200 shadow-sm hover:shadow-md transition">
            <div className="flex items-center justify-between">
              <div>
                <p className="text-sm text-slate-500 font-medium">{stat.title}</p>
                <p className="text-3xl font-bold text-slate-900 mt-1">{stat.value}</p>
              </div>
              <div className={`w-12 h-12 rounded ${stat.color} flex items-center justify-center`}>
                <stat.icon className="w-6 h-6" />
              </div>
            </div>
            {stat.link && (
              <Link href={stat.link} className="text-xs text-blue-600 hover:underline mt-2 inline-block">
                {stat.linkText} →
              </Link>
            )}
          </div>
        ))}
      </div>

      {interviews.length > 0 && (
        <div className="bg-[#16141B] rounded p-6 border border-slate-200 shadow-sm mb-6">
          <div className="flex items-center gap-2 mb-4">
            <CalendarClock className="w-5 h-5 text-teal-600" />
            <h3 className="font-semibold text-slate-900">📅 Próximas Entrevistas</h3>
          </div>
          <div className="space-y-3">
            {interviews.map((interview) => (
              <div key={interview.id} className="flex justify-between items-center p-3 bg-teal-50 rounded">
                <div>
                  <p className="font-medium text-slate-900">{interview.job_title || `Vaga #${interview.job_id}`}</p>
                  <p className="text-xs text-slate-500">
                    {new Date(interview.scheduled_at).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })}
                    {interview.location ? ` • ${interview.location}` : ''}
                  </p>
                </div>
                <span className="px-2 py-1 rounded-full text-xs font-medium bg-teal-100 text-teal-700">Agendada</span>
              </div>
            ))}
          </div>
        </div>
      )}

      {applications.length > 0 ? (
        <div className="bg-[#16141B] rounded p-6 border border-slate-200 shadow-sm">
          <div className="flex justify-between items-center mb-4">
            <div>
              <h3 className="font-semibold text-slate-900">📋 Últimas Candidaturas</h3>
              <p className="text-xs text-slate-500">Suas candidaturas mais recentes</p>
            </div>
            <Link href="/applications" className="text-sm text-blue-600 hover:underline font-medium">
              Ver todas →
            </Link>
          </div>
          <div className="space-y-3">
            {applications.slice(0, 5).map((app) => (
              <div key={app.id} className="flex justify-between items-center p-3 bg-slate-50 rounded hover:bg-slate-100 transition">
                <div>
                  <p className="font-medium text-slate-900">{app.job_title || `Vaga #${app.job_id}`}</p>
                  <p className="text-xs text-slate-500">{new Date(app.applied_at).toLocaleDateString('pt-BR')}</p>
                </div>
                <div className="flex items-center gap-3">
                  <span className="text-sm font-bold text-blue-600">{app.compatibility_score ?? 0}%</span>
                  <span className={`px-2 py-1 rounded-full text-xs font-medium ${STATUS_COLOR[app.status] ?? STATUS_COLOR.pending}`}>
                    {STATUS_TEXT[app.status] ?? app.status}
                  </span>
                </div>
              </div>
            ))}
          </div>
        </div>
      ) : (
        <div className="bg-[#16141B] rounded p-12 text-center border border-slate-200">
          <ClipboardList className="w-16 h-16 text-slate-300 mx-auto mb-4" />
          <p className="text-slate-500 text-lg">Nenhuma candidatura ainda</p>
          <p className="text-slate-400 text-sm">Comece a buscar vagas agora!</p>
          <Link href="/jobs" className="mt-4 inline-block btn-primary">
            🔍 Buscar Vagas
          </Link>
        </div>
      )}

      <div className="flex flex-col sm:flex-row gap-3 mt-6">
        <Link href="/jobs" className="btn-primary justify-center">
          🔍 Buscar Vagas
        </Link>
        <Link href="/resume" className="btn-outline justify-center">
          📄 Atualizar Currículo
        </Link>
      </div>
    </div>
  );
}
