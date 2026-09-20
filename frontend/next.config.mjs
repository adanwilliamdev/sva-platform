/** @type {import('next').NextConfig} */
const nextConfig = {
  reactStrictMode: true,
  // Gera um servidor mínimo em .next/standalone (usado pelo Dockerfile)
  output: 'standalone',
};

export default nextConfig;
