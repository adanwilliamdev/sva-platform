import type { Metadata, Viewport } from 'next';
import type { ReactNode } from 'react';

import { Fraunces, Manrope } from 'next/font/google';

import { Providers } from '@/app/providers';

import './globals.css';

// Fontes servidas pelo próprio Next (baixadas no build): sem requisição a terceiros e sem layout shift.
const fraunces = Fraunces({ subsets: ['latin'], style: ['normal', 'italic'], axes: ['opsz'], variable: '--font-fraunces', display: 'swap' });
const manrope = Manrope({ subsets: ['latin'], variable: '--font-manrope', display: 'swap' });

export const metadata: Metadata = {
  title: 'SVA - Sua Vaga Aqui',
  description: 'Plataforma inteligente de recrutamento: conecta candidatos e recrutadores com matching automático.',
};

export const viewport: Viewport = {
  themeColor: '#0B0A0E',
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="pt-BR" className={`${fraunces.variable} ${manrope.variable}`}>
      <body>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
