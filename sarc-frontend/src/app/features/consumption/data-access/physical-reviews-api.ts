import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';

import { API_BASE } from '../../../core/http/api';
import { PhysicalReview, PhysicalReviewPage } from '../domain/physical-review';

@Service()
export class PhysicalReviewsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${API_BASE}/energy/physical-reviews`;

  list(page: number, status: string, batchId?: string | null) {
    return this.http.get<PhysicalReviewPage>(this.base, {
      params: { page, size: 20, ...(status ? { status } : {}), ...(batchId ? { batchId } : {}) },
    });
  }

  get(id: string) {
    return this.http.get<PhysicalReview>(`${this.base}/${id}`);
  }

  refresh(review: PhysicalReview) {
    return this.http.post<PhysicalReview>(`${this.base}/${review.id}/refresh`, {
      version: review.version,
    });
  }

  decide(
    review: PhysicalReview,
    decision: 'DUPLICATE' | 'DISTINCT',
    reason: string,
    originalSessionId?: string,
  ) {
    return this.http.post<PhysicalReview>(`${this.base}/${review.id}/decision`, {
      version: review.version,
      decision,
      reason: reason.trim(),
      ...(originalSessionId ? { originalSessionId } : {}),
    });
  }
}
