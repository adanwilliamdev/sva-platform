'use client';

import { Suspense } from 'react';

import { CandidateApplications } from '@/components/applications/candidate-applications';
import { RecruiterApplications } from '@/components/applications/recruiter-applications';
import { AuthGuard } from '@/components/common/auth-guard';
import { Spinner } from '@/components/common/spinner';
import { useAuth } from '@/providers/auth-provider';

function ApplicationsView() {
  const { isRecruiter } = useAuth();
  return isRecruiter ? <RecruiterApplications /> : <CandidateApplications />;
}

// useSearchParams() (usado na visão do recrutador) exige um limite de Suspense no Next.js.
export default function ApplicationsPage() {
  return (
    <AuthGuard>
      <Suspense fallback={<Spinner />}>
        <ApplicationsView />
      </Suspense>
    </AuthGuard>
  );
}
