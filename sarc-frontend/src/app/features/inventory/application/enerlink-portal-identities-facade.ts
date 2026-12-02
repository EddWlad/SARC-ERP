import { inject, Service, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { EnerlinkPortalIdentitiesApi } from '../data-access/enerlink-portal-identities-api';
import { EnerlinkPortalIdentity, EnerlinkPortalProposal } from '../domain/enerlink-portal-identity';

@Service({ autoProvided: false })
export class EnerlinkPortalIdentitiesFacade {
  private readonly api = inject(EnerlinkPortalIdentitiesApi);
  readonly identities = signal<readonly EnerlinkPortalIdentity[]>([]);
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly busy = signal(false);

  async load(equipmentId: string): Promise<void> {
    this.loading.set(true);
    this.failed.set(false);
    try {
      this.identities.set(await firstValueFrom(this.api.list(equipmentId)));
    } catch (error) {
      this.failed.set(true);
      throw error;
    } finally {
      this.loading.set(false);
    }
  }
  async propose(equipmentId: string, input: EnerlinkPortalProposal): Promise<void> {
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.propose(equipmentId, input));
      await this.load(equipmentId);
    } finally {
      this.busy.set(false);
    }
  }
  async decide(
    equipmentId: string,
    item: EnerlinkPortalIdentity,
    action: 'verify' | 'retire',
    reason: string,
  ): Promise<void> {
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.decide(equipmentId, item, action, reason));
      await this.load(equipmentId);
    } finally {
      this.busy.set(false);
    }
  }
}
