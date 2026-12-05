import { Component, input, linkedSignal, output, signal, viewChild } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatChipListbox, MatChipsModule } from '@angular/material/chips';
import { provideNativeDateAdapter } from '@angular/material/core';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { LucideFilterX } from '@lucide/angular';

import { ScopeConnectorResponse } from '../../../../core/api/generated';
import { WeekSelect } from '../../../../shared/ui/week-select/week-select';
import { WeekOption } from '../../../../shared/ui/week-select/week-option';
import {
  BRAND_LABELS,
  BRANDS,
  NETWORK_LABELS,
  NETWORKS,
  TYPE_LABELS,
  TYPES,
} from '../../../../shared/vocabulary/charging-infrastructure';
import { UptimeFilters } from '../../application/dashboard-facade';
import { ConnectorFilter } from '../connector-filter/connector-filter';

type PeriodChoice = 'LATEST' | 'OFFICIAL' | 'ROLLING_24H' | 'ROLLING_7D' | 'ROLLING_30D' | 'CUSTOM';

const PERIOD_LABELS: Readonly<Record<PeriodChoice, string>> = {
  LATEST: 'Más reciente',
  OFFICIAL: 'Semanas oficiales',
  ROLLING_24H: 'Últimas 24 horas',
  ROLLING_7D: 'Últimos 7 días',
  ROLLING_30D: 'Últimos 30 días',
  CUSTOM: 'Personalizado',
};

const NO_PERIOD = {
  periodKind: undefined,
  periodType: undefined,
  from: undefined,
  to: undefined,
  referenceWeek: undefined,
  temporalSection: undefined,
};
const MAX_PERIOD_DAYS = 366;
const DAY_MS = 86_400_000;

const isoDate = (date: Date): string =>
  [
    date.getFullYear(),
    String(date.getMonth() + 1).padStart(2, '0'),
    String(date.getDate()).padStart(2, '0'),
  ].join('-');

const shiftMonday = (monday: string, weeks: number): string => {
  const [year, month, day] = monday.split('-').map(Number);
  return isoDate(new Date(year, month - 1, day + 7 * weeks));
};

/** Periodo en chips y filtros en una fila, el mismo patron de la barra de Consumo. */
@Component({
  selector: 'sarc-uptime-filter-bar',
  imports: [
    MatButtonModule,
    MatChipsModule,
    MatDatepickerModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    LucideFilterX,
    ConnectorFilter,
    WeekSelect,
  ],
  providers: [provideNativeDateAdapter()],
  template: `
    <div class="period">
      <mat-chip-listbox aria-label="Período" [value]="choice()" (change)="choose($event.value)">
        @for (option of choices; track option) {
          <mat-chip-option [value]="option">
            {{ labels[option] }}
          </mat-chip-option>
        }
      </mat-chip-listbox>
      @if (choice() === 'ROLLING_7D') {
        <sarc-week-select
          label="Semana"
          [weeks]="weeks()"
          [loading]="weeksLoading()"
          [value]="filters().referenceWeek ?? null"
          (valueChange)="weekChanged($event)"
        />
      }
      @if (choice() === 'OFFICIAL') {
        <div class="official" role="group" aria-label="Rango de semanas oficiales">
          <sarc-week-select
            label="Desde la semana"
            hint="Vacío: desde el primer informe semanal oficial"
            [weeks]="weeks()"
            [loading]="weeksLoading()"
            [value]="officialFrom()"
            (valueChange)="officialChanged($event, officialTo())"
          />
          <sarc-week-select
            label="Hasta la semana"
            hint="Vacío: hasta la última semana cerrada"
            [weeks]="weeks()"
            [loading]="weeksLoading()"
            [value]="officialTo()"
            (valueChange)="officialChanged(officialFrom(), $event)"
          />
        </div>
        @if (rangeError(); as message) {
          <p class="range-error" role="alert">{{ message }}</p>
        }
      }
      @if (choice() === 'CUSTOM') {
        <mat-form-field
          floatLabel="always"
          appearance="outline"
          subscriptSizing="dynamic"
          class="range"
        >
          <mat-label>Rango de fechas</mat-label>
          <mat-date-range-input [rangePicker]="picker">
            <input matStartDate placeholder="Desde" (dateChange)="start.set($event.value)" />
            <input matEndDate placeholder="Hasta" (dateChange)="onEnd($event.value)" />
          </mat-date-range-input>
          <mat-datepicker-toggle matIconSuffix [for]="picker" />
          <mat-date-range-picker #picker />
          @if (rangeError(); as message) {
            <mat-error>{{ message }}</mat-error>
          }
        </mat-form-field>
      }
    </div>
    @if (applied()) {
      <p class="applied">{{ applied() }}</p>
    }
    <section class="fields" aria-label="Filtros">
      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Red</mat-label>
        <mat-select
          [value]="filters().network ?? ''"
          (selectionChange)="filtersChange.emit({ network: $event.value })"
        >
          <mat-option value="">Todas</mat-option>
          @for (network of networks; track network) {
            <mat-option [value]="network">{{ networkLabels[network] }}</mat-option>
          }
        </mat-select>
      </mat-form-field>

      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Tipo</mat-label>
        <mat-select
          [value]="filters().type ?? ''"
          (selectionChange)="filtersChange.emit({ type: $event.value })"
        >
          <mat-option value="">Todos</mat-option>
          @for (type of types; track type) {
            <mat-option [value]="type">{{ typeLabels[type] }}</mat-option>
          }
        </mat-select>
      </mat-form-field>

      <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
        <mat-label>Marca</mat-label>
        <mat-select
          [value]="filters().brand ?? ''"
          (selectionChange)="filtersChange.emit({ brand: $event.value })"
        >
          <mat-option value="">Todas</mat-option>
          @for (brand of brands; track brand) {
            <mat-option [value]="brand">{{ brandLabels[brand] }}</mat-option>
          }
        </mat-select>
      </mat-form-field>

      <sarc-connector-filter
        [options]="scope()"
        [equipmentId]="filters().equipmentId ?? ''"
        [connectorId]="filters().connectorId ?? ''"
        (equipmentChange)="filtersChange.emit({ equipmentId: $event, connectorId: undefined })"
        (connectorChange)="filtersChange.emit({ connectorId: $event })"
        (searched)="searched.emit($event)"
      />

      @if (hasFilters()) {
        <button matButton type="button" class="clear" (click)="clear()">
          <svg lucideFilterX [size]="18"></svg>
          Limpiar filtros
        </button>
      }
    </section>
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-3);
      margin-bottom: var(--sarc-space-5);
    }

    .period {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: var(--sarc-space-2) var(--sarc-space-4);
    }

    .range {
      min-width: 260px;
    }

    /* «Desde» y «Hasta» van juntos: si no caben al lado de los chips, bajan los dos. */
    .official {
      display: flex;
      flex-wrap: wrap;
      align-items: flex-start;
      gap: var(--sarc-space-2) var(--sarc-space-4);
    }

    .official:has(.wide) {
      flex-basis: 100%;
    }

    .applied {
      margin: calc(-1 * var(--sarc-space-1)) 0 0;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-medium);
    }

    .range-error {
      margin: 0;
      color: var(--mat-sys-error);
      font: var(--mat-sys-body-small);
    }

    .fields {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(136px, 1fr));
      gap: var(--sarc-space-3);
      // Arriba y no al centro: una ayuda bajo un campo no debe subir su contorno respecto de los demás.
      align-items: start;
    }

    // Botón de 40px centrado sobre el contorno de 56px de los campos.
    .clear {
      justify-self: start;
      margin-top: var(--sarc-space-2);
    }
  `,
})
export class UptimeFilterBar {
  readonly filters = input.required<UptimeFilters>();
  readonly scope = input.required<readonly ScopeConnectorResponse[]>();
  readonly hasFilters = input.required<boolean>();
  /** Semanas con datos para los filtros activos; las da la fachada del tablero. */
  readonly weeks = input<readonly WeekOption[]>([]);
  readonly weeksLoading = input(false);
  /** Período aplicado, en texto bajo los chips (FR-153). */
  readonly applied = input('');
  readonly filtersChange = output<Partial<UptimeFilters>>();
  readonly cleared = output<void>();
  readonly searched = output<string>();

  protected readonly choices = Object.keys(PERIOD_LABELS) as PeriodChoice[];
  protected readonly labels = PERIOD_LABELS;
  protected readonly networks = NETWORKS;
  protected readonly networkLabels = NETWORK_LABELS;
  protected readonly types = TYPES;
  protected readonly typeLabels = TYPE_LABELS;
  protected readonly brands = BRANDS;
  protected readonly brandLabels = BRAND_LABELS;
  protected readonly choice = signal<PeriodChoice>('LATEST');
  private readonly listbox = viewChild.required(MatChipListbox);
  protected readonly start = signal<Date | null>(null);
  protected readonly rangeError = signal<string | undefined>(undefined);
  /** «Semanas oficiales»: lunes de la primera y de la última semana; vacíos = todo el histórico (R12). */
  // Siguen a los filtros aplicados: si la fachada descarta un rango sin datos, los selectores se vacían.
  protected readonly officialFrom = linkedSignal<string | null>(() => {
    const filters = this.filters();
    return filters.periodKind === 'OFFICIAL' ? (filters.from ?? null) : null;
  });
  protected readonly officialTo = linkedSignal<string | null>(() => {
    const filters = this.filters();
    return filters.periodKind === 'OFFICIAL' && filters.to ? shiftMonday(filters.to, -1) : null;
  });

  protected choose(choice: PeriodChoice | undefined): void {
    // Un chip ya elegido no se deselecciona: siempre hay un periodo. Sigue seleccionable para que conserve
    // aria-selected="true" (FR-153); si se pulsa otra vez, la lista vuelve a marcarlo.
    if (choice === undefined) {
      this.listbox().value = this.choice();
      return;
    }
    this.choice.set(choice);
    this.rangeError.set(undefined);
    this.officialFrom.set(null);
    this.officialTo.set(null);
    if (choice === 'LATEST') {
      this.filtersChange.emit(NO_PERIOD);
    } else if (choice === 'OFFICIAL') {
      this.filtersChange.emit({ ...NO_PERIOD, periodKind: 'OFFICIAL' });
    } else if (choice !== 'CUSTOM') {
      this.filtersChange.emit({ ...NO_PERIOD, periodKind: 'PROVISIONAL', periodType: choice });
    }
  }

  /** El rango elegido incluye el ultimo dia; la API espera el dia siguiente, exclusivo. */
  protected onEnd(end: Date | null): void {
    const start = this.start();
    if (start === null || end === null) return;
    const next = new Date(end.getFullYear(), end.getMonth(), end.getDate() + 1);
    if (Math.round((next.getTime() - start.getTime()) / DAY_MS) > MAX_PERIOD_DAYS) {
      this.rangeError.set(`El período no puede superar ${MAX_PERIOD_DAYS} días`);
      return;
    }
    this.rangeError.set(undefined);
    this.filtersChange.emit({ ...NO_PERIOD, from: isoDate(start), to: isoDate(next) });
  }

  protected weekChanged(week: string | null): void {
    this.filtersChange.emit({
      ...NO_PERIOD,
      periodKind: 'PROVISIONAL',
      periodType: 'ROLLING_7D',
      referenceWeek: week ?? undefined,
    });
  }

  /** Con las dos semanas se aplica el rango; el fin va como el lunes siguiente, exclusivo. */
  protected officialChanged(from: string | null, to: string | null): void {
    this.officialFrom.set(from);
    this.officialTo.set(to);
    if (from && to && from > to) {
      this.rangeError.set('«Desde la semana» no puede ser posterior a «Hasta la semana».');
      return;
    }
    this.rangeError.set(undefined);
    if (from === null && to === null) {
      this.filtersChange.emit({ ...NO_PERIOD, periodKind: 'OFFICIAL' });
      return;
    }
    // Un extremo vacío es la primera o la última semana con datos de la lista.
    const starts = this.weeks()
      .map((week) => week.weekStart)
      .sort();
    const first = from ?? starts[0] ?? to;
    const last = to ?? starts.at(-1) ?? from;
    if (!first || !last) return;
    this.filtersChange.emit({
      ...NO_PERIOD,
      periodKind: 'OFFICIAL',
      from: first,
      to: shiftMonday(last, 1),
    });
  }

  protected clear(): void {
    this.choice.set('LATEST');
    this.start.set(null);
    this.officialFrom.set(null);
    this.officialTo.set(null);
    this.rangeError.set(undefined);
    this.cleared.emit();
  }
}
