import { NgTemplateOutlet } from '@angular/common';
import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatPaginatorIntl, MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { LucideEllipsisVertical, LucidePlus, LucideSearch } from '@lucide/angular';
import { firstValueFrom } from 'rxjs';

import { SessionStore } from '../../../../core/auth/session-store';
import { SpanishPaginatorIntl } from '../../../../core/i18n/spanish-paginator-intl';
import { WIDE_DIALOG } from '../../../../shared/ui/dialog-sizes';
import { injectIsHandset } from '../../../../shared/ui/handset';
import { RefreshStatusIndicator } from '../../../../shared/ui/refresh-status/refresh-status';
import {
  REGISTRY_PAGE_SIZE,
  RegistryFacade,
  RegistryRecord,
  RegistrySortField,
} from '../../application/registry-facade';
import {
  BEFORE_START_MESSAGE,
  INCIDENT_TYPE_LABELS,
  networkLabel,
  PRIORITY_LABELS,
  TICKET_CONDITION_LABELS,
  Priority,
  IncidentType,
  TicketCondition,
} from '../../domain/incident-labels';
import { INCIDENT_EDITORS } from '../../domain/incident-permissions';
import { formatInstant } from '../../domain/incident-time';
import { MessageOptions } from '../../domain/incident-message';
import { MessageDialog } from '../message-dialog/message-dialog';
import { TicketCreateDialog } from '../ticket-create-dialog/ticket-create-dialog';

interface Column {
  readonly field: RegistrySortField;
  readonly label: string;
}

interface StateOption {
  readonly value: string;
  readonly label: string;
  readonly ticket: boolean;
  /** Solo la ven quienes pueden editar (FR-109). */
  readonly editorsOnly?: boolean;
}

const STATE_OPTIONS: readonly StateOption[] = [
  { value: 'OPEN', label: 'Abierto', ticket: true },
  { value: 'CLOSED', label: 'Cerrado', ticket: true },
  { value: 'TICKETLESS_RESOLVED', label: 'Sin ticket · Resuelta', ticket: false },
  { value: 'TICKETLESS_NO_ACTION', label: 'Sin ticket · Sin acción requerida', ticket: false },
  { value: 'ANNULLED', label: 'Anulada', ticket: false, editorsOnly: true },
];

/**
 * El «Registro» (FR-108 a FR-110): una sola lista de tickets e incidencias sin ticket, con «Todas / Con ticket / Sin
 * ticket», busqueda, filtros, orden por columna y pagina; tarjetas en pantallas angostas.
 */
@Component({
  selector: 'sarc-tickets-page',
  imports: [
    MatMenuModule,
    NgTemplateOutlet,
    LucideEllipsisVertical,
    MatButtonModule,
    MatButtonToggleModule,
    MatFormFieldModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSelectModule,
    MatTableModule,
    RouterLink,
    LucidePlus,
    LucideSearch,
    RefreshStatusIndicator,
  ],
  providers: [RegistryFacade, { provide: MatPaginatorIntl, useClass: SpanishPaginatorIntl }],
  template: `
    <header class="page-header">
      <div>
        <h1>Registro</h1>
        <p>
          Incidencias de equipos, del chatbot y de los elementos del sitio, con ticket o resueltas
          sin ticket.
        </p>
        <sarc-refresh-status [status]="facade.refresh" />
      </div>
      @if (canEdit) {
        <div class="header-actions">
          <button matButton="filled" type="button" (click)="createTicket()">
            <svg lucidePlus [size]="18" aria-hidden="true"></svg>
            Registrar incidencia
          </button>
        </div>
      }
    </header>

    <mat-button-toggle-group
      class="record-toggle"
      aria-label="Casos del registro"
      hideSingleSelectionIndicator
      [value]="facade.record()"
      (change)="facade.showRecord($event.value)"
    >
      @for (option of records; track option.value) {
        <mat-button-toggle [value]="option.value">{{ option.label }}</mat-button-toggle>
      }
    </mat-button-toggle-group>

    <section class="filters" aria-label="Filtros">
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Buscar</mat-label>
        <svg lucideSearch matPrefix [size]="18" class="prefix-icon" aria-hidden="true"></svg>
        <input
          matInput
          type="search"
          placeholder="Código o texto"
          [value]="facade.search()"
          (input)="onSearch($event)"
        />
      </mat-form-field>
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Estado</mat-label>
        <mat-select
          [value]="facade.state()"
          (selectionChange)="facade.filter('state', $event.value)"
        >
          <mat-option value="">Todos</mat-option>
          @for (option of stateOptions(); track option.value) {
            <mat-option [value]="option.value">{{ option.label }}</mat-option>
          }
        </mat-select>
      </mat-form-field>
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Tipo</mat-label>
        <mat-select
          [value]="facade.incidentType()"
          (selectionChange)="facade.filter('incidentType', $event.value)"
        >
          <mat-option value="">Todos</mat-option>
          @for (type of types; track type) {
            <mat-option [value]="type">{{ typeLabels[type] }}</mat-option>
          }
        </mat-select>
      </mat-form-field>
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Prioridad</mat-label>
        <mat-select
          [value]="facade.priority()"
          (selectionChange)="facade.filter('priority', $event.value)"
        >
          <mat-option value="">Todas</mat-option>
          @for (priority of priorities; track priority) {
            <mat-option [value]="priority">{{ priorityLabels[priority] }}</mat-option>
          }
        </mat-select>
        <mat-hint>Solo tickets</mat-hint>
      </mat-form-field>
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Red</mat-label>
        <mat-select
          [value]="facade.network()"
          (selectionChange)="facade.filter('network', $event.value)"
        >
          <mat-option value="">Todas</mat-option>
          @for (network of networks; track network) {
            <mat-option [value]="network">{{ network }}</mat-option>
          }
          <mat-option value="NONE">Sin red</mat-option>
        </mat-select>
      </mat-form-field>
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Condición</mat-label>
        <mat-select
          [value]="facade.condition()"
          (selectionChange)="facade.filter('condition', $event.value)"
        >
          <mat-option value="">Todas</mat-option>
          @for (condition of conditions; track condition) {
            <mat-option [value]="condition">{{ conditionLabels[condition] }}</mat-option>
          }
        </mat-select>
        <mat-hint>Solo tickets</mat-hint>
      </mat-form-field>
      @if (facade.hasFilters()) {
        <button matButton type="button" (click)="facade.clearFilters()">Limpiar filtros</button>
      }
    </section>

    @if (facade.notice(); as notice) {
      <p class="notice" role="status">
        {{ notice === 'TICKET_BEFORE_START' ? beforeStart : notice }}
      </p>
    }

    @if (facade.refreshFailed()) {
      <div class="refresh-alert" role="status">
        <p>No se pudo actualizar el listado. Se muestran los resultados anteriores.</p>
        <button matButton type="button" (click)="facade.load()">Reintentar</button>
      </div>
    }

    <section class="results" aria-label="Registro" [attr.aria-busy]="facade.loading()">
      @if (facade.loading()) {
        <mat-progress-bar mode="indeterminate" aria-label="Cargando el registro" />
      }

      @if (facade.failed()) {
        <div class="state" role="alert">
          <p>{{ facade.errorMessage() || 'No se pudo cargar el listado.' }}</p>
          <button matButton="tonal" type="button" (click)="facade.load()">Reintentar</button>
        </div>
      } @else if (!facade.loading() && facade.items().length === 0) {
        <div class="state">
          <p>No hay incidencias que coincidan con los filtros.</p>
        </div>
      } @else if (isHandset()) {
        <ul class="cards">
          @for (item of facade.items(); track item.id) {
            <li class="card">
              <div class="card-head">
                <a [routerLink]="link(item)">
                  <strong>{{ item.numberLabel }}</strong>
                </a>
                <span class="badge" [class]="badge(item.state)">{{ item.stateLabel }}</span>
                @if (item.kind === 'TICKET') {
                  <ng-container
                    [ngTemplateOutlet]="rowMenu"
                    [ngTemplateOutletContext]="{ $implicit: item }"
                  />
                }
              </div>
              <span>{{ item.elementLabel }}</span>
              <span class="muted">
                {{ item.incidentTypeLabel }} · {{ priorityText(item.priority) }} ·
                {{ network(item.network) }}
              </span>
              <span class="muted">
                {{ item.responsibleName || 'Sin responsable' }} · {{ instant(item.reportedAt) }}
              </span>
            </li>
          }
        </ul>
      } @else {
        <div class="table-wrap">
          <table mat-table [dataSource]="facade.items()" [trackBy]="trackById">
            @for (column of columns; track column.field) {
              <ng-container [matColumnDef]="column.field">
                <th mat-header-cell *matHeaderCellDef [attr.aria-sort]="ariaSort(column.field)">
                  <button type="button" class="sort" (click)="facade.sortBy(column.field)">
                    {{ column.label }}
                    @if (facade.sortField() === column.field) {
                      <span aria-hidden="true">{{ facade.sortDescending() ? '↓' : '↑' }}</span>
                    }
                  </button>
                </th>
                <td mat-cell *matCellDef="let item">
                  @switch (column.field) {
                    @case ('CODE') {
                      <a [routerLink]="link(item)">{{ item.numberLabel }}</a>
                    }
                    @case ('TYPE') {
                      {{ item.incidentTypeLabel }}
                    }
                    @case ('NETWORK') {
                      {{ network(item.network) }}
                    }
                    @case ('STATE') {
                      <span class="badge" [class]="badge(item.state)">{{ item.stateLabel }}</span>
                    }
                    @case ('PRIORITY') {
                      {{ priorityText(item.priority) }}
                    }
                    @case ('RESPONSIBLE') {
                      {{ item.responsibleName || '—' }}
                    }
                    @case ('REPORTED_AT') {
                      {{ instant(item.reportedAt) }}
                    }
                    @case ('LAST_ACTIVITY') {
                      {{ instant(item.lastActivityAt) }}
                    }
                  }
                </td>
              </ng-container>
            }
            <ng-container matColumnDef="element">
              <th mat-header-cell *matHeaderCellDef>Elemento</th>
              <td mat-cell *matCellDef="let item">{{ item.elementLabel }}</td>
            </ng-container>
            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef><span class="sr-only">Acciones</span></th>
              <td mat-cell *matCellDef="let item">
                @if (item.kind === 'TICKET') {
                  <ng-container
                    [ngTemplateOutlet]="rowMenu"
                    [ngTemplateOutletContext]="{ $implicit: item }"
                  />
                }
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="displayed"></tr>
            <tr mat-row *matRowDef="let row; columns: displayed"></tr>
          </table>
        </div>
      }

      <ng-template #rowMenu let-ticket>
        <button
          matIconButton
          type="button"
          [matMenuTriggerFor]="actionsMenu"
          [matMenuTriggerData]="{ ticket }"
          [attr.aria-label]="'Acciones de ' + ticket.numberLabel"
        >
          <svg lucideEllipsisVertical [size]="18" aria-hidden="true"></svg>
        </button>
      </ng-template>
      <mat-menu #actionsMenu="matMenu" xPosition="before">
        <ng-template matMenuContent let-ticket="ticket">
          <button mat-menu-item type="button" (click)="openMessage(ticket)">
            Mensaje para WhatsApp
          </button>
        </ng-template>
      </mat-menu>

      <mat-paginator
        [length]="facade.total()"
        [pageIndex]="facade.page()"
        [pageSize]="pageSize"
        [hidePageSize]="true"
        [showFirstLastButtons]="true"
        (page)="onPage($event)"
      />
    </section>
  `,
  styles: `
    @use '../../../../shared/ui/list-page';
    @use '../../../../shared/ui/badges';

    :host {
      display: block;
      --sarc-filter-columns: repeat(auto-fit, minmax(12rem, 1fr));
    }

    .record-toggle {
      margin-bottom: var(--sarc-space-3);
      max-width: 100%;
    }

    .sort {
      padding: 0;
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      cursor: pointer;
    }

    .notice {
      margin: 0 0 var(--sarc-space-3);
      padding: var(--sarc-space-3) var(--sarc-space-4);
      border-radius: var(--sarc-radius-md);
      background: var(--mat-sys-secondary-container);
      color: var(--mat-sys-on-secondary-container);
    }

    .table-wrap {
      overflow-x: auto;
    }

    .cards {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-3);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .card {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-1);
      padding: var(--sarc-space-3) var(--sarc-space-4);
      border: 1px solid var(--mat-sys-outline-variant);
      border-radius: var(--mat-sys-corner-medium);
    }

    .sr-only {
      position: absolute;
      width: 1px;
      height: 1px;
      overflow: hidden;
      clip-path: inset(50%);
    }

    .card-head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: var(--sarc-space-2);
    }

    .muted {
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class TicketsPage {
  protected readonly facade = inject(RegistryFacade);
  private readonly dialog = inject(MatDialog);
  protected readonly isHandset = injectIsHandset();
  protected readonly canEdit = inject(SessionStore).hasAnyRole(INCIDENT_EDITORS);

  protected readonly pageSize = REGISTRY_PAGE_SIZE;
  protected readonly records: readonly { value: RegistryRecord; label: string }[] = [
    { value: 'ALL', label: 'Todas' },
    { value: 'TICKET', label: 'Con ticket' },
    { value: 'TICKETLESS', label: 'Sin ticket' },
  ];
  protected readonly beforeStart = BEFORE_START_MESSAGE;
  protected readonly typeLabels = INCIDENT_TYPE_LABELS;
  protected readonly types = Object.keys(INCIDENT_TYPE_LABELS) as IncidentType[];
  protected readonly priorityLabels = PRIORITY_LABELS;
  protected readonly priorities = Object.keys(PRIORITY_LABELS) as Priority[];
  protected readonly conditionLabels = TICKET_CONDITION_LABELS;
  protected readonly conditions = Object.keys(TICKET_CONDITION_LABELS) as TicketCondition[];
  protected readonly networks = ['KIA', 'JAC', 'CONECTZ'];

  /** El elemento afectado no se ordena (FR-061). */
  protected readonly columns: readonly Column[] = [
    { field: 'CODE', label: 'Número' },
    { field: 'TYPE', label: 'Tipo' },
    { field: 'NETWORK', label: 'Red' },
    { field: 'STATE', label: 'Estado' },
    { field: 'PRIORITY', label: 'Prioridad' },
    { field: 'RESPONSIBLE', label: 'Responsable' },
    { field: 'REPORTED_AT', label: 'Aviso' },
    { field: 'LAST_ACTIVITY', label: 'Actualizado' },
  ];
  protected readonly displayed = [
    'CODE',
    'element',
    'TYPE',
    'NETWORK',
    'STATE',
    'PRIORITY',
    'RESPONSIBLE',
    'REPORTED_AT',
    'LAST_ACTIVITY',
    'actions',
  ];

  private searchTimer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    void this.facade.load();
  }

  /** Registrar un ticket se hace en un diálogo, como «Nuevo equipo» en Inventario; al crear abre el ticket nuevo. */
  protected async createTicket(): Promise<void> {
    await firstValueFrom(
      this.dialog
        .open<TicketCreateDialog, undefined, string>(TicketCreateDialog, {
          ...WIDE_DIALOG,
          autoFocus: 'first-tabbable',
        })
        .afterClosed(),
    );
  }

  /**
   * Abre el mensaje para WhatsApp de un ticket de la fila: lo pueden abrir los cinco roles y copiar no cambia nada.
   * Registrar el envío se hace desde el detalle del ticket, que es donde se puede actualizar.
   */
  protected async openMessage(ticket: { id: string }): Promise<void> {
    await firstValueFrom(
      this.dialog
        .open(MessageDialog, {
          ...WIDE_DIALOG,
          data: {
            load: (options: MessageOptions) => this.facade.message(ticket.id, options),
          },
        })
        .afterClosed(),
    );
  }

  protected trackById = (_: number, ticket: { id: string }) => ticket.id;

  /** Una incidencia sin ticket no tiene prioridad. */
  protected priorityText(priority: Priority | null | undefined): string {
    return priority ? PRIORITY_LABELS[priority] : '—';
  }

  /** Los estados que se pueden filtrar segun lo que se esta viendo; «Anulada» solo para editores. */
  protected stateOptions(): readonly StateOption[] {
    const record = this.facade.record();
    return STATE_OPTIONS.filter(
      (option) =>
        (!option.editorsOnly || this.canEdit) &&
        (record === 'ALL' || (record === 'TICKET') === option.ticket),
    );
  }

  /** Un ticket va a su detalle y una incidencia sin ticket al suyo. */
  protected link(item: { kind: string; id: string }): string[] {
    return item.kind === 'TICKET' ? ['..', 'tickets', item.id] : ['sin-ticket', item.id];
  }

  /** Abierto se destaca; cerrada o anulada, no; sin ticket resuelta es informativa. */
  protected badge(state: string): string {
    if (state === 'OPEN') return 'badge-warn';
    if (state === 'CLOSED' || state === 'ANNULLED') return 'badge-off';
    return 'badge-info';
  }

  protected network = networkLabel;
  protected instant = formatInstant;

  protected ariaSort(field: RegistrySortField): 'ascending' | 'descending' | 'none' {
    if (this.facade.sortField() !== field) return 'none';
    return this.facade.sortDescending() ? 'descending' : 'ascending';
  }

  protected onSearch(event: Event): void {
    const text = (event.target as HTMLInputElement).value;
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => this.facade.searchFor(text), 300);
  }

  protected onPage(event: PageEvent): void {
    this.facade.goToPage(event.pageIndex);
  }
}
