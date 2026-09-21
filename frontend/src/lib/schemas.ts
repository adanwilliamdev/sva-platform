import { z } from 'zod';

// Regras espelhando as validações do backend (schemas Pydantic), para feedback imediato no formulário.
const MAX_PASSWORD_BYTES = 72; // limite do bcrypt

export const loginSchema = z.object({
  username: z.string().trim().min(1, 'Informe seu usuário'),
  password: z.string().min(1, 'Informe sua senha'),
});
export type LoginValues = z.infer<typeof loginSchema>;

export const registerSchema = z.object({
  full_name: z.string().trim().min(1, 'Informe seu nome completo').max(200, 'Máximo de 200 caracteres'),
  email: z.email('Informe um e-mail válido'),
  username: z.string().trim().min(1, 'Escolha um usuário').max(64, 'Máximo de 64 caracteres'),
  password: z
    .string()
    .min(6, 'A senha deve ter pelo menos 6 caracteres')
    .refine((value) => new TextEncoder().encode(value).length <= MAX_PASSWORD_BYTES, 'A senha é longa demais (máx. 72 bytes)'),
  user_type: z.enum(['candidate', 'recruiter']),
});
export type RegisterValues = z.infer<typeof registerSchema>;

export const jobSchema = z.object({
  title: z.string().trim().min(1, 'Informe o título da vaga'),
  company: z.string().trim().min(1, 'Informe a empresa'),
  description: z.string().trim().min(1, 'Descreva a vaga'),
  requirements: z.string(),
  skills_required: z.string(),
  location: z.string(),
  salary_range: z.string(),
});
export type JobValues = z.infer<typeof jobSchema>;

export const resumeSchema = z.object({
  title: z.string().trim().min(1, 'Dê um título ao currículo'),
  skills: z.string(),
  experience: z.string(),
  education: z.string(),
});
export type ResumeValues = z.infer<typeof resumeSchema>;

export const interviewSchema = z.object({
  scheduled_at: z
    .string()
    .min(1, 'Escolha a data e o horário')
    .refine((value) => !Number.isNaN(new Date(value).getTime()), 'Data inválida'),
  location: z.string(),
  notes: z.string(),
});
export type InterviewValues = z.infer<typeof interviewSchema>;
