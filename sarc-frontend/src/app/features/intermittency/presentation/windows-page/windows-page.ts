import { Component, inject, OnInit } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorIntl, MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { LucideFileSpreadsheet, LucideFileText } from '@lucide/angular';

import { KiaPointResponse } from '../../../../core/api/generated';
import { SessionStore } from '../../../../core/auth/session-store';
import { SpanishPaginatorIntl } from '../../../../core/i18n/spanish-paginator-intl';
import { injectIsHandset } from '../../../../shared/ui/handset';
import { WindowsFacade } from '../../application/windows-facade';
import { INTERMITTENCY_EDITORS } from '../../domain/intermittency-permissions';
import { STATE_LABELS, WindowState } from '../../domain/intermittency-labels';
import { formatInstant, todayInOperatingZone } from '../../domain/intermittency-time';
import { ReportFormat } from '../../../../shared/reports/report-format';
import { PointPicker } from '../point-picker/point-picker';
import { WindowDayCards } from '../window-day-cards/window-day-cards';
import { WindowDayTable } from '../window-day-table/window-day-table';
import {
  WindowDetailDialog,
  WindowDetailDialogData,
} from '../window-detail-dialog/window-detail-dialog';

/** Estados que un editor puede pedir; el resto de los roles ve siempre solo las confirmadas (FR-005). */
const FILTERABLE_STATES: readonly WindowState[] = [
  'CONFIRMED',
  'REVIEW',
  'OPEN',
  'TEST',
  'ANNULLED',
];

/**
 * Historial de ventanas de intermitencia, para todos los roles: filtros por punto y rango de dias,
 * duracion en h:mm y minutos, e insignias de estado. El detalle con el historial de revisiones es solo
 * para editores.
 */
@Component({
  selector: 'sarc-intermittency-windows-page',
  imports: [
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    LucideFileSpreadsheet,
    LucideFileText,
    MatSelectModule,
    PointPicker,
    WindowDayCards,
    WindowDayTable,
  ],
  providers: [WindowsFacade, { provide: MatPaginatorIntl, useClass: SpanishPaginatorIntl }],
  template: `
    <header class="page-header">
      <div>
        <h1>Ventanas</h1>
        <p>
          Una fila por fecha y cargador, con sus ventanas en pares de inicio y fin. Las que cruzan
          la medianoche se reparten entre los días que ocupan. El total suma solo lo confirmado.
          @if (!canEdit) {
            Se muestran solo las ventanas confirmadas.
          }
        </p>
      </div>
      <div class="header-actions">
        <button
          matButton="outlined"
          type="button"
          [disabled]="facade.downloading() !== undefined || facade.rows().length === 0"
          (click)="download('PDF')"
        >
          <svg lucideFileText [size]="18"></svg>
          {{ facade.downloading() === 'PDF' ? 'Generando...' : 'Informe PDF' }}
        </button>
        <button
          matButton="outlined"
          type="button"
          [disabled]="facade.downloading() !== undefined || facade.rows().length === 0"
          (click)="download('XLSX')"
        >
          <svg lucideFileSpreadsheet [size]="18"></svg>
          {{ facade.downloading() === 'XLSX' ? 'Generando...' : 'Excel' }}
        </button>
      </div>
    </header>

    <section class="filters" aria-label="Filtros">
      <sarc-point-picker [point]="facade.point()" (pointChange)="onPoint($event)" />
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Primer día</mat-label>
        <input
          matInput
          type="date"
          [max]="today"
          [value]="facade.firstDay()"
          (change)="onFirst($event)"
        />
      </mat-form-field>
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Último día (incluido)</mat-label>
        <input
          matInput
          type="date"
          [min]="facade.firstDay()"
          [max]="today"
          [value]="facade.lastDay()"
          (change)="onLast($event)"
        />
      </mat-form-field>
      @if (canEdit) {
        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>Estado</mat-label>
          <mat-select
            multiple
            [value]="facade.states()"
            (selectionChange)="facade.filter({ states: $event.value })"
          >
            @for (state of filterable; track state) {
              <mat-option [value]="state">{{ stateLabels[state] }}</mat-option>
            }
          </mat-select>
          <mat-hint>Sin elegir, se muestran todos.</mat-hint>
        </mat-form-field>
      }
    </section>

    @if (facade.detailError()) {
      <div class="form-alert" role="alert">
        <p>{{ facade.detailError() }}</p>
      </div>
    }
    @if (facade.reportError()) {
      <div class="form-alert" role="alert">
        <p>{{ facade.reportError() }}</p>
      </div>
    }

    <section
      class="results"
      aria-label="Ventanas de intermitencia"
      [attr.aria-busy]="facade.loading()"
    >
      @if (facade.loading()) {
        <mat-progress-bar mode="indeterminate" aria-label="Cargando ventanas" />
      }
      @if (facade.error()) {
        <div class="state" role="alert">
          <p>{{ facade.error() }}</p>
          <button matButton="tonal" type="button" (click)="facade.load()">Reintentar ahora</button>
        </div>
      } @else if (facade.empty()) {
        <div class="state"><p>No hay ventanas con estos filtros.</p></div>
      } @else if (isHandset()) {
        <sarc-window-day-cards [rows]="facade.rows()" (open)="open($event)" />
      } @else {
        <sarc-window-day-table
          [rows]="facade.rows()"
          [pairCount]="facade.pairCount()"
          (open)="open($event)"
        />
      }
      <mat-paginator
        [length]="facade.total()"
        [pageIndex]="facade.pageIndex()"
        [pageSize]="facade.pageSize()"
        [pageSizeOptions]="pageSizeOptions"
        (page)="onPage($event)"
        aria-label="Paginación de ventanas por fecha y cargador"
      />
    </section>
    @if (facade.cutOff()) {
      <p class="muted cut-off">Corte: {{ cutOffText() }} (America/Guayaquil)</p>
    }
  `,
  styles: `
    @use '../../../../shared/ui/list-page';
    @use '../../../../shared/ui/badges';
    @use '../../../../shared/ui/dialog-form';

    :host {
      display: block;
      --sarc-filter-columns: minmax(0, 2fr) repeat(3, minmax(0, 1fr));
    }

    .cut-off {
      margin-top: var(--sarc-space-2);
    }
  `,
})
export class IntermittencyWindowsPage implements OnInit {
  private readonly dialog = inject(MatDialog);

  protected readonly facade = inject(WindowsFacade);
  protected readonly canEdit = inject(SessionStore).hasAnyRole(INTERMITTENCY_EDITORS);
  protected readonly isHandset = injectIsHandset();
  protected readonly today = todayInOperatingZone();
  protected readonly pageSizeOptions = [10, 20, 50];
  protected readonly filterable = FILTERABLE_STATES;
  protected readonly stateLabels = STATE_LABELS;

  ngOnInit(): void {
    void this.facade.load();
  }

  protected cutOffText(): string {
    return formatInstant(this.facade.cutOff());
  }

  protected async download(format: ReportFormat): Promise<void> {
    await this.facade.downloadReport(format);
  }

  protected onPoint(point: KiaPointResponse | null): void {
    void this.facade.filter({ point });
  }

  protected onFirst(event: Event): void {
    void this.facade.filter({ firstDay: (event.target as HTMLInputElement).value });
  }

  protected onLast(event: Event): void {
    void this.facade.filter({ lastDay: (event.target as HTMLInputElement).value });
  }

  protected onPage(event: PageEvent): void {
    void this.facade.changePage(event.pageIndex, event.pageSize);
  }

  protected async open(windowId: string): Promise<void> {
    const detail = await this.facade.openDetail(windowId);
    if (!detail) return;
    this.dialog.open<WindowDetailDialog, WindowDetailDialogData>(WindowDetailDialog, {
      data: { detail },
      width: '640px',
      maxWidth: '95vw',
      autoFocus: 'first-tabbable',
    });
  }
}
