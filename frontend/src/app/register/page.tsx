'use client';

import { Eye, EyeOff, Lock, Mail, User, UserPlus } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState, type ChangeEvent, type FormEvent } from 'react';
import { toast } from 'react-toastify';
import { useAuth } from '@/context/AuthContext';
import { getErrorMessage } from '@/lib/errors';
import type { RegisterData } from '@/types';

const inputClass = 'w-full pl-10 pr-4 py-3 border border-slate-200 rounded-sm focus:ring-2 focus:ring-blue-500';
const iconClass = 'absolute left-3 top-1/2 transform -translate-y-1/2 w-4 h-4 text-slate-400';

export default function RegisterPage() {
  const [formData, setFormData] = useState<RegisterData>({
    email: '',
    username: '',
    full_name: '',
    password: '',
    user_type: 'candidate',
  });
  const [loading, setLoading] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const { register } = useAuth();
  const router = useRouter();

  const handleChange = (e: ChangeEvent<HTMLInputElement | HTMLSelectElement>) => {
    setFormData({ ...formData, [e.target.name]: e.target.value });
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setLoading(true);
    try {
      await register(formData);
      toast.success('Cadastro realizado com sucesso! 🎉');
      router.push('/login');
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao cadastrar'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center px-4 py-8 bg-[#0B0A0E]">
      <div className="max-w-md w-full card p-8">
        <div className="flex justify-center mb-6">
          <div className="w-14 h-14 gradient-bg rounded-full flex items-center justify-center shadow-lg">
            <UserPlus className="w-8 h-8 text-[#0B0A0E]" />
          </div>
        </div>
        <h2 className="font-display text-3xl text-center text-slate-900">Criar conta</h2>
        <p className="text-center text-slate-500 text-sm mb-6">Comece sua jornada profissional</p>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">Nome Completo</label>
            <div className="relative">
              <User className={iconClass} />
              <input name="full_name" type="text" required className={inputClass} placeholder="Seu nome completo" value={formData.full_name} onChange={handleChange} />
            </div>
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">Email</label>
            <div className="relative">
              <Mail className={iconClass} />
              <input name="email" type="email" required className={inputClass} placeholder="seu@email.com" value={formData.email} onChange={handleChange} />
            </div>
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">Usuário</label>
            <div className="relative">
              <User className={iconClass} />
              <input name="username" type="text" required autoComplete="username" className={inputClass} placeholder="Escolha um usuário" value={formData.username} onChange={handleChange} />
            </div>
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">Senha</label>
            <div className="relative">
              <Lock className={iconClass} />
              <input
                name="password"
                type={showPassword ? 'text' : 'password'}
                required
                minLength={6}
                autoComplete="new-password"
                className="w-full pl-10 pr-12 py-3 border border-slate-200 rounded-sm focus:ring-2 focus:ring-blue-500"
                placeholder="Crie uma senha (mín. 6 caracteres)"
                value={formData.password}
                onChange={handleChange}
              />
              <button
                type="button"
                onClick={() => setShowPassword(!showPassword)}
                aria-label={showPassword ? 'Ocultar senha' : 'Mostrar senha'}
                className="absolute right-3 top-1/2 transform -translate-y-1/2"
              >
                {showPassword ? <EyeOff className="w-4 h-4 text-slate-400" /> : <Eye className="w-4 h-4 text-slate-400" />}
              </button>
            </div>
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">Tipo de Conta</label>
            <select
              name="user_type"
              className="w-full px-4 py-3 border border-slate-200 rounded-sm focus:ring-2 focus:ring-blue-500 bg-[#16141B]"
              value={formData.user_type}
              onChange={handleChange}
            >
              <option value="candidate">👨‍💼 Candidato</option>
              <option value="recruiter">🏢 Recrutador</option>
            </select>
          </div>
          <button type="submit" disabled={loading} className="w-full btn-primary justify-center">
            {loading ? <div className="animate-spin rounded-full h-5 w-5 border-b-2 border-white" /> : 'Cadastrar'}
          </button>
        </form>
        <p className="text-center text-sm text-slate-500 mt-4">
          Já tem uma conta?{' '}
          <Link href="/login" className="text-blue-600 hover:text-blue-700 font-medium">
            Faça login
          </Link>
        </p>
      </div>
    </div>
  );
}
