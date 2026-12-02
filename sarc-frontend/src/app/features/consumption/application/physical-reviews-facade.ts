import { inject, Service, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { PhysicalReviewsApi } from '../data-access/physical-reviews-api';
import { PhysicalReview } from '../domain/physical-review';

@Service({ autoProvided: false })
export class PhysicalReviewsFacade {
  private readonly api = inject(PhysicalReviewsApi);
  readonly batchId = inject(ActivatedRoute).snapshot.queryParamMap.get('batchId');
  readonly reviews = signal<readonly PhysicalReview[]>([]);
  readonly selected = signal<PhysicalReview | undefined>(undefined);
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly saving = signal(false);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly status = signal('PENDING');

  async load(page = this.page()): Promise<void> {
    this.loading.set(true);
    this.failed.set(false);
    try {
      const result = await firstValueFrom(this.api.list(page, this.status(), this.batchId));
      this.reviews.set(result.content);
      this.page.set(result.page);
      this.totalPages.set(result.totalPages);
    } catch (error) {
      this.failed.set(true);
      throw error;
    } finally {
      this.loading.set(false);
    }
  }

  async select(id: string): Promise<void> {
    this.selected.set(await firstValueFrom(this.api.get(id)));
  }

  async refresh(): Promise<void> {
    const review = this.selected();
    if (!review) return;
    this.saving.set(true);
    try {
      this.selected.set(await firstValueFrom(this.api.refresh(review)));
      await this.load();
    } finally {
      this.saving.set(false);
    }
  }

  async decide(
    decision: 'DUPLICATE' | 'DISTINCT',
    reason: string,
    originalSessionId?: string,
  ): Promise<void> {
    const review = this.selected();
    if (!review) return;
    this.saving.set(true);
    try {
      this.selected.set(
        await firstValueFrom(this.api.decide(review, decision, reason, originalSessionId)),
      );
      await this.load();
    } finally {
      this.saving.set(false);
    }
  }
}
