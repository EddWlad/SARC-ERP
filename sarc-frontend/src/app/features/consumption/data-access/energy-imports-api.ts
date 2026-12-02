import { HttpClient, HttpResourceRequest } from '@angular/common/http';
import { inject, Service } from '@angular/core';

import { API_BASE } from '../../../core/http/api';
import { SessionSource } from '../domain/consumption';
import { ImportBatch, ImportRow, RowClassification, RowDecision } from '../domain/energy-import';

/** Acceso HTTP a `/api/v1/energy/imports` (solo administradores y analistas). */
@Service()
export class EnergyImportsApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${API_BASE}/energy/imports`;

  upload(source: SessionSource, file: File, scope = '') {
    const body = new FormData();
    body.append('source', source);
    body.append('file', file);
    if (source === 'ENERLINK') body.append('scope', scope);
    return this.http.post<ImportBatch>(this.baseUrl, body);
  }

  paste(source: SessionSource, text: string, scope = '') {
    return this.http.post<ImportBatch>(`${this.baseUrl}/paste`, {
      source,
      text,
      ...(source === 'ENERLINK' ? { scope } : {}),
    });
  }

  historyRequest(page: number, size: number): HttpResourceRequest {
    return { url: this.baseUrl, params: { page, size } };
  }

  batchUrl(id: string): string {
    return `${this.baseUrl}/${id}`;
  }

  rowsRequest(
    id: string,
    classification: RowClassification | '',
    page: number,
    size: number,
    aboveThreshold?: boolean,
    protectedRow?: boolean,
  ): HttpResourceRequest {
    const params: Record<string, string | number | boolean> = { page, size };
    if (aboveThreshold !== undefined) params['aboveThreshold'] = aboveThreshold;
    if (protectedRow !== undefined) params['protected'] = protectedRow;
    if (classification !== '') {
      params['classification'] = classification;
    }
    return { url: `${this.batchUrl(id)}/rows`, params };
  }

  portalPreview(id: string, scope: string, version: number) {
    return this.http.post<ImportBatch>(`${this.batchUrl(id)}/portal-preview`, { scope, version });
  }

  decide(id: string, rowIds: readonly string[], decision: RowDecision) {
    return this.http.put<ImportRow[]>(`${this.batchUrl(id)}/rows/decision`, {
      rowIds,
      ...decision,
    });
  }

  confirm(batch: ImportBatch) {
    return this.http.post<ImportBatch>(`${this.batchUrl(batch.id)}/confirm`, {
      version: batch.version,
    });
  }

  retry(batch: ImportBatch) {
    return this.http.post<ImportBatch>(`${this.batchUrl(batch.id)}/retry`, {
      version: batch.version,
    });
  }

  discard(batch: ImportBatch) {
    return this.http.post<ImportBatch>(`${this.batchUrl(batch.id)}/discard`, {
      version: batch.version,
    });
  }
}
