'use client';

import { CheckCircle, FileText, Plus, Save, Trash2, Upload, X } from 'lucide-react';
import { useCallback, useEffect, useState, type ChangeEvent, type FormEvent } from 'react';
import { toast } from 'react-toastify';
import PrivateRoute from '@/components/common/PrivateRoute';
import Spinner from '@/components/common/Spinner';
import { getErrorMessage } from '@/lib/errors';
import { resumesAPI } from '@/services/resumes';
import type { Resume } from '@/types';

const ALLOWED_TYPES = [
  'application/pdf',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
];
const MAX_SIZE = 5 * 1024 * 1024;

interface FormState {
  title: string;
  skills: string;
  experience: string;
  education: string;
  file: File | null;
}

const emptyForm: FormState = { title: '', skills: '', experience: '', education: '', file: null };

function ResumeManager() {
  const [resumes, setResumes] = useState<Resume[]>([]);
  const [loading, setLoading] = useState(true);
  const [showForm, setShowForm] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [formData, setFormData] = useState<FormState>(emptyForm);

  const fetchResumes = useCallback(async () => {
    try {
      const response = await resumesAPI.getAll();
      setResumes(response.data);
    } catch {
      toast.error('Erro ao carregar currículos');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void fetchResumes();
  }, [fetchResumes]);

  const handleDelete = async (id: number) => {
    if (!window.confirm('Tem certeza que deseja excluir este currículo?')) return;
    try {
      await resumesAPI.delete(id);
      toast.success('Currículo excluído com sucesso!');
      await fetchResumes();
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao excluir currículo'));
    }
  };

  const handleFileChange = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!ALLOWED_TYPES.includes(file.type)) {
      toast.error('Apenas arquivos PDF e DOCX são permitidos');
      return;
    }
    if (file.size > MAX_SIZE) {
      toast.error('Arquivo muito grande. Máximo 5MB');
      return;
    }
    setFormData({ ...formData, file });
  };

  const handleChange = (e: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
    setFormData({ ...formData, [e.target.name]: e.target.value });
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setUploading(true);

    const body = new FormData();
    body.append('title', formData.title);
    if (formData.skills) body.append('skills', JSON.stringify(formData.skills.split(',').map((s) => s.trim())));
    if (formData.experience) body.append('experience', JSON.stringify(formData.experience.split('\n').filter((x) => x.trim())));
    if (formData.education) body.append('education', JSON.stringify(formData.education.split('\n').filter((x) => x.trim())));
    if (formData.file) body.append('file', formData.file);

    try {
      await resumesAPI.create(body);
      toast.success('Currículo cadastrado com sucesso! 🎉');
      setShowForm(false);
      setFormData(emptyForm);
      await fetchResumes();
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao cadastrar currículo'));
    } finally {
      setUploading(false);
    }
  };

  if (loading) return <Spinner />;

  return (
    <div className="max-w-4xl mx-auto px-4 py-8">
      <div className="card">
        <div className="flex justify-between items-center mb-6">
          <div>
            <h1 className="font-display text-3xl font-normal text-slate-900">Meus Currículos</h1>
            <p className="text-slate-500 text-sm">Gerencie seus currículos cadastrados</p>
          </div>
          {!showForm && (
            <button
              onClick={() => setShowForm(true)}
              className="flex items-center gap-2 bg-blue-600 text-white px-4 py-2 rounded-sm hover:bg-blue-700 transition"
            >
              <Plus className="w-4 h-4" /> Novo
            </button>
          )}
        </div>

        {showForm && (
          <div className="mb-6 bg-slate-50 rounded p-6 border border-slate-200">
            <div className="flex justify-between items-center mb-4">
              <h2 className="text-lg font-semibold text-slate-900">Novo Currículo</h2>
              <button onClick={() => setShowForm(false)} aria-label="Fechar formulário" className="text-slate-400 hover:text-slate-600">
                <X className="w-5 h-5" />
              </button>
            </div>
            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label className="block text-sm font-medium text-slate-700 mb-2">Título *</label>
                <input type="text" name="title" required className="w-full px-4 py-2 border border-slate-200 rounded-sm focus:ring-2 focus:ring-blue-500" value={formData.title} onChange={handleChange} placeholder="Ex: Desenvolvedor Full Stack - 2024" />
              </div>

              <div>
                <label className="block text-sm font-medium text-slate-700 mb-2">Upload do Currículo (PDF/DOCX)</label>
                <div className="border-2 border-dashed border-slate-300 rounded-sm p-6 text-center hover:border-blue-400 transition">
                  <input type="file" accept=".pdf,.docx" onChange={handleFileChange} className="hidden" id="file-upload" />
                  <label htmlFor="file-upload" className="cursor-pointer flex flex-col items-center">
                    <Upload className="w-10 h-10 text-slate-400 mb-2" />
                    <p className="text-slate-600">Clique para fazer upload</p>
                    <p className="text-xs text-slate-400 mt-1">PDF ou DOCX (max. 5MB)</p>
                  </label>
                </div>
                {formData.file && (
                  <div className="mt-2 flex items-center gap-2 text-sm text-green-600">
                    <CheckCircle className="w-4 h-4" /> {formData.file.name}
                  </div>
                )}
              </div>

              <div>
                <label className="block text-sm font-medium text-slate-700 mb-2">Habilidades (separadas por vírgula)</label>
                <input type="text" name="skills" className="w-full px-4 py-2 border border-slate-200 rounded-sm" value={formData.skills} onChange={handleChange} placeholder="Python, React, SQL, Git" />
              </div>

              <div>
                <label className="block text-sm font-medium text-slate-700 mb-2">Experiência (uma por linha)</label>
                <textarea name="experience" rows={4} className="w-full px-4 py-2 border border-slate-200 rounded-sm" value={formData.experience} onChange={handleChange} />
              </div>

              <div>
                <label className="block text-sm font-medium text-slate-700 mb-2">Formação (uma por linha)</label>
                <textarea name="education" rows={3} className="w-full px-4 py-2 border border-slate-200 rounded-sm" value={formData.education} onChange={handleChange} />
              </div>

              <button type="submit" disabled={uploading} className="w-full btn-primary justify-center">
                {uploading ? (
                  <>
                    <div className="animate-spin rounded-full h-5 w-5 border-b-2 border-white" /> Enviando...
                  </>
                ) : (
                  <>
                    <Save className="w-4 h-4" /> Salvar Currículo
                  </>
                )}
              </button>
            </form>
          </div>
        )}

        <div className="space-y-4">
          {resumes.map((resume) => (
            <div key={resume.id} className="flex justify-between items-center p-4 bg-slate-50 rounded-sm border border-slate-200 hover:shadow-sm transition">
              <div>
                <div className="flex items-center gap-2">
                  <FileText className="w-5 h-5 text-blue-600" />
                  <h3 className="font-semibold text-slate-900">{resume.title}</h3>
                </div>
                {resume.file_name && <p className="text-xs text-slate-500 mt-1">📎 {resume.file_name}</p>}
                <p className="text-xs text-slate-400 mt-1">📅 {new Date(resume.created_at).toLocaleDateString('pt-BR')}</p>
              </div>
              <button
                onClick={() => void handleDelete(resume.id)}
                aria-label={`Excluir currículo ${resume.title}`}
                className="text-red-500 hover:text-red-600 transition p-2 hover:bg-red-50 rounded-sm"
              >
                <Trash2 className="w-5 h-5" />
              </button>
            </div>
          ))}
          {resumes.length === 0 && !showForm && (
            <div className="text-center py-12">
              <FileText className="w-16 h-16 text-slate-300 mx-auto mb-4" />
              <p className="text-slate-500">Nenhum currículo cadastrado ainda.</p>
              <button onClick={() => setShowForm(true)} className="mt-4 text-blue-600 hover:text-blue-700 font-medium">
                Cadastrar meu primeiro currículo →
              </button>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export default function ResumePage() {
  return (
    <PrivateRoute>
      <ResumeManager />
    </PrivateRoute>
  );
}
