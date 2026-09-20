'use client';

import { Briefcase, Building, DollarSign, MapPin } from 'lucide-react';
import Link from 'next/link';
import { useCallback, useEffect, useState } from 'react';
import { toast } from 'react-toastify';
import Spinner from '@/components/common/Spinner';
import { useAuth } from '@/context/AuthContext';
import { getErrorMessage } from '@/lib/errors';
import { applicationsAPI } from '@/services/applications';
import { jobsAPI } from '@/services/jobs';
import { resumesAPI } from '@/services/resumes';
import type { Job, Resume } from '@/types';

export default function JobsPage() {
  const [jobs, setJobs] = useState<Job[]>([]);
  const [resumes, setResumes] = useState<Resume[]>([]);
  const [loading, setLoading] = useState(true);
  const [applying, setApplying] = useState<number | null>(null);
  const { isCandidate, loading: authLoading } = useAuth();

  const fetchJobs = useCallback(async () => {
    try {
      const response = await jobsAPI.getAll();
      setJobs(response.data);
    } catch {
      toast.error('Erro ao carregar vagas');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void fetchJobs();
  }, [fetchJobs]);

  // Os currículos só existem para candidatos; espera a sessão ser restaurada
  useEffect(() => {
    if (authLoading || !isCandidate) return;
    resumesAPI
      .getAll()
      .then((response) => setResumes(response.data))
      .catch((error: unknown) => console.error('Erro ao carregar currículos:', error));
  }, [authLoading, isCandidate]);

  const handleApply = async (jobId: number, resumeId: number) => {
    setApplying(jobId);
    try {
      await applicationsAPI.apply({ job_id: jobId, resume_id: resumeId });
      toast.success('🎉 Candidatura realizada com sucesso!');
      await fetchJobs();
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao candidatar-se'));
    } finally {
      setApplying(null);
    }
  };

  if (loading) return <Spinner />;

  return (
    <div className="max-w-6xl mx-auto px-4 py-8">
      <div className="mb-8">
        <h1 className="font-display text-3xl font-normal text-slate-900">Vagas Disponíveis</h1>
        <p className="text-slate-500 text-sm">Encontre a oportunidade perfeita para você</p>
      </div>

      <div className="space-y-4">
        {jobs.map((job) => (
          <div key={job.id} className="bg-[#16141B] rounded border border-slate-200 p-6 hover:shadow-lg transition">
            <div className="flex flex-col lg:flex-row justify-between gap-4">
              <div className="flex-1">
                <div className="flex items-start justify-between mb-2">
                  <h2 className="text-xl font-bold text-slate-900">{job.title}</h2>
                  {job.is_active === 1 && <span className="badge badge-success text-xs whitespace-nowrap ml-2">Ativa</span>}
                </div>

                <div className="flex items-center gap-2 text-slate-500 mb-3">
                  <Building className="w-4 h-4" />
                  <span className="text-sm font-medium">{job.company}</span>
                </div>

                <div className="flex flex-wrap gap-4 text-sm text-slate-500 mb-4">
                  {job.location && (
                    <span className="flex items-center gap-1">
                      <MapPin className="w-4 h-4" /> {job.location}
                    </span>
                  )}
                  {job.salary_range && (
                    <span className="flex items-center gap-1">
                      <DollarSign className="w-4 h-4" /> {job.salary_range}
                    </span>
                  )}
                </div>

                <p className="text-slate-600 text-sm leading-relaxed line-clamp-2">{job.description}</p>
              </div>

              <div className="flex flex-col gap-2 min-w-[140px]">
                {isCandidate &&
                  (resumes.length > 0 ? (
                    <select
                      onChange={(e) => {
                        const resumeId = Number.parseInt(e.target.value, 10);
                        e.target.value = ''; // volta ao placeholder
                        void handleApply(job.id, resumeId);
                      }}
                      disabled={applying === job.id}
                      className="w-full px-4 py-2.5 border border-slate-200 rounded text-sm focus:ring-2 focus:ring-blue-500 focus:border-blue-500 bg-[#16141B] text-slate-700"
                      defaultValue=""
                    >
                      <option value="" disabled>
                        Candidatar-se
                      </option>
                      {resumes.map((resume) => (
                        <option key={resume.id} value={resume.id}>
                          📄 {resume.title}
                        </option>
                      ))}
                    </select>
                  ) : (
                    <Link
                      href="/resume"
                      className="w-full text-center px-4 py-2.5 bg-slate-100 text-slate-600 rounded text-sm hover:bg-slate-200 transition"
                    >
                      📄 Cadastrar Currículo
                    </Link>
                  ))}
              </div>
            </div>
          </div>
        ))}

        {jobs.length === 0 && (
          <div className="bg-[#16141B] rounded border border-slate-200 p-12 text-center">
            <Briefcase className="w-16 h-16 text-slate-300 mx-auto mb-4" />
            <p className="text-slate-500 text-lg">Nenhuma vaga disponível</p>
            <p className="text-slate-400 text-sm">Volte em breve para novas oportunidades!</p>
          </div>
        )}
      </div>
    </div>
  );
}
