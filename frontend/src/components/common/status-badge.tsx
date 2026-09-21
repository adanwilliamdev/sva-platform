import { Badge } from '@/components/ui/badge';
import { APPLICATION_STATUS_LABEL, APPLICATION_STATUS_TONE, INTERVIEW_STATUS_LABEL, INTERVIEW_STATUS_TONE } from '@/lib/format';
import type { ApplicationStatus, InterviewStatus } from '@/types';

export function ApplicationStatusBadge({ status }: { status: ApplicationStatus }) {
  return <Badge variant={APPLICATION_STATUS_TONE[status]}>{APPLICATION_STATUS_LABEL[status]}</Badge>;
}

export function InterviewStatusBadge({ status }: { status: InterviewStatus }) {
  return <Badge variant={INTERVIEW_STATUS_TONE[status]}>{INTERVIEW_STATUS_LABEL[status]}</Badge>;
}
