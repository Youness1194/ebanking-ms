export type CreditStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface CreditRequest {
  reference: string;
  customerId: number;
  amount: number;
  durationMonths: number;
  channel: 'WEB' | 'TELEGRAM';
  status: CreditStatus;
  createdAt: string;
  decidedAt: string | null;
  decidedBy: string | null;
  reason: string | null;
}

export interface NewCreditRequest {
  amount: number;
  durationMonths: number;
}

export interface CreditStats {
  pending: number;
  approved: number;
  rejected: number;
  averageDecisionHours: number | null;
}
