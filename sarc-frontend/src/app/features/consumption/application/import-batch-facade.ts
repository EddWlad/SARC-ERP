import { computed, inject, Service, signal, WritableSignal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { ImportBatchState } from '../../../shared/imports/import-batch-state';
import { EnergyImportsApi } from '../data-access/energy-imports-api';
import { ImportBatch, ImportRow, RowClassification, RowDecision } from '../domain/energy-import';

/**
 * Vista previa y seguimiento de un lote de sesiones (ruta `/consumo/importaciones/:id`); el ciclo
 * y el sondeo son los comunes a todas las importaciones.
 */
@Service({ autoProvided: false })
export class ImportBatchFacade extends ImportBatchState<
  ImportBatch,
  ImportRow,
  RowClassification,
  RowDecision
> {
  readonly aboveThreshold: WritableSignal<boolean | undefined>;
  readonly protectedRow: WritableSignal<boolean | undefined>;
  readonly actionsAllowed = computed(() => this.batch()?.lineage?.current ?? true);
  readonly blockedReasonOverride = computed(() => {
    const batch = this.batch();
    if (batch?.source !== 'ENERLINK') return '';
    if (!batch.protectedPeriod || batch.protectedPeriod.state !== 'COMPLETE')
      return 'Falta verificar el original completo.';
    return batch.protectedPeriod.blockedRowCount > 0
      ? 'El lote contiene fechas del período protegido.'
      : '';
  });
  private readonly energyApi: EnergyImportsApi;

  constructor() {
    const api = inject(EnergyImportsApi);
    const high = signal<boolean | undefined>(undefined);
    const protectedRow = signal<boolean | undefined>(undefined);
    super({
      batchUrl: (id) => api.batchUrl(id),
      rowsRequest: (id, classification, page, size) =>
        api.rowsRequest(id, classification, page, size, high(), protectedRow()),
      decide: (id, rows, decision) => api.decide(id, rows, decision),
      confirm: (batch) => api.confirm(batch),
      retry: (batch) => api.retry(batch),
      discard: (batch) => api.discard(batch),
      canReview: (batch) => batch.lineage?.current ?? true,
      canConfirm: (batch) =>
        batch.source !== 'ENERLINK' ||
        (batch.protectedPeriod?.state === 'COMPLETE' &&
          batch.protectedPeriod.blockedRowCount === 0),
    });
    this.aboveThreshold = high;
    this.protectedRow = protectedRow;
    this.energyApi = api;
  }

  filterAboveThreshold(value: boolean | ''): void {
    this.aboveThreshold.set(value === '' ? undefined : value);
    this.pageIndex.set(0);
  }

  filterProtected(value: boolean | ''): void {
    this.protectedRow.set(value === '' ? undefined : value);
    this.pageIndex.set(0);
  }

  changePortal(id: string, scope: string, version: number): Promise<ImportBatch> {
    return firstValueFrom(this.energyApi.portalPreview(id, scope, version));
  }
}
