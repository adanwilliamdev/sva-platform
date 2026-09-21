'use client';

import { ArrowRight, Briefcase, CheckCircle, Clock, Shield, Sparkles, TrendingUp, Users, Zap, type LucideIcon } from 'lucide-react';
import Link from 'next/link';

import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { useAuth } from '@/providers/auth-provider';

interface Stat {
  value: string;
  label: string;
  icon: LucideIcon;
  color: string;
}

interface Feature {
  icon: LucideIcon;
  title: string;
  desc: string;
  color: string;
}

const stats: Stat[] = [
  { value: '95%', label: 'precisão', icon: CheckCircle, color: 'text-[#D9B84A]' },
  { value: '70%', label: 'mais rápido', icon: Clock, color: 'text-[#8FA98C]' },
  { value: '10k+', label: 'candidatos', icon: Users, color: 'text-[#B5533C]' },
  { value: '98%', label: 'satisfação', icon: Shield, color: 'text-[#7C93AD]' },
];

const features: Feature[] = [
  { icon: Sparkles, title: 'Match Perfeito', desc: 'IA analisa currículos e vagas', color: 'bg-[#241D10] text-[#D9B84A]' },
  { icon: TrendingUp, title: 'Ranking Inteligente', desc: 'Candidatos ranqueados por compatibilidade', color: 'bg-[#1C2620] text-[#8FA98C]' },
  { icon: Zap, title: 'Processo Ágil', desc: 'Análises automatizadas de currículos', color: 'bg-[#261915] text-[#B5533C]' },
];

export default function HomePage() {
  const { isAuthenticated } = useAuth();

  return (
    <div className="mx-auto max-w-6xl px-4 py-16">
      <section className="mb-16 text-center">
        <div className="mb-8 flex justify-center">
          <div className="flex size-16 items-center justify-center rounded-full bg-brand shadow-lg">
            <Briefcase className="size-7 text-primary-foreground" aria-hidden />
          </div>
        </div>
        <p className="mb-4 text-xs tracking-[0.25em] text-muted-foreground uppercase">Recrutamento orientado por inteligência artificial</p>
        <h1 className="mb-5 font-display text-5xl leading-[1.05] font-normal md:text-6xl">
          Sua Vaga Aqui, <span className="text-brand italic">com precisão</span>
        </h1>
        <p className="mx-auto mb-10 max-w-xl text-lg text-muted-foreground">Conectamos talentos às melhores oportunidades usando inteligência artificial.</p>
        {!isAuthenticated && (
          <div className="flex flex-col justify-center gap-4 sm:flex-row">
            <Button asChild size="lg">
              <Link href="/register">
                Começar Agora <ArrowRight />
              </Link>
            </Button>
            <Button asChild variant="outline" size="lg">
              <Link href="/login">Já tenho conta</Link>
            </Button>
          </div>
        )}
      </section>

      <section className="mb-16 grid grid-cols-2 gap-4 md:grid-cols-4">
        {stats.map((stat) => (
          <Card key={stat.label} interactive className="items-center gap-0 text-center">
            <stat.icon className={`mb-3 size-7 ${stat.color}`} aria-hidden />
            <p className="font-display text-3xl">{stat.value}</p>
            <p className="mt-1 text-xs tracking-wide text-muted-foreground uppercase">{stat.label}</p>
          </Card>
        ))}
      </section>

      <section>
        <div className="mb-10 text-center">
          <h2 className="font-display text-3xl">Por que escolher o SVA?</h2>
          <p className="mt-2 text-sm text-muted-foreground">Tecnologia de ponta para conectar talentos</p>
        </div>
        <div className="grid gap-4 md:grid-cols-3">
          {features.map((feature) => (
            <Card key={feature.title} interactive className="items-center gap-0 text-center">
              <div className={`mb-4 flex size-14 items-center justify-center rounded-full ${feature.color}`}>
                <feature.icon className="size-6" aria-hidden />
              </div>
              <h3 className="text-base font-semibold">{feature.title}</h3>
              <p className="mt-1 text-sm text-muted-foreground">{feature.desc}</p>
            </Card>
          ))}
        </div>
      </section>
    </div>
  );
}
