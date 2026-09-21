'use client';

import { AuthGuard } from '@/components/common/auth-guard';
import { CandidateDashboard } from '@/components/dashboard/candidate-dashboard';
import { RecruiterDashboard } from '@/components/dashboard/recruiter-dashboard';
import { useAuth } from '@/providers/auth-provider';

function DashboardSwitch() {
  const { isRecruiter } = useAuth();
  return isRecruiter ? <RecruiterDashboard /> : <CandidateDashboard />;
}

export default function DashboardPage() {
  return (
    <AuthGuard>
      <DashboardSwitch />
    </AuthGuard>
  );
}
