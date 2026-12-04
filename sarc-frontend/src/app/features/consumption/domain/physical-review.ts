export interface PhysicalCandidate {
  readonly sessionId: string;
  readonly version: number;
  readonly scope: string;
  readonly externalSessionId?: string | null;
  readonly state: string;
  readonly deleted: boolean;
  readonly connector: string;
  readonly endedAt?: string | null;
  readonly energyKwh?: number | null;
  readonly eligible: boolean;
}

export interface PhysicalReview {
  readonly id: string;
  readonly version: number;
  readonly status: 'PENDING' | 'DUPLICATE' | 'DISTINCT' | 'SUPERSEDED';
  readonly batchId: string;
  readonly rowId?: string | null;
  readonly sessionId?: string | null;
  readonly scope: string;
  readonly externalSessionId: string;
  readonly equipmentId: string;
  readonly equipmentName: string;
  readonly connector: string;
  readonly startedAt: string;
  readonly endedAt?: string | null;
  readonly energyKwh?: number | null;
  readonly operation: string;
  readonly candidates: readonly PhysicalCandidate[];
  readonly originalSessionId?: string | null;
  readonly reason?: string | null;
  readonly decidedBy?: string | null;
  readonly decidedAt?: string | null;
}

export interface PhysicalReviewPage {
  readonly content: readonly PhysicalReview[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}
