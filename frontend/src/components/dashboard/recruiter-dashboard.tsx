'use client';

import { Award, BarChart3, Briefcase, Calendar, Eye, PieChart as PieChartIcon, PlusCircle, TrendingUp, UserCheck, Users } from 'lucide-react';
import Link from 'next/link';
import { Area, AreaChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';

import { useRecruiterAnalytics } from '@/api/analytics';
import { ApplicationStatusBadge } from '@/components/common/status-badge';
import { ScoreCircle } from '@/components/common/score-circle';
import { Spinner } from '@/components/common/spinner';
import { StatCard } from '@/components/common/stat-card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { Progress } from '@/components/ui/progress';

// Cores do gráfico de status (aprovados, em análise, pendentes, recusados).
const STATUS_COLORS = ['#4ADE80', '#D9846C', '#D9B84A', '#F87171'];
const TOOLTIP_STYLE = { backgroundColor: '#16141B', borderRadius: '2px', border: '1px solid #2A2732', color: '#F4EFE6' };
const MEDALS = ['🥇', '🥈', '🥉'];

export function RecruiterDashboard() {
  const { data: analytics, isPending } = useRecruiterAnalytics();

  if (isPending) return <Spinner />;

  const breakdown = analytics?.status_breakdown;
  const trendData = (analytics?.applications_trend_7d ?? []).map((point) => ({
    date: new Date(`${point.date}T00:00:00`).toLocaleDateString('pt-BR', { weekday: 'short' }),
    applications: point.count,
  }));

  const statusData = [
    { name: 'Aprovados', value: breakdown?.accepted ?? 0 },
    { name: 'Em Análise', value: breakdown?.reviewed ?? 0 },
    { name: 'Pendentes', value: breakdown?.pending ?? 0 },
    { name: 'Recusados', value: breakdown?.rejected ?? 0 },
  ];
  // A cor acompanha o status mesmo depois de filtrar as fatias vazias.
  const visibleStatus = statusData.map((item, index) => ({ ...item, color: STATUS_COLORS[index] })).filter((item) => item.value > 0);

  const jobRanking = (analytics?.top_jobs ?? []).slice(0, 3);
  const maxApplications = Math.max(...jobRanking.map((job) => job.applications), 1);
  const topCandidates = (analytics?.top_candidates ?? []).slice(0, 3);
  const activeJobs = (analytics?.jobs ?? []).filter((job) => job.is_active);

  return (
    <div className="mx-auto max-w-7xl px-4 py-6">
      <div className="mb-6 flex items-center justify-between">
        <div>
          <h1 className="font-display text-3xl font-normal">Dashboard</h1>
          <p className="text-sm text-muted-foreground">Visão geral da sua plataforma</p>
        </div>
        <div className="flex items-center gap-2 text-sm text-muted-foreground">
          <Calendar className="size-4" aria-hidden />
          <span>{new Date().toLocaleDateString('pt-BR')}</span>
        </div>
      </div>

      <div className="mb-6 grid grid-cols-2 gap-4 md:grid-cols-4">
        <StatCard label="Vagas" value={analytics?.active_jobs ?? 0} sub={`${analytics?.active_jobs ?? 0} ativas`} icon={Briefcase} tone="gold" />
        <StatCard label="Candidaturas" value={analytics?.total_applications ?? 0} sub="total recebidas" icon={Users} tone="green" />
        <StatCard label="Aprovação" value={`${analytics?.approval_rate ?? 0}%`} sub="dos candidatos" icon={Award} tone="terracotta" />
        <StatCard label="Score Médio" value={`${analytics?.avg_compatibility_score ?? 0}%`} sub="dos candidatos" icon={TrendingUp} tone="blue" />
      </div>

      <div className="mb-6 grid gap-6 lg:grid-cols-2">
        <Card>
          <div className="flex items-center gap-2">
            <BarChart3 className="size-5 text-primary" aria-hidden />
            <h2 className="font-sans text-base font-semibold">Candidaturas por Período</h2>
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
              <Tooltip contentStyle={TOOLTIP_STYLE} />
              <Area type="monotone" dataKey="applications" name="Candidaturas" stroke="#D9B84A" strokeWidth={2} fill="url(#colorApps)" />
            </AreaChart>
          </ResponsiveContainer>
        </Card>

        <Card>
          <div className="flex items-center gap-2">
            <PieChartIcon className="size-5 text-info" aria-hidden />
            <h2 className="font-sans text-base font-semibold">Distribuição de Status</h2>
          </div>
          {visibleStatus.length > 0 ? (
            <>
              <ResponsiveContainer width="100%" height={280}>
                <PieChart>
                  <Pie
                    data={visibleStatus}
                    cx="50%"
                    cy="50%"
                    innerRadius={60}
                    outerRadius={80}
                    paddingAngle={4}
                    dataKey="value"
                    stroke="none"
                    label={({ name, percent }) => `${name}: ${((percent ?? 0) * 100).toFixed(0)}%`}
                  >
                    {visibleStatus.map((item) => (
                      <Cell key={item.name} fill={item.color} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={TOOLTIP_STYLE} itemStyle={{ color: '#F4EFE6' }} />
                </PieChart>
              </ResponsiveContainer>
              <ul className="flex flex-wrap justify-center gap-6">
                {visibleStatus.map((item) => (
                  <li key={item.name} className="flex items-center gap-2 text-sm">
                    <span className="size-3 rounded-full" style={{ backgroundColor: item.color }} aria-hidden />
                    {item.name}: {item.value}
                  </li>
                ))}
              </ul>
            </>
          ) : (
            <div className="flex h-[280px] items-center justify-center text-muted-foreground">Nenhuma candidatura com status definido</div>
          )}
        </Card>
      </div>

      <Card className="mb-6">
        <div className="flex items-center gap-2">
          <Award className="size-5 text-warning" aria-hidden />
          <h2 className="font-sans text-base font-semibold">Top 3 Vagas</h2>
        </div>
        <ul className="space-y-3">
          {jobRanking.map((job, index) => (
            <li key={job.job_id} className="flex items-center justify-between rounded-sm bg-secondary p-3 transition-colors hover:bg-input">
              <div className="flex items-center gap-3">
                <span className="text-2xl" aria-hidden>
                  {MEDALS[index]}
                </span>
                <div>
                  <p className="font-medium">{job.title}</p>
                  <p className="text-xs text-muted-foreground">{job.company}</p>
                </div>
              </div>
              <div className="flex items-center gap-3">
                <Progress value={(job.applications / maxApplications) * 100} className="w-32" aria-label={`${job.applications} candidaturas`} />
                <span className="text-sm font-medium">{job.applications} candidaturas</span>
              </div>
            </li>
          ))}
          {jobRanking.length === 0 && <li className="py-4 text-center text-muted-foreground">Nenhuma vaga com candidaturas</li>}
        </ul>
      </Card>

      <Card className="mb-6">
        <div className="flex items-center gap-2">
          <UserCheck className="size-5 text-success" aria-hidden />
          <h2 className="font-sans text-base font-semibold">Melhores Candidatos</h2>
        </div>
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
          {topCandidates.map((candidate) => (
            <div key={candidate.application_id} className="flex flex-col items-center gap-2 rounded-sm bg-secondary p-4 text-center transition-colors hover:bg-input">
              <ScoreCircle score={candidate.compatibility_score} className="size-16 text-base" />
              <p className="font-medium">{candidate.candidate_name}</p>
              <ApplicationStatusBadge status={candidate.status} />
            </div>
          ))}
          {topCandidates.length === 0 && <p className="col-span-3 py-4 text-center text-muted-foreground">Nenhum candidato ainda</p>}
        </div>
      </Card>

      <Card>
        <div className="flex items-center justify-between">
          <div>
            <h2 className="font-sans text-base font-semibold">Vagas Ativas</h2>
            <p className="text-xs text-muted-foreground">Vagas que estão recebendo candidaturas</p>
          </div>
          <Button asChild size="sm">
            <Link href="/post-job">
              <PlusCircle /> Nova Vaga
            </Link>
          </Button>
        </div>
        <ul>
          {activeJobs.map((job) => (
            <li key={job.job_id} className="-mx-4 flex items-center justify-between rounded-sm border-b px-4 py-3 transition-colors last:border-0 hover:bg-secondary">
              <div>
                <p className="font-medium">{job.title}</p>
                <p className="text-xs text-muted-foreground">{job.company}</p>
              </div>
              <div className="flex items-center gap-3">
                <Badge variant="default">{job.applications} candidaturas</Badge>
                <Button asChild size="sm">
                  <Link href={`/applications?jobId=${job.job_id}`}>
                    <Eye /> Ver
                  </Link>
                </Button>
              </div>
            </li>
          ))}
        </ul>
        {activeJobs.length === 0 && (
          <div className="py-8 text-center">
            <Briefcase className="mx-auto mb-2 size-12 text-input" aria-hidden />
            <p className="text-muted-foreground">Nenhuma vaga ativa</p>
            <Link href="/post-job" className="text-sm text-accent-foreground hover:underline">
              Criar primeira vaga →
            </Link>
          </div>
        )}
      </Card>
    </div>
  );
}
