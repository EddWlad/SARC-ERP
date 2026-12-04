import { Component, computed, input, model, signal, viewChild } from '@angular/core';
import { provideNativeDateAdapter } from '@angular/material/core';
import { MatDatepicker, MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelect, MatSelectModule } from '@angular/material/select';

import { injectIsHandset } from '../handset';
import { isClosedMonday, isoDay, WeekOption, weekOptionOf } from './week-option';

/** Valor interno de la opción «Otra semana…»: nunca sale como valor del selector. */
const OTHER = '__other__';

/**
 * Selector compacto de semanas lunes-domingo para Tablero y Captura de Uptime (FR-150, FR-151). Muestra el rango
 * legible de cada semana y, en texto, si no tiene lecturas o está en revisión. Con `allowOther` agrega «Otra semana…»,
 * que abre un calendario que solo habilita lunes de semanas ya cerradas.
 */
@Component({
  selector: 'sarc-week-select',
  imports: [MatDatepickerModule, MatFormFieldModule, MatSelectModule],
  providers: [provideNativeDateAdapter()],
  template: `
    <mat-form-field
      appearance="outline"
      floatLabel="always"
      subscriptSizing="dynamic"
      class="field"
      [class.wide]="handset()"
    >
      <mat-label>{{ label() }}</mat-label>
      <mat-select
        [value]="value()"
        [disabled]="disabled()"
        [attr.aria-busy]="loading()"
        (selectionChange)="onChange($event.value)"
      >
        <!-- El campo muestra solo el rango; la nota queda en la lista para que no se corte. -->
        <mat-select-trigger>{{ selectedLabel() }}</mat-select-trigger>
        @for (week of options(); track week.weekStart) {
          <mat-option [value]="week.weekStart">
            <span class="range">{{ week.label }}</span>
            @if (note(week); as text) {
              <span class="note">{{ text }}</span>
            }
          </mat-option>
        }
        @if (allowOther()) {
          <mat-option [value]="other">Otra semana…</mat-option>
        }
      </mat-select>
      <mat-hint>{{ shownHint() }}</mat-hint>
    </mat-form-field>

    <input
      class="picker-anchor"
      tabindex="-1"
      aria-hidden="true"
      [matDatepicker]="picker"
      [matDatepickerFilter]="eligible"
      (dateChange)="onPicked($event.value)"
    />
    <mat-datepicker #picker (closed)="returnFocus()" />
  `,
  styles: `
    :host {
      display: inline-block;
      position: relative;
    }

    /* Ancho fijo: varios selectores en fila quedan alineados aunque sus ayudas tengan largos distintos. */
    .field {
      width: 260px;
    }

    .field.wide {
      width: 100%;
    }

    :host:has(.wide) {
      display: block;
      width: 100%;
    }

    .range {
      display: block;
    }

    .note {
      display: block;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    .picker-anchor {
      position: absolute;
      inset: 0 auto auto 0;
      width: 0;
      height: 0;
      opacity: 0;
      pointer-events: none;
      border: 0;
      padding: 0;
    }
  `,
})
export class WeekSelect {
  readonly weeks = input.required<readonly WeekOption[]>();
  /** Lunes elegido, ISO yyyy-MM-dd. */
  readonly value = model<string | null>(null);
  readonly label = input('Semana');
  readonly allowOther = input(false);
  readonly hint = input<string | null>(null);
  readonly loading = input(false);

  protected readonly other = OTHER;
  protected readonly handset = injectIsHandset();
  private readonly picker = viewChild.required(MatDatepicker);
  private readonly select = viewChild.required(MatSelect);
  /** Semanas que el usuario eligió en el calendario y aún no vienen en la lista. */
  private readonly extra = signal<readonly WeekOption[]>([]);

  protected readonly options = computed<readonly WeekOption[]>(() => {
    const known = new Set(this.weeks().map((week) => week.weekStart));
    const added = this.extra().filter((week) => !known.has(week.weekStart));
    return [...this.weeks(), ...added].sort((a, b) => b.weekStart.localeCompare(a.weekStart));
  });

  protected readonly selectedLabel = computed(
    () => this.options().find((week) => week.weekStart === this.value())?.label ?? '',
  );

  protected readonly disabled = computed(
    () => this.loading() || (this.options().length === 0 && !this.allowOther()),
  );

  protected readonly shownHint = computed(() => {
    if (this.loading()) {
      return 'Cargando semanas';
    }
    if (this.options().length === 0 && !this.allowOther()) {
      return 'No hay semanas con datos para estos filtros';
    }
    return this.hint() ?? '';
  });

  /** Solo lunes de semanas cerradas. */
  protected readonly eligible = (day: Date | null): boolean =>
    day !== null && isClosedMonday(day, new Date());

  protected note(week: WeekOption): string | null {
    if (week.hasReadings === false) {
      return 'Sin lecturas';
    }
    return week.officialStatus === 'IN_REVIEW' ? 'En revisión' : null;
  }

  protected onChange(chosen: string): void {
    if (chosen === OTHER) {
      // El selector sigue mostrando la semana vigente mientras se elige otra en el calendario.
      this.select().value = this.value();
      this.picker().open();
      return;
    }
    this.value.set(chosen);
  }

  protected onPicked(day: Date | null): void {
    if (day === null) {
      return;
    }
    const week = weekOptionOf(day);
    if (!this.weeks().some((known) => known.weekStart === week.weekStart)) {
      this.extra.update((list) => [...list, week]);
    }
    this.value.set(isoDay(day));
  }

  protected returnFocus(): void {
    this.select().focus();
  }
}
