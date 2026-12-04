import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { WeeklyBatchResponse, WeeklyCaseItem, WeeklyCaseTotals } from '../../../core/api/generated';
import { toProblem } from '../../../core/http/problem';
import { UptimeApi } from '../data-access/uptime-api';

const PAGE_SIZE = 100;

export type WeeklyReason = WeeklyCaseItem['reason'];
export type WeeklyRoute = 'CAPTURE' | 'REPORT_FILE';

/** Los casos semanales por revisar (FR-123, FR-124); disponible antes y despues de aplicar el reconocimiento. */
@Injectable()
export class WeeklyCasesFacade {
  private readonly api = inject(UptimeApi);
  private ticket = 0;

  readonly reason = signal<WeeklyReason | ''>('');
  /** «Mismo porcentaje»: solo estos duplicados se resuelven en lote. */
  readonly samePercent = signal(false);
  readonly items = signal<readonly WeeklyCaseItem[]>([]);
  /** Casos que cumplen el filtro; la lista muestra a lo mas {@link PAGE_SIZE}. */
  readonly matching = signal(0);
  readonly totals = signal<WeeklyCaseTotals>({
    duplicate: 0,
    noReferenceWeek: 0,
    incoherentWeek: 0,
  });
  readonly selected = signal<ReadonlySet<string>>(new Set());
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  /** El resultado del ultimo lote: «Aplicados N · Siguen en revision M». */
  readonly batch = signal<WeeklyBatchResponse | null>(null);

  readonly total = computed(
    () => this.totals().duplicate + this.totals().noReferenceWeek + this.totals().incoherentWeek,
  );
  readonly selectable = computed(() => this.items().filter(isBatchable));

  async load(): Promise<void> {
    const ticket = ++this.ticket;
    this.loading.set(true);
    this.error.set('');
    try {
      const page = await firstValueFrom(
        this.api.weeklyCases({
          reason: this.reason() || undefined,
          samePercent: this.samePercent() ? true : undefined,
          size: PAGE_SIZE,
        }),
      );
      if (ticket !== this.ticket) return;
      this.items.set(page.items);
      this.matching.set(page.totalElements);
      this.totals.set(page.totals);
      // Lo seleccionado que ya no esta en la lista deja de contar.
      const ids = new Set(page.items.map((item) => item.caseId));
      this.selected.update((selected) => new Set([...selected].filter((id) => ids.has(id))));
    } catch (error) {
      if (ticket === this.ticket) this.error.set(toProblem(error).detail);
    } finally {
      if (ticket === this.ticket) this.loading.set(false);
    }
  }

  filterByReason(reason: WeeklyReason | ''): void {
    this.reason.set(reason);
    void this.load();
  }

  setSamePercent(value: boolean): void {
    this.samePercent.set(value);
    void this.load();
  }

  toggle(caseId: string): void {
    const item = this.items().find((candidate) => candidate.caseId === caseId);
    if (!item || !isBatchable(item)) return;
    this.selected.update((selected) => {
      const next = new Set(selected);
      if (!next.delete(caseId)) next.add(caseId);
      return next;
    });
  }

  selectAll(): void {
    this.selected.set(new Set(this.selectable().map((item) => item.caseId)));
  }

  clearSelection(): void {
    this.selected.set(new Set());
  }

  /** Elige una de las candidatas con la revision que vio quien consulta. */
  async choose(
    item: WeeklyCaseItem,
    measurementId: string,
    justification: string,
  ): Promise<boolean> {
    return this.decide(item, {
      action: 'CHOOSE',
      chosenMeasurementId: measurementId,
      justification,
    });
  }

  async keepProvisional(item: WeeklyCaseItem, justification: string): Promise<boolean> {
    return this.decide(item, {
      action: 'KEEP_PROVISIONAL',
      measurementId: item.candidates[0]?.measurementId,
      justification,
    });
  }

  /** Asigna la semana de referencia a una lectura que no la tiene; la lectura no cambia. */
  async assignWeek(item: WeeklyCaseItem, week: string, justification: string): Promise<boolean> {
    return this.decide(item, {
      action: 'ASSIGN_WEEK',
      measurementId: item.candidates[0]?.measurementId,
      assignedWeek: week,
      justification,
    });
  }

  /** Resuelve por via los casos elegidos; el servidor devuelve cuales siguen en revision. */
  async resolveBatch(route: WeeklyRoute, justification: string): Promise<boolean> {
    const chosen = this.items().filter((item) => this.selected().has(item.caseId));
    if (chosen.length === 0) return false;
    this.busy.set(true);
    this.error.set('');
    try {
      const result = await firstValueFrom(
        this.api.decideWeeklyBatch({
          route,
          justification,
          cases: chosen.map((item) => ({
            connectorId: item.connectorId,
            referenceWeek: item.referenceWeek as string,
            candidateRevisions: revisionsOf(item),
          })),
        }),
      );
      this.batch.set(result);
      this.clearSelection();
      await this.load();
      return true;
    } catch (error) {
      this.error.set(toProblem(error).detail);
      return false;
    } finally {
      this.busy.set(false);
    }
  }

  private async decide(
    item: WeeklyCaseItem,
    body: {
      action: 'CHOOSE' | 'ASSIGN_WEEK' | 'KEEP_PROVISIONAL';
      chosenMeasurementId?: string;
      measurementId?: string;
      assignedWeek?: string;
      justification: string;
    },
  ): Promise<boolean> {
    this.busy.set(true);
    this.error.set('');
    this.batch.set(null);
    try {
      await firstValueFrom(
        this.api.decideWeekly({
          connectorId: item.connectorId,
          referenceWeek: item.referenceWeek,
          candidateRevisions: revisionsOf(item),
          ...body,
        }),
      );
      await this.load();
      return true;
    } catch (error) {
      const problem = toProblem(error);
      // Las candidatas cambiaron: se muestra el caso vigente (la recarga limpia el error, por eso va antes).
      if (problem.code === 'UPTIME_WEEKLY_CASE_CHANGED') await this.load();
      this.error.set(problem.detail);
      return false;
    } finally {
      this.busy.set(false);
    }
  }
}

/** Solo un duplicado con el mismo porcentaje se resuelve en lote (FR-124). */
export function isBatchable(item: WeeklyCaseItem): boolean {
  return item.reason === 'DUPLICATE' && item.samePercent && item.referenceWeek !== null;
}

/** Lo que vio quien consulta: cada candidata con su revision validada vigente. */
function revisionsOf(item: WeeklyCaseItem): Record<string, string> {
  return Object.fromEntries(
    item.candidates.map((candidate) => [
      candidate.measurementId,
      candidate.validatedRevisionId ?? '',
    ]),
  );
}
