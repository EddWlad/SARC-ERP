import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';

import { API_BASE } from '../../../core/http/api';
import { EnerlinkPortalIdentity, EnerlinkPortalProposal } from '../domain/enerlink-portal-identity';

@Service()
export class EnerlinkPortalIdentitiesApi {
  private readonly http = inject(HttpClient);
  url(equipmentId: string) {
    return `${API_BASE}/equipment/${equipmentId}/enerlink-portal-identities`;
  }
  list(equipmentId: string) {
    return this.http.get<EnerlinkPortalIdentity[]>(this.url(equipmentId));
  }
  propose(equipmentId: string, input: EnerlinkPortalProposal) {
    return this.http.post<EnerlinkPortalIdentity>(this.url(equipmentId), input);
  }
  decide(
    equipmentId: string,
    item: EnerlinkPortalIdentity,
    action: 'verify' | 'retire',
    reason: string,
  ) {
    return this.http.post<EnerlinkPortalIdentity>(`${this.url(equipmentId)}/${item.id}/${action}`, {
      version: item.version,
      reason: reason.trim(),
    });
  }
}
