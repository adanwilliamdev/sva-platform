import forms from '@tailwindcss/forms';
import type { Config } from 'tailwindcss';

const config = {
  content: ['./src/**/*.{js,ts,jsx,tsx,mdx}'],
  theme: {
    extend: {
      colors: {
        primary: '#C9A227',
        secondary: '#B5533C',
        ink: {
          950: '#08070A',
          900: '#0B0A0E',
          850: '#111015',
          800: '#16141B',
          700: '#1E1B24',
          600: '#2A2732',
        },
        // Escala neutra de texto/superfície, invertida para o tema escuro
        // "editorial" de cinza quente (em vez do cinza frio padrão).
        slate: {
          50: '#0B0A0E',
          100: '#16141B',
          200: '#2A2732',
          300: '#3A3640',
          400: '#6B655A',
          500: '#8E8879',
          600: '#B0AA9C',
          700: '#C9C3B8',
          800: '#DDD8CC',
          900: '#F4EFE6',
        },
        // Escala de destaque: dourado antigo em vez do azul genérico de SaaS.
        blue: {
          50: '#241D10',
          100: '#332913',
          200: '#4A3A16',
          300: '#6B5518',
          400: '#D9B84A',
          500: '#C9A227',
          600: '#B8901E',
          700: '#96741A',
          800: '#7A5E15',
          900: '#5C4710',
        },
      },
      fontFamily: {
        display: ['"Fraunces"', 'Georgia', 'serif'],
        sans: ['"Manrope"', '-apple-system', 'BlinkMacSystemFont', 'sans-serif'],
      },
    },
  },
  plugins: [forms],
} satisfies Config;

export default config;
