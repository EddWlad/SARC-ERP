import { Component, input, output } from '@angular/core';

import { WindowDayRowResponse, WindowDaySliceResponse } from '../../../../core/api/generated';
import { STATE_BADGES, STATE_LABELS } from '../../domain/intermittency-labels';
import { formatDay } from '../../domain/intermittency-time';
import { commentLines, endTimeText, pairAriaLabel, sliceLimit } from '../../domain/window-days';

/**
 * Pantallas estrechas: una tarjeta por fecha y cargador con su comentario autorizado, la lista de pares
 * «n · inicio a fin · estado» y el total, como las tarjetas de Consumo (FR-008).
 */
@Component({
  selector: 'sarc-window-day-cards',
  template: `
    <ul class="cards" aria-label="Ventanas por fecha y cargador">
      @for (row of rows(); track row.day + row.equipmentId) {
        <li class="card">
          <div class="card-head">
            <div>
              <strong>{{ row.name }}</strong>
              <span class="muted block"
                >{{ dayText(row.day) }} · {{ row.code ?? 'Sin código' }}</span
              >
            </div>
            <span class="total">
              <strong>{{ row.confirmedText }}</strong>
              <span class="muted block">{{ row.confirmedMinutes }} min confirmados</span>
            </span>
          </div>
          @for (line of lines(row); track $index) {
            <span class="muted">{{ line }}</span>
          }
          <ol class="pairs">
            @for (slice of row.slices; track slice.windowId + slice.startTime) {
              <li>
                <button
                  type="button"
                  class="pair"
                  [attr.aria-label]="ariaLabel(row, slice)"
                  (click)="open.emit(slice.windowId)"
                >
                  <span class="number">{{ slice.pair }}</span>
                  <span>{{ slice.startTime }} a {{ endText(slice) }}</span>
                </button>
                @if (slice.state !== 'CONFIRMED') {
                  <span [class]="badges[slice.state]">{{ states[slice.state] }}</span>
                }
                @if (limit(slice); as mark) {
                  <span class="muted block">{{ mark }}</span>
                }
              </li>
            }
          </ol>
        </li>
      }
    </ul>
  `,
  styles: `
    @use '../../../../shared/ui/list-page';
    @use '../../../../shared/ui/badges';

    .total {
      text-align: end;
    }

    .pairs {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-2);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .pair {
      display: inline-flex;
      align-items: center;
      gap: var(--sarc-space-2);
      min-height: 44px;
      padding: 0 var(--sarc-space-2);
      border: 0;
      border-radius: var(--sarc-radius-sm);
      background: transparent;
      color: var(--mat-sys-primary);
      font: var(--mat-sys-label-large);
      cursor: pointer;
    }

    .pair:focus-visible {
      outline: 2px solid var(--mat-sys-primary);
      outline-offset: 1px;
    }

    .number {
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class WindowDayCards {
  readonly rows = input.required<readonly WindowDayRowResponse[]>();
  /** Identidad de la ventana cuyo detalle se pide. */
  readonly open = output<string>();

  protected readonly badges = STATE_BADGES;
  protected readonly states = STATE_LABELS;

  protected dayText(day: string): string {
    return formatDay(day);
  }

  protected lines(row: WindowDayRowResponse): string[] {
    return commentLines(row);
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
