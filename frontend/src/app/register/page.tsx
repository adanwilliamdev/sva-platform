'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { Loader2, Lock, Mail, User, UserPlus } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { Controller, useForm } from 'react-hook-form';
import { toast } from 'sonner';

import { FormField } from '@/components/common/form-field';
import { IconInput, PasswordInput } from '@/components/common/icon-input';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { registerSchema, type RegisterValues } from '@/lib/schemas';
import { useAuth } from '@/providers/auth-provider';

export default function RegisterPage() {
  const { register: registerUser } = useAuth();
  const router = useRouter();

  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { full_name: '', email: '', username: '', password: '', user_type: 'candidate' },
  });

  const registerMutation = useMutation({
    mutationFn: registerUser,
    onSuccess: () => {
      toast.success('Cadastro realizado com sucesso! 🎉');
      router.push('/login');
    },
    meta: { errorMessage: 'Erro ao cadastrar' },
  });

  return (
    <div className="flex min-h-[calc(100vh-4rem)] items-center justify-center px-4 py-8">
      <Card className="w-full max-w-md gap-0 p-8">
        <div className="mb-6 flex justify-center">
          <div className="flex size-14 items-center justify-center rounded-full bg-brand shadow-lg">
            <UserPlus className="size-8 text-primary-foreground" aria-hidden />
          </div>
        </div>
        <h1 className="text-center font-display text-3xl">Criar conta</h1>
        <p className="mb-6 text-center text-sm text-muted-foreground">Comece sua jornada profissional</p>

        <form onSubmit={handleSubmit((values) => registerMutation.mutate(values))} className="space-y-4" noValidate>
          <FormField label="Nome Completo" htmlFor="full_name" error={errors.full_name?.message}>
            <IconInput id="full_name" icon={User} placeholder="Seu nome completo" autoComplete="name" aria-invalid={!!errors.full_name} {...register('full_name')} />
          </FormField>
          <FormField label="Email" htmlFor="email" error={errors.email?.message}>
            <IconInput id="email" icon={Mail} type="email" placeholder="seu@email.com" autoComplete="email" aria-invalid={!!errors.email} {...register('email')} />
          </FormField>
          <FormField label="Usuário" htmlFor="username" error={errors.username?.message}>
            <IconInput id="username" icon={User} placeholder="Escolha um usuário" autoComplete="username" aria-invalid={!!errors.username} {...register('username')} />
          </FormField>
          <FormField label="Senha" htmlFor="password" error={errors.password?.message}>
            <PasswordInput id="password" icon={Lock} placeholder="Crie uma senha (mín. 6 caracteres)" autoComplete="new-password" aria-invalid={!!errors.password} {...register('password')} />
          </FormField>
          <FormField label="Tipo de Conta" htmlFor="user_type" error={errors.user_type?.message}>
            <Controller
              control={control}
              name="user_type"
              render={({ field }) => (
                <Select value={field.value} onValueChange={field.onChange}>
                  <SelectTrigger id="user_type" className="h-11">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="candidate">👨‍💼 Candidato</SelectItem>
                    <SelectItem value="recruiter">🏢 Recrutador</SelectItem>
                  </SelectContent>
                </Select>
              )}
            />
          </FormField>
          <Button type="submit" disabled={registerMutation.isPending} className="w-full">
            {registerMutation.isPending ? <Loader2 className="animate-spin" /> : 'Cadastrar'}
          </Button>
        </form>

        <p className="mt-4 text-center text-sm text-muted-foreground">
          Já tem uma conta?{' '}
          <Link href="/login" className="font-medium text-accent-foreground hover:underline">
            Faça login
          </Link>
        </p>
      </Card>
    </div>
  );
}
