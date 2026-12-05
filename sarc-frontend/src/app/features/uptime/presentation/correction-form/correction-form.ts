import { Component, computed, inject, signal } from '@angular/core';
import { form, FormField, maxLength, required, submit, validate } from '@angular/forms/signals';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';

import { guardUnsavedChanges } from '../../../../shared/ui/unsaved-changes';
import { MeasurementFacade } from '../../application/measurement-facade';
import {
  blockingDetails,
  fieldError,
  ObservedField,
  readingKey,
} from '../../domain/observation-fields';
import { PERIOD_TYPE_LABELS, PeriodType, WEEKLY_LABELS } from '../../domain/uptime-labels';

const text = (value: number | null | undefined) => (value == null ? '' : String(value));

interface CorrectionModel {
  readonly available: string;
  readonly occupied: string;
  readonly fault: string;
  readonly offline: string;
}

/** Corrige los valores en una revision nueva; la vigente sigue hasta validar. */
@Component({
  selector: 'sarc-correction-form',
  imports: [
    FormField,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  template: `
    <h2 mat-dialog-title>Corregir medición</h2>
    <form novalidate (submit)="onSubmit($event)">
      <mat-dialog-content>
        <div class="fields">
          <mat-form-field
            floatLabel="always"
            appearance="outline"
            class="wide"
            subscriptSizing="dynamic"
          >
            <mat-label>Tipo de período</mat-label>
            <mat-select [formField]="correction.periodType">
              @for (type of types; track type) {
                <mat-option [value]="type">{{ labels[type] }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          @if (model().periodType === 'EXACT_WEEK') {
            <mat-checkbox class="wide" [formField]="correction.exactConfirmed">
              Confirmo que el período es la semana exacta
            </mat-checkbox>
          }
          @if (percentOnly) {
            <p class="wide unreported">
              Estados: {{ notReported }}. Enerlink solo informó el porcentaje; se conserva el
              informado.
            </p>
          } @else {
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Disponible (min)</mat-label>
              <input
                matInput
                inputmode="decimal"
                data-field="availableMinutes"
                [formField]="correction.available"
              />
              @for (error of correction.available().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
            @if (!reported) {
              <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
                <mat-label>Ocupado (min)</mat-label>
                <input
                  matInput
                  inputmode="decimal"
                  data-field="occupiedMinutes"
                  [formField]="correction.occupied"
                />
                @for (error of correction.occupied().errors(); track error.kind) {
                  <mat-error>{{ error.message }}</mat-error>
                }
              </mat-form-field>
            }
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Con falla (min)</mat-label>
              <input
                matInput
                inputmode="decimal"
                data-field="faultMinutes"
                [formField]="correction.fault"
              />
              @for (error of correction.fault().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Fuera de línea (min)</mat-label>
              <input
                matInput
                inputmode="decimal"
                data-field="offlineMinutes"
                [formField]="correction.offline"
              />
              @for (error of correction.offline().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
          }
          <mat-form-field
            floatLabel="always"
            appearance="outline"
            class="wide"
            subscriptSizing="dynamic"
          >
            <mat-label>Justificación</mat-label>
            <textarea matInput rows="2" [formField]="correction.justification"></textarea>
            @for (error of correction.justification().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        </div>
        @if (nonNumeric()) {
          <div class="form-alert" role="alert"><p>Ingrese solo números en los tiempos.</p></div>
        }
        @if (facade.error(); as error) {
          <div class="form-alert" role="alert">
            <p>{{ error }}</p>
          </div>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button matButton type="button" [disabled]="facade.busy()" (click)="unsaved.cancel()">
          Cancelar
        </button>
        <button matButton="filled" type="submit" [disabled]="facade.busy()">
          Guardar corrección
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    @use '../../../../shared/ui/dialog-form';

    .fields {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: var(--sarc-space-3) var(--sarc-space-4);
      min-width: min(480px, 75vw);

      @media (max-width: 599.98px) {
        grid-template-columns: minmax(0, 1fr);
      }
    }

    .wide {
      grid-column: 1 / -1;
    }

    .unreported {
      margin: 0;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-medium);
    }

    .form-alert {
      margin-top: var(--sarc-space-2);
    }
  `,
})
export class CorrectionForm {
  /** Llega por datos: el dialogo vive fuera del arbol que provee la fachada de la pagina. */
  readonly facade = inject<MeasurementFacade>(MAT_DIALOG_DATA);
  private readonly dialog = inject(MatDialogRef);
  protected readonly labels = PERIOD_TYPE_LABELS;
  protected readonly types = Object.keys(PERIOD_TYPE_LABELS) as PeriodType[];
  private readonly source = this.facade.detail();
  /** El informe semanal no trae Ocupado: se corrigen los otros tres y el uptime informado se conserva. */
  protected readonly reported = this.source?.uptimeBasis === 'REPORTED_PERCENT';
  /** «Enerlink solo informó el porcentaje»: los estados siguen «No informado» (FR-145). */
  protected readonly percentOnly = this.source?.statesReported === false;
  protected readonly notReported = WEEKLY_LABELS.notReported;
  /** Lo que impide validar la revisión vigente se señala bajo cada campo (FR-146). */
  private readonly observed = blockingDetails(this.source?.observationDetails);
  readonly model = signal({
    periodType: (this.source?.periodType ?? 'ROLLING_24H') as PeriodType,
    exactConfirmed: false,
    available: text(this.source?.availableMinutes),
    occupied: text(this.source?.occupiedMinutes),
    fault: text(this.source?.faultMinutes),
    offline: text(this.source?.offlineMinutes),
    justification: '',
  });
  /** Corregir cualquier tiempo de la lectura observada permite guardar. */
  private readonly observedReading = readingKey(this.model());
  readonly correction = form(this.model, (path) => {
    const states = () => !this.percentOnly;
    required(path.available, { message: 'Ingrese los minutos disponibles', when: states });
    required(path.occupied, {
      message: 'Ingrese los minutos ocupados',
      when: () => states() && !this.reported,
    });
    required(path.fault, { message: 'Ingrese los minutos con falla', when: states });
    required(path.offline, { message: 'Ingrese los minutos fuera de línea', when: states });
    validate(path.available, ({ value }) => this.observedError('availableMinutes', value()));
    validate(path.occupied, ({ value }) => this.observedError('occupiedMinutes', value()));
    validate(path.fault, ({ value }) => this.observedError('faultMinutes', value()));
    validate(path.offline, ({ value }) => this.observedError('offlineMinutes', value()));
    required(path.justification, { message: 'Escriba la justificación de la corrección' });
    maxLength(path.justification, 500, { message: 'Máximo 500 caracteres' });
  });
  protected readonly unsaved = guardUnsavedChanges(() => this.correction().dirty());
  protected readonly nonNumeric = computed(() => {
    if (this.percentOnly) return false;
    const { available, occupied, fault, offline } = this.model();
    return [available, this.reported ? '0' : occupied, fault, offline].some((value) =>
      Number.isNaN(Number(value)),
    );
  });

  private observedError(field: ObservedField, value: string) {
    if (this.percentOnly || readingKey(this.model()) !== this.observedReading) return undefined;
    const message = fieldError(this.observed, field, value);
    return message ? { kind: 'observed', message } : undefined;
  }

  /** Sin estados informados no viaja ningún minuto: el servidor conserva solo el porcentaje. */
  private states(value: CorrectionModel) {
    if (this.percentOnly) return {};
    return {
      availableMinutes: Number(value.available),
      occupiedMinutes: this.reported ? undefined : Number(value.occupied),
      faultMinutes: Number(value.fault),
      offlineMinutes: Number(value.offline),
    };
  }

  onSubmit(event: Event): void {
    event.preventDefault();
    if (this.nonNumeric()) return;
    void submit(this.correction, async () => {
      const value = this.model();
      const saved = await this.facade.correct({
        periodType: value.periodType,
        exactConfirmed: value.exactConfirmed,
        ...this.states(value),
        justification: value.justification.trim(),
      });
      if (saved) {
        this.correction().reset();
        this.dialog.close();
      }
    });
  }
}
