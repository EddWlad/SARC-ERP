import { formatDate } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { firstValueFrom } from 'rxjs';

import { WeeklyCandidate, WeeklyCaseItem } from '../../../../core/api/generated';
import { weekOptionOf } from '../../../../shared/ui/week-select/week-option';
import {
  isBatchable,
  WeeklyCasesFacade,
  WeeklyReason,
} from '../../application/weekly-cases-facade';
import { WEEKLY_LABELS } from '../../domain/uptime-labels';
import {
  WeeklyDecisionData,
  WeeklyDecisionDialog,
  WeeklyDecisionResult,
} from '../weekly-decision-dialog/weekly-decision-dialog';

const REASON_LABELS: Readonly<Record<WeeklyReason, string>> = {
  DUPLICATE: 'Duplicado',
  NO_REFERENCE_WEEK: 'Sin semana de referencia',
  INCOHERENT_WEEK: 'Semana incoherente',
};

/**
 * «Casos semanales» de Revision (FR-123, FR-124): duplicados, lecturas sin semana y semanas incoherentes con sus
 * candidatas, decisiones individuales y lote por via para los de igual porcentaje. Disponible antes y despues de
 * aplicar el reconocimiento: se pueden dejar resueltos los duplicados antes de habilitar la vista oficial.
 */
@Component({
  selector: 'sarc-weekly-cases',
  imports: [MatButtonModule, MatCheckboxModule, MatChipsModule, MatProgressBarModule],
  providers: [WeeklyCasesFacade],
  template: `
    <section class="weekly-cases" aria-labelledby="weekly-cases-title">
      <h2 id="weekly-cases-title">Casos semanales</h2>
      @if (showControls()) {
        <p class="note">
          Lecturas del informe semanal que no se pueden reconocer solas. Decida cada caso con su
          justificación; ninguna lectura cambia.
        </p>

        <div class="toolbar">
          <mat-chip-listbox
            aria-label="Motivo del caso"
            [value]="facade.reason()"
            (change)="facade.filterByReason($event.value ?? '')"
          >
            <mat-chip-option value="">Todos ({{ facade.total() }})</mat-chip-option>
            <mat-chip-option value="DUPLICATE">
              {{ reasons.DUPLICATE }} ({{ facade.totals().duplicate }})
            </mat-chip-option>
            <mat-chip-option value="NO_REFERENCE_WEEK">
              {{ reasons.NO_REFERENCE_WEEK }} ({{ facade.totals().noReferenceWeek }})
            </mat-chip-option>
            <mat-chip-option value="INCOHERENT_WEEK">
              {{ reasons.INCOHERENT_WEEK }} ({{ facade.totals().incoherentWeek }})
            </mat-chip-option>
          </mat-chip-listbox>
          <mat-checkbox
            [checked]="facade.samePercent()"
            (change)="facade.setSamePercent($event.checked)"
          >
            Mismo porcentaje
          </mat-checkbox>
          @if (facade.selectable().length > 0) {
            <mat-checkbox
              [checked]="allSelected()"
              [indeterminate]="facade.selected().size > 0 && !allSelected()"
              (change)="$event.checked ? facade.selectAll() : facade.clearSelection()"
            >
              Seleccionar todos los de igual porcentaje
            </mat-checkbox>
          }
          <button
            matButton="filled"
            type="button"
            [disabled]="facade.selected().size === 0 || facade.busy()"
            (click)="resolveBatch()"
          >
            Resolver en lote ({{ facade.selected().size }})
          </button>
        </div>
      }

      @if (facade.loading()) {
        <mat-progress-bar mode="indeterminate" aria-label="Cargando casos semanales" />
      }
      @if (facade.error(); as message) {
        <div class="form-alert" role="alert">
          <p>{{ message }}</p>
        </div>
      }
      @if (facade.batch(); as batch) {
        <div class="batch-result" role="status">
          <p>
            Aplicados {{ batch.applied }} · Siguen en revisión
            {{ batch.keptInReview.length + batch.rejected.length }}
          </p>
          @if (batch.keptInReview.length + batch.rejected.length > 0) {
            <ul>
              @for (item of batch.keptInReview; track item.connectorId + item.referenceWeek) {
                <li>{{ week(item.referenceWeek) }}: la vía deja más de una candidata</li>
              }
              @for (item of batch.rejected; track item.connectorId + item.referenceWeek) {
                <li>
                  {{ week(item.referenceWeek) }}:
                  {{
                    item.reason === 'PERCENT_DIFFERS'
                      ? 'los porcentajes son distintos; decida el caso por separado'
                      : 'el caso cambió; consúltelo de nuevo'
                  }}
                </li>
              }
            </ul>
          }
        </div>
      }

      @if (facade.matching() > facade.items().length) {
        <p class="note">
          Se muestran {{ facade.items().length }} de {{ facade.matching() }} casos: filtre por
          motivo para ver el resto.
        </p>
      }
      @if (!facade.loading() && facade.items().length === 0) {
        <p class="empty">No hay casos semanales por revisar.</p>
      } @else {
        <div class="scroll">
          <table class="cases" aria-label="Casos semanales">
            <thead>
              <tr>
                <th scope="col"><span class="sarc-visually-hidden">Seleccionar</span></th>
                <th scope="col">Conector</th>
                <th scope="col">Semana</th>
                <th scope="col">Motivo</th>
                <th scope="col">Mismo porcentaje</th>
                <th scope="col">Candidatas</th>
              </tr>
            </thead>
            <tbody>
              @for (item of facade.items(); track item.caseId) {
                <tr>
                  <td>
                    @if (batchable(item)) {
                      <mat-checkbox
                        [checked]="facade.selected().has(item.caseId)"
                        [aria-label]="'Seleccionar ' + item.connectorLabel"
                        (change)="facade.toggle(item.caseId)"
                      />
                    }
                  </td>
                  <td data-label="Conector">{{ item.connectorLabel }}</td>
                  <td data-label="Semana">
                    {{ item.referenceWeek ? week(item.referenceWeek) : 'Sin semana' }}
                  </td>
                  <td data-label="Motivo">{{ reasons[item.reason] }}</td>
                  <td data-label="Mismo porcentaje">{{ item.samePercent ? 'Sí' : 'No' }}</td>
                  <td data-label="Candidatas">
                    <details>
                      <summary>{{ item.candidates.length }} candidatas</summary>
                      @if (item.previousDecision; as previous) {
                        <p class="note">
                          Decisión anterior, candidatas cambiaron: {{ previous.justification }}
                        </p>
                      }
                      <ul class="candidates">
                        @for (candidate of item.candidates; track candidate.measurementId) {
                          <li>
                            <span>
                              {{
                                candidate.route === 'CAPTURE'
                                  ? labels.sourceCapture
                                  : labels.sourceReportFile
                              }}
                              · {{ percent(candidate.percent) }} ·
                              {{ window(candidate.realStart, candidate.realEnd) }}
                            </span>
                            @if (item.reason === 'DUPLICATE') {
                              <button
                                matButton
                                type="button"
                                [disabled]="facade.busy()"
                                (click)="choose(item, candidate.measurementId)"
                              >
                                Elegir esta
                              </button>
                            } @else if (acceptable(item, candidate)) {
                              <button
                                matButton
                                type="button"
                                [disabled]="facade.busy()"
                                (click)="accept(item, candidate.measurementId)"
                              >
                                Aceptar como oficial
                              </button>
                            }
                          </li>
                        }
                      </ul>
                      <div class="actions">
                        @if (item.reason === 'NO_REFERENCE_WEEK') {
                          <button
                            matButton="tonal"
                            type="button"
                            [disabled]="facade.busy()"
                            (click)="assign(item)"
                          >
                            Asignar semana
                          </button>
                        } @else {
                          <button
                            matButton="outlined"
                            type="button"
                            [disabled]="facade.busy()"
                            (click)="keep(item)"
                          >
                            Dejar fuera del informe semanal
                          </button>
                        }
                      </div>
                    </details>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </section>
  `,
  styles: `
    @use '../../../../shared/ui/dialog-form';

    :host {
      display: block;
    }

    .weekly-cases {
      margin-block: var(--sarc-space-4);
    }

    h2 {
      margin: 0 0 var(--sarc-space-2);
      font: var(--mat-sys-title-medium);
    }

    .note,
    .empty {
      margin: 0 0 var(--sarc-space-3);
    }

    .empty {
      color: var(--mat-sys-on-surface-variant);
    }

    .form-alert {
      margin-bottom: var(--sarc-space-3);
    }

    .toolbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: var(--sarc-space-2) var(--sarc-space-4);
      margin-bottom: var(--sarc-space-3);
    }

    .scroll {
      overflow-x: auto;
    }

    .cases {
      width: 100%;
      border-collapse: collapse;

      th,
      td {
        padding: var(--sarc-space-2) var(--sarc-space-3);
        border-bottom: 1px solid var(--mat-sys-outline-variant);
        text-align: start;
        vertical-align: top;
      }

      th {
        color: var(--mat-sys-on-surface-variant);
        font: var(--mat-sys-label-large);
      }
    }

    @media (max-width: 600px) {
      .cases {
        thead {
          position: absolute;
          width: 1px;
          height: 1px;
          overflow: hidden;
          clip-path: inset(50%);
        }

        tr {
          display: grid;
          padding-block: var(--sarc-space-2);
          border-bottom: 1px solid var(--mat-sys-outline-variant);
        }

        td {
          display: flex;
          flex-wrap: wrap;
          gap: var(--sarc-space-1) var(--sarc-space-3);
          border-bottom: 0;
          padding-block: var(--sarc-space-1);
        }

        td[data-label]::before {
          content: attr(data-label);
          min-width: 9rem;
          color: var(--mat-sys-on-surface-variant);
          font: var(--mat-sys-label-large);
        }

        td:has(details) details {
          flex: 1 1 100%;
        }
      }
    }

    .candidates {
      margin: var(--sarc-space-2) 0;
      padding: 0;
      list-style: none;

      li {
        display: flex;
        flex-wrap: wrap;
        align-items: center;
        justify-content: space-between;
        gap: var(--sarc-space-2);
      }
    }

    .batch-result {
      margin-bottom: var(--sarc-space-3);
      padding: var(--sarc-space-3);
      border-radius: var(--sarc-radius-md);
      background: var(--mat-sys-secondary-container);
      color: var(--mat-sys-on-secondary-container);

      p {
        margin: 0;
      }
    }
  `,
})
export class WeeklyCasesSection {
  protected readonly facade = inject(WeeklyCasesFacade);
  private readonly dialog = inject(MatDialog);
  protected readonly reasons = REASON_LABELS;
  protected readonly labels = WEEKLY_LABELS;
  protected readonly batchable = isBatchable;
  /** Sin casos y sin filtro no hay nada que filtrar ni decidir: la sección queda en una línea. */
  protected readonly showControls = computed(
    () => this.facade.total() > 0 || this.facade.reason() !== '' || this.facade.samePercent(),
  );
  protected readonly allSelected = computed(
    () =>
      this.facade.selectable().length > 0 &&
      this.facade.selected().size === this.facade.selectable().length,
  );

  constructor() {
    void this.facade.load();
  }

  protected week(monday: string | null | undefined): string {
    if (!monday) return '';
    const [year, month, day] = monday.split('-').map(Number);
    return weekOptionOf(new Date(year, month - 1, day)).label;
  }

  protected percent(value: number | null | undefined): string {
    return value === null || value === undefined ? '—' : value.toFixed(2).replace('.', ',') + ' %';
  }

  /** Desde y Hasta con segundos, o que el horario real no se informo. */
  protected window(start?: string | null, end?: string | null): string {
    if (!start || !end) return WEEKLY_LABELS.noRealSchedule;
    const at = (value: string) => formatDate(value, 'dd/MM/yyyy HH:mm:ss', 'en-US', '-0500');
    return `${at(start)} – ${at(end)}`;
  }

  protected async choose(item: WeeklyCaseItem, measurementId: string): Promise<void> {
    const result = await this.ask({
      title: 'Elegir la lectura del informe',
      action: 'Elegir',
      message: 'Las demás lecturas del par se conservan como «No representa el informe oficial».',
    });
    if (result) await this.facade.choose(item, measurementId, result.justification);
  }

  /** Una lectura con horario real cuya semana no es la de su fin: el analista puede aceptarla (FR-120.6). */
  protected acceptable(item: WeeklyCaseItem, candidate: WeeklyCandidate): boolean {
    return item.reason === 'INCOHERENT_WEEK' && !!item.referenceWeek && !!candidate.realEnd;
  }

  protected async accept(item: WeeklyCaseItem, measurementId: string): Promise<void> {
    const result = await this.ask({
      title: 'Aceptar la lectura como oficial',
      action: 'Aceptar',
      message:
        'Su horario real queda fuera del margen de la semana. Al aceptarla pasa a ser el informe oficial de esa semana; la lectura no cambia.',
    });
    if (result) await this.facade.choose(item, measurementId, result.justification);
  }

  protected async keep(item: WeeklyCaseItem): Promise<void> {
    const result = await this.ask({
      title: 'Dejar fuera del informe semanal',
      action: 'Dejar fuera',
      message: 'La lectura queda fuera de lo oficial y no vuelve a la revisión mientras no cambie.',
    });
    if (result) await this.facade.keepProvisional(item, result.justification);
  }

  protected async assign(item: WeeklyCaseItem): Promise<void> {
    const result = await this.ask({
      title: 'Asignar semana de referencia',
      action: 'Asignar',
      withWeek: true,
      message: 'La lectura conserva sus valores y fechas; solo se registra a qué semana pertenece.',
    });
    if (result?.week) await this.facade.assignWeek(item, result.week, result.justification);
  }

  protected async resolveBatch(): Promise<void> {
    const result = await this.ask({
      title: 'Resolver casos en lote',
      action: 'Resolver',
      withRoute: true,
      message:
        'Solo casos con el mismo porcentaje. Un caso con dos candidatas de la misma vía sigue en revisión.',
    });
    if (result?.route) await this.facade.resolveBatch(result.route, result.justification);
  }

  private ask(data: WeeklyDecisionData): Promise<WeeklyDecisionResult | undefined> {
    return firstValueFrom(
      this.dialog
        .open<WeeklyDecisionDialog, WeeklyDecisionData, WeeklyDecisionResult>(
          WeeklyDecisionDialog,
          {
            data,
            autoFocus: 'first-tabbable',
          },
        )
        .afterClosed(),
    );
  }
}
