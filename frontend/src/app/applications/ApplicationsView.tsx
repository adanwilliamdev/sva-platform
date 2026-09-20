'use client';

import {
  ArrowLeft,
  Briefcase,
  CalendarClock,
  CheckCircle,
  Clock,
  Eye,
  FileText,
  MessageCircle,
  X,
  XCircle,
  type LucideIcon,
} from 'lucide-react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { toast } from 'react-toastify';
import PrivateRoute from '@/components/common/PrivateRoute';
import Spinner from '@/components/common/Spinner';
import { useAuth } from '@/context/AuthContext';
import { getErrorMessage } from '@/lib/errors';
import { applicationsAPI } from '@/services/applications';
import { chatAPI } from '@/services/chat';
import { interviewsAPI } from '@/services/interviews';
import { jobsAPI } from '@/services/jobs';
import { resumesAPI } from '@/services/resumes';
import type { Application, ApplicationStatus, Resume } from '@/types';

/** Linha da lista: candidaturas do recrutador trazem candidate_name; as do candidato trazem job_title. */
type ApplicationRow = Application & { candidate_name?: string; job_title?: string };

interface StatusInfo {
  text: string;
  icon: LucideIcon;
  color: string;
}

const STATUS_MAP: Record<ApplicationStatus, StatusInfo> = {
  pending: { text: 'Pendente', icon: Clock, color: 'bg-yellow-100 text-yellow-700' },
  reviewed: { text: 'Em Análise', icon: Eye, color: 'bg-blue-100 text-blue-700' },
  accepted: { text: 'Aprovado', icon: CheckCircle, color: 'bg-green-100 text-green-700' },
  rejected: { text: 'Recusado', icon: XCircle, color: 'bg-red-100 text-red-700' },
};

const STATUS_LABELS: Record<ApplicationStatus, string> = {
  pending: 'Pendente',
  reviewed: 'Em análise',
  accepted: 'Aprovado',
  rejected: 'Recusado',
};

const getScoreColor = (score: number) => {
  if (score >= 80) return 'bg-green-500';
  if (score >= 60) return 'bg-blue-500';
  if (score >= 40) return 'bg-yellow-500';
  return 'bg-red-500';
};

/** Campos guardados como lista JSON (ou texto puro) → lista de strings. */
function toList(value: string): string[] | null {
  try {
    const parsed: unknown = JSON.parse(value);
    return Array.isArray(parsed) ? parsed.map(String) : null;
  } catch {
    return null;
  }
}

function formatResume(resume: Resume): string {
  let content = '';
  if (resume.skills) {
    const list = toList(resume.skills);
    content += `📌 Habilidades: ${list ? list.join(', ') : resume.skills}\n\n`;
  }
  if (resume.experience) {
    const list = toList(resume.experience);
    content += `💼 Experiência:${list ? `\n${list.map((e) => `  • ${e}`).join('\n')}` : ` ${resume.experience}`}\n\n`;
  }
  if (resume.education) {
    const list = toList(resume.education);
    content += `🎓 Formação:${list ? `\n${list.map((e) => `  • ${e}`).join('\n')}` : ` ${resume.education}`}\n\n`;
  }
  if (resume.raw_text) {
    content += `📄 Texto completo:\n${resume.raw_text.substring(0, 1000)}${resume.raw_text.length > 1000 ? '...' : ''}`;
  }
  return content;
}

const emptyInterviewForm = { scheduled_at: '', location: '', notes: '' };

function Applications() {
  const searchParams = useSearchParams();
  const router = useRouter();
  const { isRecruiter } = useAuth();

  const [applications, setApplications] = useState<ApplicationRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [jobTitle, setJobTitle] = useState('');
  const [jobId, setJobId] = useState<number | null>(null);

  const [showResumeModal, setShowResumeModal] = useState(false);
  const [selectedResume, setSelectedResume] = useState<(Resume & { candidate_name?: string }) | null>(null);
  const [resumeContent, setResumeContent] = useState('');
  const [loadingResume, setLoadingResume] = useState(false);

  const [interviewModalApp, setInterviewModalApp] = useState<ApplicationRow | null>(null);
  const [interviewForm, setInterviewForm] = useState(emptyInterviewForm);
  const [schedulingInterview, setSchedulingInterview] = useState(false);

  const jobIdParam = searchParams.get('jobId');

  const fetchApplications = useCallback(
    async (id: number | null) => {
      setLoading(true);
      try {
        if (isRecruiter && id) {
          // Recrutador: candidaturas de uma vaga específica
          const [appsRes, jobsRes] = await Promise.all([applicationsAPI.getByJob(id), jobsAPI.getRecruiterJobs()]);
          setApplications(appsRes.data);
          setJobTitle(jobsRes.data.find((j) => j.id === id)?.title ?? `Vaga #${id}`);
        } else {
          // Candidato: todas as candidaturas do usuário
          const response = await applicationsAPI.getMy();
          setApplications(response.data);
          setJobTitle('Minhas Candidaturas');
        }
      } catch {
        toast.error('Erro ao carregar candidaturas');
        setApplications([]);
      } finally {
        setLoading(false);
      }
    },
    [isRecruiter],
  );

  useEffect(() => {
    const load = async () => {
      if (jobIdParam) {
        const id = Number.parseInt(jobIdParam, 10);
        setJobId(id);
        await fetchApplications(id);
      } else if (isRecruiter) {
        // Recrutador sem jobId: usa a primeira vaga ativa
        try {
          const { data } = await jobsAPI.getRecruiterJobs();
          const activeJob = data.find((j) => j.is_active === 1);
          if (activeJob) {
            setJobId(activeJob.id);
            setJobTitle(activeJob.title);
            await fetchApplications(activeJob.id);
          } else {
            setLoading(false);
          }
        } catch {
          setLoading(false);
        }
      } else {
        setJobId(null);
        await fetchApplications(null);
      }
    };
    void load();
  }, [jobIdParam, isRecruiter, fetchApplications]);

  const handleStatusChange = async (applicationId: number, newStatus: ApplicationStatus) => {
    try {
      await applicationsAPI.updateStatus(applicationId, newStatus);
      toast.success(`Status atualizado para ${STATUS_LABELS[newStatus]}`);
      await fetchApplications(jobId);
    } catch {
      toast.error('Erro ao atualizar status');
    }
  };

  const handleViewResume = async (resumeId: number, candidateName?: string) => {
    setShowResumeModal(true);
    setLoadingResume(true);
    try {
      const { data } = await resumesAPI.getById(resumeId);
      setSelectedResume({ ...data, candidate_name: candidateName });
      setResumeContent(formatResume(data));
    } catch {
      toast.error('Erro ao carregar currículo');
    } finally {
      setLoadingResume(false);
    }
  };

  const openInterviewModal = (app: ApplicationRow) => {
    setInterviewForm(emptyInterviewForm);
    setInterviewModalApp(app);
  };

  const handleScheduleInterview = async (e: FormEvent) => {
    e.preventDefault();
    if (!interviewModalApp) return;
    if (!interviewForm.scheduled_at) {
      toast.error('Escolha data e horário da entrevista');
      return;
    }
    setSchedulingInterview(true);
    try {
      await interviewsAPI.schedule({
        application_id: interviewModalApp.id,
        scheduled_at: new Date(interviewForm.scheduled_at).toISOString(),
        location: interviewForm.location || null,
        notes: interviewForm.notes || null,
      });
      toast.success('📅 Entrevista agendada! O candidato foi notificado.');
      setInterviewModalApp(null);
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao agendar entrevista'));
    } finally {
      setSchedulingInterview(false);
    }
  };

  const handleStartChat = async (candidateId: number) => {
    if (!jobId) return;
    try {
      await chatAPI.startConversation(jobId, candidateId);
      toast.success('💬 Chat iniciado! Abra o widget de mensagens para conversar.');
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao iniciar chat'));
    }
  };

  const handleCloseJob = async () => {
    if (!jobId) {
      toast.error('ID da vaga não encontrado');
      return;
    }
    if (!window.confirm('⚠️ Tem certeza que deseja encerrar esta vaga?')) return;

    try {
      await jobsAPI.updateStatus(jobId, 0);
      toast.success('✅ Vaga encerrada com sucesso!');
      setTimeout(() => router.push('/dashboard'), 1500);
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao encerrar vaga'));
    }
  };

  if (loading) return <Spinner />;

  return (
    <div className="max-w-6xl mx-auto px-4 py-8">
      <div className="flex items-center justify-between mb-6">
        <div className="flex items-center gap-4">
          <Link href="/dashboard" className="flex items-center gap-2 text-slate-600 hover:text-slate-900 transition">
            <ArrowLeft className="w-4 h-4" /> Voltar
          </Link>
          <div>
            <h1 className="font-display text-3xl font-normal text-slate-900">
              {isRecruiter ? `Candidaturas - ${jobTitle}` : jobTitle || 'Minhas Candidaturas'}
            </h1>
            <p className="text-slate-500 text-sm">{applications.length} candidatura(s) encontrada(s)</p>
          </div>
        </div>
        {isRecruiter && jobId && (
          <button
            onClick={() => void handleCloseJob()}
            className="flex items-center gap-2 px-4 py-2 bg-red-500 text-white rounded hover:bg-red-600 transition shadow-sm"
          >
            <X className="w-4 h-4" /> Encerrar Vaga
          </button>
        )}
      </div>

      {applications.length === 0 ? (
        <div className="bg-[#16141B] rounded border border-slate-200 p-12 text-center">
          <Briefcase className="w-16 h-16 text-slate-300 mx-auto mb-4" />
          <p className="text-slate-500 text-lg">Nenhuma candidatura encontrada</p>
          <p className="text-slate-400 text-sm">
            {isRecruiter ? 'Esta vaga ainda não recebeu candidaturas.' : 'Você ainda não se candidatou a nenhuma vaga.'}
          </p>
          <Link href={isRecruiter ? '/post-job' : '/jobs'} className="mt-4 inline-block btn-primary">
            {isRecruiter ? 'Publicar Nova Vaga' : 'Buscar Vagas'}
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          {applications.map((app) => {
            const status = STATUS_MAP[app.status] ?? STATUS_MAP.pending;
            const StatusIcon = status.icon;
            const score = app.compatibility_score ?? 0;
            const displayTitle = isRecruiter
              ? app.candidate_name || `Candidato #${app.candidate_id}`
              : app.job_title || `Vaga #${app.job_id}`;

            return (
              <div key={app.id} className="bg-[#16141B] rounded border border-slate-200 p-6 hover:shadow-lg transition">
                <div className="flex flex-col md:flex-row justify-between gap-4">
                  <div className="flex-1">
                    <div className="flex items-center gap-3 mb-3 flex-wrap">
                      <h3 className="font-semibold text-slate-900">{displayTitle}</h3>
                      <span className={`px-3 py-1 rounded-full text-xs font-medium ${status.color} flex items-center gap-1`}>
                        <StatusIcon className="w-3 h-3" /> {status.text}
                      </span>
                      {isRecruiter && app.status === 'pending' && (
                        <span className="text-xs bg-yellow-100 text-yellow-700 px-2 py-0.5 rounded-full">Novo</span>
                      )}
                    </div>

                    <div className="flex items-center gap-4">
                      <div className={`w-16 h-16 rounded-full ${getScoreColor(score)} flex items-center justify-center text-white font-bold text-lg shadow-sm`}>
                        {score}%
                      </div>
                      <div>
                        <p className="text-sm text-slate-500">Score de Compatibilidade</p>
                        <div className="w-48 h-2 bg-slate-200 rounded-full mt-1 overflow-hidden">
                          <div className="h-full rounded-full bg-gradient-to-r from-blue-500 to-teal-500" style={{ width: `${score}%` }} />
                        </div>
                      </div>
                    </div>

                    <p className="text-xs text-slate-400 mt-3">📅 {new Date(app.applied_at).toLocaleDateString('pt-BR')}</p>
                  </div>

                  <div className="flex flex-wrap gap-2 items-center">
                    {isRecruiter && (
                      <>
                        <button
                          onClick={() => void handleViewResume(app.resume_id, app.candidate_name)}
                          className="flex items-center gap-1 px-3 py-2 bg-purple-600 text-white rounded-sm text-sm hover:bg-purple-700 transition"
                        >
                          <FileText className="w-4 h-4" /> Currículo
                        </button>
                        <button
                          onClick={() => void handleStartChat(app.candidate_id)}
                          className="flex items-center gap-1 px-3 py-2 bg-green-600 text-white rounded-sm text-sm hover:bg-green-700 transition"
                        >
                          <MessageCircle className="w-4 h-4" /> Chat
                        </button>
                      </>
                    )}

                    {isRecruiter && app.status === 'pending' && (
                      <>
                        <button onClick={() => void handleStatusChange(app.id, 'reviewed')} className="px-3 py-2 bg-blue-600 text-white rounded-sm text-sm hover:bg-blue-700">
                          Analisar
                        </button>
                        <button onClick={() => void handleStatusChange(app.id, 'rejected')} className="px-3 py-2 bg-red-500 text-white rounded-sm text-sm hover:bg-red-600">
                          Recusar
                        </button>
                      </>
                    )}

                    {isRecruiter && app.status === 'reviewed' && (
                      <>
                        <button onClick={() => void handleStatusChange(app.id, 'accepted')} className="px-3 py-2 bg-green-500 text-white rounded-sm text-sm hover:bg-green-600">
                          Aprovar
                        </button>
                        <button onClick={() => void handleStatusChange(app.id, 'rejected')} className="px-3 py-2 bg-red-500 text-white rounded-sm text-sm hover:bg-red-600">
                          Recusar
                        </button>
                      </>
                    )}

                    {isRecruiter && (app.status === 'reviewed' || app.status === 'accepted') && (
                      <button
                        onClick={() => openInterviewModal(app)}
                        className="flex items-center gap-1 px-3 py-2 bg-teal-600 text-white rounded-sm text-sm hover:bg-teal-700 transition"
                      >
                        <CalendarClock className="w-4 h-4" /> Agendar Entrevista
                      </button>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {showResumeModal && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-[#16141B] rounded max-w-2xl w-full max-h-[80vh] overflow-hidden shadow-2xl">
            <div className="flex justify-between items-center p-4 border-b border-slate-200">
              <h2 className="text-xl font-bold text-slate-900">📄 Currículo - {selectedResume?.candidate_name}</h2>
              <button onClick={() => setShowResumeModal(false)} aria-label="Fechar" className="text-slate-400 hover:text-slate-600">
                <X className="w-6 h-6" />
              </button>
            </div>
            <div className="p-4 overflow-y-auto max-h-[60vh]">
              {loadingResume ? (
                <Spinner />
              ) : (
                <div>
                  <div className="mb-4">
                    <p className="text-sm text-slate-500">Título</p>
                    <p className="font-medium text-slate-900">{selectedResume?.title}</p>
                  </div>
                  <div className="mb-4">
                    <p className="text-sm text-slate-500">Arquivo</p>
                    <p className="text-sm text-slate-600">{selectedResume?.file_name || 'Não informado'}</p>
                  </div>
                  <div className="mb-4">
                    <p className="text-sm text-slate-500">Conteúdo</p>
                    <div className="mt-2 p-4 bg-slate-50 rounded-sm whitespace-pre-wrap text-sm text-slate-700 max-h-96 overflow-y-auto border border-slate-200">
                      {resumeContent || 'Nenhum conteúdo disponível'}
                    </div>
                  </div>
                </div>
              )}
            </div>
            <div className="p-4 border-t border-slate-200 flex justify-end">
              <button onClick={() => setShowResumeModal(false)} className="px-4 py-2 bg-slate-200 text-slate-700 rounded-sm hover:bg-slate-300 transition">
                Fechar
              </button>
            </div>
          </div>
        </div>
      )}

      {interviewModalApp && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-[#16141B] rounded max-w-md w-full shadow-2xl">
            <div className="flex justify-between items-center p-4 border-b border-slate-200">
              <h2 className="text-lg font-bold text-slate-900">
                📅 Agendar Entrevista - {interviewModalApp.candidate_name || `Candidato #${interviewModalApp.candidate_id}`}
              </h2>
              <button onClick={() => setInterviewModalApp(null)} aria-label="Fechar" className="text-slate-400 hover:text-slate-600">
                <X className="w-6 h-6" />
              </button>
            </div>
            <form onSubmit={(e) => void handleScheduleInterview(e)} className="p-4 space-y-4">
              <div>
                <label className="block text-sm text-slate-600 mb-1">Data e horário *</label>
                <input
                  type="datetime-local"
                  required
                  value={interviewForm.scheduled_at}
                  onChange={(e) => setInterviewForm({ ...interviewForm, scheduled_at: e.target.value })}
                  className="w-full border border-slate-300 rounded-sm px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-sm text-slate-600 mb-1">Local ou link da videochamada</label>
                <input
                  type="text"
                  placeholder="https://meet.google.com/... ou endereço"
                  value={interviewForm.location}
                  onChange={(e) => setInterviewForm({ ...interviewForm, location: e.target.value })}
                  className="w-full border border-slate-300 rounded-sm px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-sm text-slate-600 mb-1">Observações</label>
                <textarea
                  rows={3}
                  value={interviewForm.notes}
                  onChange={(e) => setInterviewForm({ ...interviewForm, notes: e.target.value })}
                  className="w-full border border-slate-300 rounded-sm px-3 py-2 text-sm"
                />
              </div>
              <div className="flex justify-end gap-2 pt-2">
                <button type="button" onClick={() => setInterviewModalApp(null)} className="px-4 py-2 bg-slate-200 text-slate-700 rounded-sm hover:bg-slate-300 transition">
                  Cancelar
                </button>
                <button type="submit" disabled={schedulingInterview} className="px-4 py-2 bg-teal-600 text-white rounded-sm hover:bg-teal-700 transition disabled:opacity-50">
                  {schedulingInterview ? 'Agendando...' : 'Confirmar Agendamento'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

export default function ApplicationsView() {
  return (
    <PrivateRoute>
      <Applications />
    </PrivateRoute>
  );
}
