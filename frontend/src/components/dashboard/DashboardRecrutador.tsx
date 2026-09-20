'use client';

import {
  Area,
  AreaChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Award, BarChart3, Briefcase, Calendar, Eye, PieChart as PieChartIcon, PlusCircle, TrendingUp, UserCheck, Users } from 'lucide-react';
import Link from 'next/link';
import { useEffect, useState } from 'react';
import Spinner from '@/components/common/Spinner';
import { analyticsAPI } from '@/services/analytics';
import type { RecruiterAnalytics } from '@/types';

const COLORS = ['#4ADE80', '#D9B84A', '#D9846C', '#F87171'];

const STATUS_LABEL: Record<string, string> = {
  accepted: '✅ Aprovado',
  rejected: '❌ Recusado',
  reviewed: '📝 Em análise',
  pending: '⏳ Pendente',
};

const STATUS_TEXT_COLOR: Record<string, string> = {
  accepted: 'text-emerald-600',
  rejected: 'text-red-600',
  reviewed: 'text-blue-600',
  pending: 'text-yellow-600',
};

export default function DashboardRecrutador() {
  const [analytics, setAnalytics] = useState<RecruiterAnalytics | null>(null);
  const [loading, setLoading] = useState(true);

  // Uma única chamada: o backend já devolve tudo agregado (stats, tendência de 7 dias,
  // ranking de vagas e melhores candidatos).
  useEffect(() => {
    analyticsAPI
      .getRecruiterAnalytics()
      .then((res) => setAnalytics(res.data))
      .catch((error: unknown) => console.error('Erro:', error))
      .finally(() => setLoading(false));
  }, []);

  if (loading) return <Spinner />;

  const breakdown = analytics?.status_breakdown;
  const stats = {
    activeJobs: analytics?.active_jobs ?? 0,
    totalApplications: analytics?.total_applications ?? 0,
    approvalRate: analytics?.approval_rate ?? 0,
    avgScore: analytics?.avg_compatibility_score ?? 0,
  };

  const trendData = (analytics?.applications_trend_7d ?? []).map((d) => ({
    date: new Date(`${d.date}T00:00:00`).toLocaleDateString('pt-BR', { weekday: 'short' }),
    applications: d.count,
  }));

  const statusData = [
    { name: 'Aprovados', value: breakdown?.accepted ?? 0 },
    { name: 'Em Análise', value: breakdown?.reviewed ?? 0 },
    { name: 'Pendentes', value: breakdown?.pending ?? 0 },
    { name: 'Recusados', value: breakdown?.rejected ?? 0 },
  ].filter((item) => item.value > 0);

  const jobRanking = (analytics?.top_jobs ?? []).slice(0, 3).map((j) => ({
    name: j.title,
    value: j.applications,
    company: j.company,
  }));
  const maxValue = Math.max(...jobRanking.map((j) => j.value), 1);
  const topCandidates = analytics?.top_candidates ?? [];
  const activeJobs = (analytics?.jobs ?? []).filter((j) => j.is_active === 1);

  const statCards = [
    { label: 'Vagas', value: stats.activeJobs, sub: `${stats.activeJobs} ativas`, subClass: 'text-emerald-600', icon: Briefcase, box: 'bg-blue-100', iconClass: 'text-blue-600' },
    { label: 'Candidaturas', value: stats.totalApplications, sub: 'total recebidas', subClass: 'text-slate-500', icon: Users, box: 'bg-emerald-100', iconClass: 'text-emerald-600' },
    { label: 'Aprovação', value: `${stats.approvalRate}%`, sub: 'dos candidatos', subClass: 'text-slate-500', icon: Award, box: 'bg-purple-100', iconClass: 'text-purple-600' },
    { label: 'Score Médio', value: `${stats.avgScore}%`, sub: 'dos candidatos', subClass: 'text-slate-500', icon: TrendingUp, box: 'bg-orange-100', iconClass: 'text-orange-600' },
  ];

  return (
    <div className="max-w-7xl mx-auto px-4 py-6">
      {/* Header */}
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="font-display text-3xl font-normal text-slate-900">Dashboard</h1>
          <p className="text-slate-500 text-sm">Visão geral da sua plataforma</p>
        </div>
        <div className="flex items-center gap-2 text-sm text-slate-500">
          <Calendar className="w-4 h-4" />
          <span>{new Date().toLocaleDateString('pt-BR')}</span>
        </div>
      </div>

      {/* Stats Cards */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-4 mb-6">
        {statCards.map((card) => (
          <div key={card.label} className="bg-[#16141B] rounded p-5 border border-slate-200 shadow-sm hover:shadow-md transition">
            <div className="flex items-center justify-between">
              <div>
                <p className="text-sm text-slate-500 font-medium">{card.label}</p>
                <p className="text-3xl font-bold text-slate-900 mt-1">{card.value}</p>
                <p className={`text-xs mt-1 ${card.subClass}`}>{card.sub}</p>
              </div>
              <div className={`w-12 h-12 rounded ${card.box} flex items-center justify-center`}>
                <card.icon className={`w-6 h-6 ${card.iconClass}`} />
              </div>
            </div>
          </div>
        ))}
      </div>

      {/* Gráficos */}
      <div className="grid lg:grid-cols-2 gap-6 mb-6">
        <div className="bg-[#16141B] rounded p-6 border border-slate-200 shadow-sm">
          <div className="flex items-center gap-2 mb-4">
            <BarChart3 className="w-5 h-5 text-blue-600" />
            <h3 className="font-semibold text-slate-900">📈 Candidaturas por Período</h3>
          </div>
          <ResponsiveContainer width="100%" height={280}>
            <AreaChart data={trendData}>
              <defs>
                <linearGradient id="colorApps" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor="#C9A227" stopOpacity={0.35} />
                  <stop offset="95%" stopColor="#C9A227" stopOpacity={0} />
                </linearGradient>
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke="#26232C" />
              <XAxis dataKey="date" stroke="#6B655A" fontSize={12} />
              <YAxis stroke="#6B655A" fontSize={12} allowDecimals={false} />
              <Tooltip contentStyle={{ backgroundColor: '#16141B', borderRadius: '2px', border: '1px solid #2A2732', color: '#F4EFE6' }} />
              <Area type="monotone" dataKey="applications" stroke="#D9B84A" strokeWidth={2} fill="url(#colorApps)" />
            </AreaChart>
          </ResponsiveContainer>
        </div>

        <div className="bg-[#16141B] rounded p-6 border border-slate-200 shadow-sm">
          <div className="flex items-center gap-2 mb-4">
            <PieChartIcon className="w-5 h-5 text-teal-600" />
            <h3 className="font-semibold text-slate-900">🎯 Distribuição de Status</h3>
          </div>
          {statusData.length > 0 ? (
            <>
              <ResponsiveContainer width="100%" height={280}>
                <PieChart>
                  <Pie
                    data={statusData}
                    cx="50%"
                    cy="50%"
                    innerRadius={60}
                    outerRadius={80}
                    paddingAngle={4}
                    dataKey="value"
                    label={({ name, percent }) => `${name}: ${((percent ?? 0) * 100).toFixed(0)}%`}
                  >
                    {statusData.map((entry, index) => (
                      <Cell key={entry.name} fill={COLORS[index % COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip />
                </PieChart>
              </ResponsiveContainer>
              {/* Legenda manual abaixo do gráfico */}
              <div className="flex justify-center gap-6 mt-4 flex-wrap">
                {statusData.map((item, index) => (
                  <div key={item.name} className="flex items-center gap-2">
                    <div className="w-3 h-3 rounded-full" style={{ backgroundColor: COLORS[index % COLORS.length] }} />
                    <span className="text-sm text-slate-700">
                      {item.name}: {item.value}
                    </span>
                  </div>
                ))}
              </div>
            </>
          ) : (
            <div className="flex items-center justify-center h-[280px] text-slate-500">Nenhuma candidatura com status definido</div>
          )}
        </div>
      </div>

      {/* Ranking TOP 3 */}
      <div className="bg-[#16141B] rounded p-6 border border-slate-200 shadow-sm mb-6">
        <div className="flex items-center gap-2 mb-4">
          <Award className="w-5 h-5 text-yellow-500" />
          <h3 className="font-semibold text-slate-900">🏆 Top 3 Vagas</h3>
        </div>
        <div className="space-y-3">
          {jobRanking.map((job, idx) => (
            <div key={`${job.name}-${idx}`} className="flex items-center justify-between p-3 bg-slate-50 rounded hover:bg-slate-100 transition">
              <div className="flex items-center gap-3">
                <span className="text-2xl">{['🥇', '🥈', '🥉'][idx] ?? `${idx + 1}º`}</span>
                <div>
                  <p className="font-medium text-slate-900">{job.name}</p>
                  <p className="text-xs text-slate-500">{job.company}</p>
                </div>
              </div>
              <div className="flex items-center gap-3">
                <div className="w-32 h-2 bg-slate-200 rounded-full overflow-hidden">
                  <div className="h-full bg-gradient-to-r from-blue-500 to-teal-500 rounded-full" style={{ width: `${(job.value / maxValue) * 100}%` }} />
                </div>
                <span className="text-sm font-medium text-slate-700">{job.value} candidaturas</span>
              </div>
            </div>
          ))}
          {jobRanking.length === 0 && <p className="text-center text-slate-500 py-4">Nenhuma vaga com candidaturas</p>}
        </div>
      </div>

      {/* Melhores Candidatos */}
      <div className="bg-[#16141B] rounded p-6 border border-slate-200 shadow-sm mb-6">
        <div className="flex items-center gap-2 mb-4">
          <UserCheck className="w-5 h-5 text-green-500" />
          <h3 className="font-semibold text-slate-900">⭐ Melhores Candidatos</h3>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          {topCandidates.slice(0, 3).map((app) => (
            <div key={app.application_id} className="p-4 bg-slate-50 rounded text-center hover:bg-slate-100 transition">
              <div
                className={`w-16 h-16 rounded-full mx-auto mb-3 flex items-center justify-center text-white font-bold text-lg ${
                  app.compatibility_score >= 80 ? 'bg-green-500' : app.compatibility_score >= 60 ? 'bg-blue-500' : 'bg-yellow-500'
                }`}
              >
                {app.compatibility_score || 0}%
              </div>
              <p className="font-medium text-slate-900">{app.candidate_name || 'Candidato'}</p>
              <p className={`text-sm mt-1 font-medium ${STATUS_TEXT_COLOR[app.status] ?? STATUS_TEXT_COLOR.pending}`}>
                {STATUS_LABEL[app.status] ?? STATUS_LABEL.pending}
              </p>
            </div>
          ))}
          {topCandidates.length === 0 && <p className="text-center text-slate-500 py-4 col-span-3">Nenhum candidato ainda</p>}
        </div>
      </div>

      {/* Vagas Ativas */}
      <div className="bg-[#16141B] rounded p-6 border border-slate-200 shadow-sm">
        <div className="flex justify-between items-center mb-4">
          <div>
            <h3 className="font-semibold text-slate-900">💼 Vagas Ativas</h3>
            <p className="text-xs text-slate-500">Vagas que estão recebendo candidaturas</p>
          </div>
          <Link href="/post-job" className="flex items-center gap-1 text-sm bg-blue-600 text-white px-4 py-2 rounded-sm hover:bg-blue-700 transition shadow-sm">
            <PlusCircle className="w-4 h-4" /> Nova Vaga
          </Link>
        </div>
        {activeJobs.map((job) => (
          <div key={job.job_id} className="flex justify-between items-center py-3 border-b border-slate-100 last:border-0 hover:bg-slate-50 -mx-4 px-4 rounded-sm transition">
            <div>
              <p className="font-medium text-slate-900">{job.title}</p>
              <p className="text-xs text-slate-500">{job.company}</p>
            </div>
            <div className="flex items-center gap-3">
              <span className="text-xs bg-blue-100 text-blue-700 px-2 py-1 rounded-full">{job.applications} candidaturas</span>
              <Link href={`/applications?jobId=${job.job_id}`} className="flex items-center gap-1 text-sm bg-blue-600 text-white px-3 py-1.5 rounded-sm hover:bg-blue-700 transition">
                <Eye className="w-4 h-4" /> Ver
              </Link>
            </div>
          </div>
        ))}
        {activeJobs.length === 0 && (
          <div className="text-center py-8">
            <Briefcase className="w-12 h-12 text-slate-300 mx-auto mb-2" />
            <p className="text-slate-500">Nenhuma vaga ativa</p>
            <Link href="/post-job" className="text-blue-600 text-sm hover:underline">
              Criar primeira vaga →
            </Link>
          </div>
        )}
      </div>
    </div>
  );
}
