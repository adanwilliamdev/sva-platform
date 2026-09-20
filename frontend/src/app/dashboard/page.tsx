'use client';

import DashboardCandidato from '@/components/dashboard/DashboardCandidato';
import DashboardRecrutador from '@/components/dashboard/DashboardRecrutador';
import PrivateRoute from '@/components/common/PrivateRoute';
import Spinner from '@/components/common/Spinner';
import { useAuth } from '@/context/AuthContext';

function DashboardSwitch() {
  const { user, loading } = useAuth();

  if (loading) return <Spinner className="h-10 w-10" />;
  if (user?.user_type === 'recruiter') return <DashboardRecrutador />;
  if (user?.user_type === 'candidate') return <DashboardCandidato />;
  return <div className="text-center py-8 text-slate-500">Perfil não identificado. Faça login novamente.</div>;
}

export default function DashboardPage() {
  return (
    <PrivateRoute>
      <DashboardSwitch />
    </PrivateRoute>
  );
}
