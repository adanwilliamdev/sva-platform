'use client';

import { Briefcase, Eye, EyeOff, Lock, Mail } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState, type ChangeEvent, type FormEvent } from 'react';
import { toast } from 'react-toastify';
import { useAuth } from '@/context/AuthContext';
import { getErrorMessage } from '@/lib/errors';

export default function LoginPage() {
  const [formData, setFormData] = useState({ username: '', password: '' });
  const [loading, setLoading] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const { login } = useAuth();
  const router = useRouter();

  const handleChange = (e: ChangeEvent<HTMLInputElement>) => {
    setFormData({ ...formData, [e.target.name]: e.target.value });
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setLoading(true);
    try {
      await login(formData.username, formData.password);
      toast.success('Login realizado com sucesso! 🎉');
      router.push('/dashboard');
    } catch (error) {
      toast.error(getErrorMessage(error, 'Erro ao fazer login'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center px-4 py-8 bg-[#0B0A0E]">
      <div className="max-w-md w-full card p-8">
        <div className="flex justify-center mb-6">
          <div className="w-14 h-14 gradient-bg rounded-full flex items-center justify-center shadow-lg">
            <Briefcase className="w-8 h-8 text-[#0B0A0E]" />
          </div>
        </div>
        <h2 className="font-display text-3xl text-center text-slate-900">Bem-vindo de volta</h2>
        <p className="text-center text-slate-500 text-sm mb-6">Faça login para continuar</p>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">Usuário</label>
            <div className="relative">
              <Mail className="absolute left-3 top-1/2 transform -translate-y-1/2 w-4 h-4 text-slate-400" />
              <input
                name="username"
                type="text"
                required
                autoComplete="username"
                className="w-full pl-10 pr-4 py-3 border border-slate-200 rounded-sm focus:ring-2 focus:ring-blue-500"
                placeholder="Digite seu usuário"
                value={formData.username}
                onChange={handleChange}
              />
            </div>
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">Senha</label>
            <div className="relative">
              <Lock className="absolute left-3 top-1/2 transform -translate-y-1/2 w-4 h-4 text-slate-400" />
              <input
                name="password"
                type={showPassword ? 'text' : 'password'}
                required
                autoComplete="current-password"
                className="w-full pl-10 pr-12 py-3 border border-slate-200 rounded-sm focus:ring-2 focus:ring-blue-500"
                placeholder="Digite sua senha"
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
          <button type="submit" disabled={loading} className="w-full btn-primary justify-center">
            {loading ? <div className="animate-spin rounded-full h-5 w-5 border-b-2 border-white" /> : 'Entrar'}
          </button>
        </form>
        <p className="text-center text-sm text-slate-500 mt-4">
          Não tem uma conta?{' '}
          <Link href="/register" className="text-blue-600 hover:text-blue-700 font-medium">
            Cadastre-se
          </Link>
        </p>
      </div>
    </div>
  );
}
