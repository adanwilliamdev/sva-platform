import type { NextConfig } from 'next';

const nextConfig: NextConfig = {
  // Gera um servidor Node mínimo (.next/standalone) — usado pela imagem Docker.
  output: 'standalone',
  poweredByHeader: false,
  reactStrictMode: true,
};

export default nextConfig;
