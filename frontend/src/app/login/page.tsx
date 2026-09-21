'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { Briefcase, Loader2, Lock, Mail } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { toast } from 'sonner';

import { FormField } from '@/components/common/form-field';
import { IconInput, PasswordInput } from '@/components/common/icon-input';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { loginSchema, type LoginValues } from '@/lib/schemas';
import { useAuth } from '@/providers/auth-provider';

export default function LoginPage() {
  const { login, user } = useAuth();
  const router = useRouter();

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<LoginValues>({ resolver: zodResolver(loginSchema), defaultValues: { username: '', password: '' } });

  const loginMutation = useMutation({
    mutationFn: (values: LoginValues) => login(values.username, values.password),
    onSuccess: () => toast.success('Login realizado com sucesso! 🎉'),
    // O erro (ex.: senha incorreta) é exibido pelo toast global do QueryClient.
    meta: { errorMessage: 'Erro ao fazer login' },
  });

  // Já autenticado (ou acabou de entrar): segue para o dashboard.
  useEffect(() => {
    if (user) router.replace('/dashboard');
  }, [user, router]);

  return (
    <div className="flex min-h-[calc(100vh-4rem)] items-center justify-center px-4 py-8">
      <Card className="w-full max-w-md gap-0 p-8">
        <div className="mb-6 flex justify-center">
          <div className="flex size-14 items-center justify-center rounded-full bg-brand shadow-lg">
            <Briefcase className="size-8 text-primary-foreground" aria-hidden />
          </div>
        </div>
        <h1 className="text-center font-display text-3xl">Bem-vindo de volta</h1>
        <p className="mb-6 text-center text-sm text-muted-foreground">Faça login para continuar</p>

        <form onSubmit={handleSubmit((values) => loginMutation.mutate(values))} className="space-y-4" noValidate>
          <FormField label="Usuário" htmlFor="username" error={errors.username?.message}>
            <IconInput
              id="username"
              icon={Mail}
              autoComplete="username"
              placeholder="Digite seu usuário"
              aria-invalid={!!errors.username}
              {...register('username')}
            />
          </FormField>
          <FormField label="Senha" htmlFor="password" error={errors.password?.message}>
            <PasswordInput
              id="password"
              icon={Lock}
              autoComplete="current-password"
              placeholder="Digite sua senha"
              aria-invalid={!!errors.password}
              {...register('password')}
            />
          </FormField>
          <Button type="submit" disabled={loginMutation.isPending || !!user} className="w-full">
            {loginMutation.isPending ? <Loader2 className="animate-spin" /> : 'Entrar'}
          </Button>
        </form>

        <p className="mt-4 text-center text-sm text-muted-foreground">
          Não tem uma conta?{' '}
          <Link href="/register" className="font-medium text-accent-foreground hover:underline">
            Cadastre-se
          </Link>
        </p>
      </Card>
    </div>
  );
}
