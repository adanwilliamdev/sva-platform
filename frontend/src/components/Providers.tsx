'use client';

import type { ReactNode } from 'react';
import { ToastContainer } from 'react-toastify';
import 'react-toastify/dist/ReactToastify.css';
import ChatWidget from '@/components/chat/ChatWidget';
import Navbar from '@/components/common/Navbar';
import { AuthProvider } from '@/context/AuthContext';

export default function Providers({ children }: { children: ReactNode }) {
  return (
    <AuthProvider>
      <div className="min-h-screen bg-[#0B0A0E]">
        <Navbar />
        <ToastContainer position="top-right" autoClose={4000} theme="dark" />
        {children}
        <ChatWidget />
      </div>
    </AuthProvider>
  );
}
