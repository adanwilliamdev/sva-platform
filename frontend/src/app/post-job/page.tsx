'use client';

import { Briefcase, Building2, DollarSign, FileText, List, MapPin, Send, Tag, X } from 'lucide-react';
import { useRouter } from 'next/navigation';
import { useState, type ChangeEvent, type FormEvent } from 'react';
import { toast } from 'react-toastify';
import PrivateRoute from '@/components/common/PrivateRoute';
import { getErrorMessage } from '@/lib/errors';
import { jobsAPI } from '@/services/jobs';

const inputClass = 'w-full pl-10 pr-4 py-3 border border-slate-200 rounded-sm focus:ring-2 focus:ring-blue-500';
const iconClass = 'absolute left-3 top-1/2 transform -translate-y-1/2 w-4 h-4 text-slate-400';
const labelClass = 'block text-sm font-medium text-slate-700 mb-2';

function PostJobForm() {
  const router = useRouter();
  const [loading, setLoading] = useState(false);
  const [formData, setFormData] = useState({
    title: '',
    company: '',
    location: '',
    salary_range: '',
    description: '',
    requirements: '',
    skills_required: '',
  });

  const handleChange = (e: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
    setFormData({ ...formData, [e.target.name]: e.target.value });
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setLoading(true);

    const skills = formData.skills_required.split(',').map((s) => s.trim()).filter(Boolean);
    const requirements = formData.requirements.split('\n').filter((req) => req.trim());

    try {
      await jobsAPI.create({
        ...formData,
        skills_required: JSON.stringify(skills),
        requirements: JSON.stringify(requirements),
      });
      toast.success('Vaga publicada com sucesso! 🎉');
      router.push('/dashboard');
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao publicar vaga'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="max-w-4xl mx-auto px-4 py-8">
      <div className="card">
        <div className="flex items-center gap-3 mb-6">
          <div className="w-12 h-12 gradient-bg rounded flex items-center justify-center">
            <Briefcase className="w-6 h-6 text-[#0B0A0E]" />
          </div>
          <div>
            <h1 className="font-display text-3xl font-normal text-slate-900">Publicar Nova Vaga</h1>
            <p className="text-slate-500 text-sm">Preencha os dados para criar uma nova oportunidade</p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="space-y-6">
          <div className="grid md:grid-cols-2 gap-6">
            <div className="md:col-span-2">
              <label className={labelClass}>Título da Vaga *</label>
              <div className="relative">
                <Briefcase className={iconClass} />
                <input type="text" name="title" required className={inputClass} placeholder="Ex: Desenvolvedor Full Stack" value={formData.title} onChange={handleChange} />
              </div>
            </div>

            <div className="md:col-span-2">
              <label className={labelClass}>Empresa *</label>
              <div className="relative">
                <Building2 className={iconClass} />
                <input type="text" name="company" required className={inputClass} placeholder="Nome da empresa" value={formData.company} onChange={handleChange} />
              </div>
            </div>

            <div>
              <label className={labelClass}>Localização</label>
              <div className="relative">
                <MapPin className={iconClass} />
                <input type="text" name="location" className={inputClass} placeholder="São Paulo, SP ou Remoto" value={formData.location} onChange={handleChange} />
              </div>
            </div>

            <div>
              <label className={labelClass}>Faixa Salarial</label>
              <div className="relative">
                <DollarSign className={iconClass} />
                <input type="text" name="salary_range" className={inputClass} placeholder="R$ 5.000 - R$ 8.000" value={formData.salary_range} onChange={handleChange} />
              </div>
            </div>

            <div className="md:col-span-2">
              <label className={labelClass}>Descrição da Vaga *</label>
              <div className="relative">
                <FileText className="absolute left-3 top-3 w-4 h-4 text-slate-400" />
                <textarea name="description" required rows={5} className={inputClass} placeholder="Descreva as responsabilidades, atividades e benefícios..." value={formData.description} onChange={handleChange} />
              </div>
            </div>

            <div className="md:col-span-2">
              <label className={labelClass}>Requisitos (um por linha)</label>
              <div className="relative">
                <List className="absolute left-3 top-3 w-4 h-4 text-slate-400" />
                <textarea name="requirements" rows={4} className={inputClass} placeholder={'Experiência com Python\nConhecimento em React\nInglês avançado'} value={formData.requirements} onChange={handleChange} />
              </div>
            </div>

            <div className="md:col-span-2">
              <label className={labelClass}>Habilidades (separadas por vírgula)</label>
              <div className="relative">
                <Tag className={iconClass} />
                <input type="text" name="skills_required" className={inputClass} placeholder="Python, React, SQL, Docker" value={formData.skills_required} onChange={handleChange} />
              </div>
            </div>
          </div>

          <div className="flex gap-3 pt-4 border-t border-slate-200">
            <button
              type="button"
              onClick={() => router.push('/dashboard')}
              className="flex-1 flex items-center justify-center gap-2 px-4 py-3 border-2 border-slate-300 rounded-sm text-slate-700 font-medium hover:bg-slate-50 transition"
            >
              <X className="w-4 h-4" /> Cancelar
            </button>
            <button
              type="submit"
              disabled={loading}
              className="flex-1 flex items-center justify-center gap-2 px-4 py-3 gradient-bg text-[#0B0A0E] rounded-sm font-semibold hover:shadow-lg transition disabled:opacity-50"
            >
              {loading ? (
                <div className="animate-spin rounded-full h-5 w-5 border-b-2 border-white" />
              ) : (
                <>
                  <Send className="w-4 h-4" /> Publicar Vaga
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

export default function PostJobPage() {
  return (
    <PrivateRoute>
      <PostJobForm />
    </PrivateRoute>
  );
}
