import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import {
  KiaPointResponse,
  WindowDayRowResponse,
  WindowDetailResponse,
} from '../../../core/api/generated';
import { FileSaver } from '../../../core/files/file-saver';
import { toProblem } from '../../../core/http/problem';
import { ReportFormat } from '../../../shared/reports/report-format';
import { IntermittencyApi, WindowDayQuery } from '../data-access/intermittency-api';
import { WindowState } from '../domain/intermittency-labels';
import { addDays } from '../domain/intermittency-time';

const DEFAULT_PAGE_SIZE = 20;

/**
 * Ventanas por fecha y punto: filtros por punto y rango de dias, estados (solo los editores ven mas que las
 * confirmadas), paginacion por grupos completos y descarga de informes con el conjunto completo de los filtros.
 * Quien no edita recibe siempre solo las confirmadas, pida lo que pida (FR-029).
 */
@Injectable()
export class WindowsFacade {
  private readonly api = inject(IntermittencyApi);
  private readonly fileSaver = inject(FileSaver);
  private ticket = 0;

  readonly point = signal<KiaPointResponse | null>(null);
  /** Primer y ultimo dia incluidos, aaaa-mm-dd; vacios sin limite. */
  readonly firstDay = signal('');
  readonly lastDay = signal('');
  readonly states = signal<readonly WindowState[]>([]);
  readonly pageIndex = signal(0);
  readonly pageSize = signal(DEFAULT_PAGE_SIZE);

  readonly rows = signal<WindowDayRowResponse[]>([]);
  readonly pairCount = signal(0);
  /** Grupos (fecha y punto) del filtro, no ventanas. */
  readonly total = signal(0);
  readonly cutOff = signal('');
  readonly loading = signal(false);
  readonly error = signal('');
  readonly empty = computed(() => !this.loading() && !this.error() && this.rows().length === 0);

  readonly detail = signal<WindowDetailResponse | null>(null);
  readonly detailError = signal('');
  readonly downloading = signal<ReportFormat | undefined>(undefined);
  readonly reportError = signal('');

  /** Los filtros vigentes como los pide la API; el ultimo dia se incluye sumando uno al fin exclusivo. */
  private query(): WindowDayQuery {
    return {
      ...(this.point() ? { equipmentIds: [this.point()!.id] } : {}),
      states: this.states(),
      from: this.firstDay() || undefined,
      to: this.lastDay() ? addDays(this.lastDay(), 1) : undefined,
    };
  }

  async load(): Promise<void> {
    const ticket = ++this.ticket;
    this.loading.set(true);
    this.error.set('');
    try {
      const page = await firstValueFrom(
        this.api.listWindowDays({
          ...this.query(),
          page: this.pageIndex(),
          size: this.pageSize(),
        }),
      );
      // Una respuesta tardia de un filtro anterior no pisa la actual.
      if (ticket !== this.ticket) return;
      this.rows.set(page.rows);
      this.pairCount.set(page.pairCount);
      this.total.set(page.totalGroups);
      this.cutOff.set(page.cutOff);
    } catch (error) {
      if (ticket !== this.ticket) return;
      this.rows.set([]);
      this.pairCount.set(0);
      this.total.set(0);
      this.error.set(toProblem(error).detail);
    } finally {
      if (ticket === this.ticket) this.loading.set(false);
    }
  }

  /** Cambia los filtros y vuelve a la primera pagina. */
  async filter(patch: {
    point?: KiaPointResponse | null;
    firstDay?: string;
    lastDay?: string;
    states?: readonly WindowState[];
  }): Promise<void> {
    if (patch.point !== undefined) this.point.set(patch.point);
    if (patch.firstDay !== undefined) this.firstDay.set(patch.firstDay);
    if (patch.lastDay !== undefined) this.lastDay.set(patch.lastDay);
    if (patch.states !== undefined) this.states.set(patch.states);
    this.pageIndex.set(0);
    await this.load();
  }

  async changePage(pageIndex: number, pageSize: number): Promise<void> {
    this.pageIndex.set(pageIndex);
    this.pageSize.set(pageSize);
    await this.load();
  }

  /**
   * Descarga el informe con todo el conjunto de los filtros activos, sin importar la pagina que se ve: el servidor lo
   * lee completo (FR-021). Sin filas no hay informe (US3-10). Un rechazo del servidor se muestra, no se pierde.
   */
  async downloadReport(format: ReportFormat): Promise<void> {
    if (this.rows().length === 0) return;
    this.downloading.set(format);
    this.reportError.set('');
    try {
      await this.fileSaver.download(
        this.api.downloadWindowsReport(format, this.query()),
        `ventanas-intermitencias.${format.toLowerCase()}`,
      );
    } catch (error) {
      // FileSaver ya rechaza con el Problem del servidor (REPORT_NO_DATA, REPORT_TOO_LARGE...): se muestra su detalle.
      const detail = (error as { detail?: unknown } | null)?.detail;
      this.reportError.set(typeof detail === 'string' ? detail : toProblem(error).detail);
    } finally {
      this.downloading.set(undefined);
    }
  }

  /** Detalle con el historial de revisiones (solo para editores); el servidor responde 404 al resto. */
  async openDetail(id: string): Promise<WindowDetailResponse | null> {
    this.detailError.set('');
    try {
      const detail = await firstValueFrom(this.api.windowDetail(id));
      this.detail.set(detail);
      return detail;
    } catch (error) {
      this.detail.set(null);
      this.detailError.set(toProblem(error).detail);
      return null;
    }
  }
}
