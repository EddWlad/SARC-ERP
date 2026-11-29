import { Component, computed, input, output } from '@angular/core';
import { MatTableModule } from '@angular/material/table';

import { WindowDayRowResponse, WindowDaySliceResponse } from '../../../../core/api/generated';
import { STATE_BADGES, STATE_LABELS } from '../../domain/intermittency-labels';
import { formatDay } from '../../domain/intermittency-time';
import {
  commentLines,
  endTimeText,
  pairAriaLabel,
  pairNumbers,
  sliceLimit,
} from '../../domain/window-days';

/**
 * Una fila por fecha y cargador con pares «Inicio n / Fin n» sin tope. Fecha, codigo y nombre quedan fijos al
 * desplazarse, asi que siempre se sabe a quien pertenecen las horas (FR-008). Cada hora es un boton que abre el
 * detalle de su ventana; el estado y los limites de dia van como texto, nunca solo como color (FR-004).
 */
@Component({
  selector: 'sarc-window-day-table',
  imports: [MatTableModule],
  template: `
    <div
      class="scroll"
      role="region"
      aria-label="Ventanas por fecha y cargador, con desplazamiento horizontal"
      tabindex="0"
    >
      <table mat-table [dataSource]="rows()" class="day-table">
        <ng-container matColumnDef="day" sticky>
          <th mat-header-cell *matHeaderCellDef>Fecha</th>
          <td mat-cell *matCellDef="let row">{{ dayText(row.day) }}</td>
        </ng-container>
        <ng-container matColumnDef="code" sticky>
          <th mat-header-cell *matHeaderCellDef>Código</th>
          <td mat-cell *matCellDef="let row">{{ row.code ?? '—' }}</td>
        </ng-container>
        <ng-container matColumnDef="name" sticky>
          <th mat-header-cell *matHeaderCellDef>Nombre</th>
          <td mat-cell *matCellDef="let row">
            <strong>{{ row.name }}</strong>
          </td>
        </ng-container>
        <ng-container matColumnDef="comment">
          <th mat-header-cell *matHeaderCellDef>Comentario</th>
          <td mat-cell *matCellDef="let row" class="comment">
            @for (line of lines(row); track $index) {
              <span class="block">{{ line }}</span>
            }
          </td>
        </ng-container>
        @for (pair of pairs(); track pair) {
          <ng-container [matColumnDef]="'start' + pair">
            <th mat-header-cell *matHeaderCellDef>Inicio {{ pair }}</th>
            <td mat-cell *matCellDef="let row">
              @if (sliceOf(row, pair); as slice) {
                <button
                  type="button"
                  class="time"
                  [attr.aria-label]="ariaLabel(row, slice)"
                  (click)="open.emit(slice.windowId)"
                >
                  {{ slice.startTime }}
                </button>
                @if (slice.state !== 'CONFIRMED') {
                  <span [class]="badges[slice.state]">{{ states[slice.state] }}</span>
                }
                @if (slice.continuesFromPreviousDay) {
                  <span class="muted block">Viene del día anterior</span>
                }
              }
            </td>
          </ng-container>
          <ng-container [matColumnDef]="'end' + pair">
            <th mat-header-cell *matHeaderCellDef>Fin {{ pair }}</th>
            <td mat-cell *matCellDef="let row">
              @if (sliceOf(row, pair); as slice) {
                <span class="end">{{ endText(slice) }}</span>
                @if (slice.pendingClose) {
                  <span class="muted block">{{ limit(slice) }}</span>
                } @else if (slice.continuesIntoNextDay) {
                  <span class="muted block">Continúa al día siguiente</span>
                }
              }
            </td>
          </ng-container>
        }
        <ng-container matColumnDef="total">
          <th mat-header-cell *matHeaderCellDef class="number">Total confirmado</th>
          <td mat-cell *matCellDef="let row" class="number">
            <strong>{{ row.confirmedText }}</strong>
            <span class="muted block">{{ row.confirmedMinutes }} min</span>
          </td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="columns()"></tr>
        <tr mat-row *matRowDef="let row; columns: columns()"></tr>
      </table>
    </div>
  `,
  styles: `
    @use '../../../../shared/ui/list-page';
    @use '../../../../shared/ui/badges';

    :host {
      display: block;
    }

    .scroll {
      overflow-x: auto;
      max-width: 100%;
    }

    .scroll:focus-visible {
      outline: 2px solid var(--mat-sys-primary);
      outline-offset: -2px;
    }

    .day-table {
      width: max-content;
      min-width: 100%;
    }

    .day-table th {
      white-space: nowrap;
      vertical-align: middle;
    }

    .day-table td {
      white-space: nowrap;
      vertical-align: top;
    }

    .day-table td {
      padding-block: var(--sarc-space-2);
    }

    // Las columnas fijas necesitan fondo propio para no mezclarse con lo que pasa por debajo.
    .day-table .mat-mdc-header-cell.mat-mdc-table-sticky,
    .day-table .mat-mdc-cell.mat-mdc-table-sticky {
      background: var(--mat-sys-surface);
    }

    // Mas especifico que la regla de las celdas: el comentario salta de linea y la fila crece, nunca se recorta.
    .day-table td.comment {
      min-width: 12rem;
      max-width: 20rem;
      overflow: visible;
      white-space: normal;
      overflow-wrap: anywhere;
    }

    .number {
      text-align: end;
    }

    // Sin relleno horizontal: la hora queda alineada con el texto de su encabezado.
    .time {
      padding: var(--sarc-space-1) 0;
      border: 0;
      border-radius: var(--sarc-radius-sm);
      background: transparent;
      color: var(--mat-sys-primary);
      font: var(--mat-sys-label-large);
      cursor: pointer;
    }

    .time:hover {
      background: var(--mat-sys-surface-container-high);
    }

    .time:focus-visible {
      outline: 2px solid var(--mat-sys-primary);
      outline-offset: 1px;
    }

    .end {
      display: inline-block;
      padding: var(--sarc-space-1) 0;
      font: var(--mat-sys-label-large);
    }
  `,
})
export class WindowDayTable {
  readonly rows = input.required<readonly WindowDayRowResponse[]>();
  readonly pairCount = input.required<number>();
  /** Identidad de la ventana cuyo detalle se pide. */
  readonly open = output<string>();

  protected readonly pairs = computed(() => pairNumbers(this.pairCount()));
  protected readonly columns = computed(() => [
    'day',
    'code',
    'name',
    'comment',
    ...this.pairs().flatMap((pair) => [`start${pair}`, `end${pair}`]),
    'total',
  ]);
  protected readonly badges = STATE_BADGES;
  protected readonly states = STATE_LABELS;

  protected dayText(day: string): string {
    return formatDay(day);
  }

  protected lines(row: WindowDayRowResponse): string[] {
    return commentLines(row);
  }

  protected sliceOf(row: WindowDayRowResponse, pair: number): WindowDaySliceResponse | undefined {
    return row.slices[pair - 1];
  }

  protected ariaLabel(row: WindowDayRowResponse, slice: WindowDaySliceResponse): string {
    return pairAriaLabel(row, slice);
  }

  protected endText(slice: WindowDaySliceResponse): string {
    return endTimeText(slice);
  }

  protected limit(slice: WindowDaySliceResponse): string {
    return sliceLimit(slice);
  }
}
