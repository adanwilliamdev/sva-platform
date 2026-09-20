import { Suspense } from 'react';
import Spinner from '@/components/common/Spinner';
import ApplicationsView from './ApplicationsView';

// useSearchParams() (usado em ApplicationsView) exige um limite de Suspense no Next.js
export default function ApplicationsPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <ApplicationsView />
    </Suspense>
  );
}
