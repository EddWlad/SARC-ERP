import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  linkedSignal,
  signal,
  viewChild,
} from '@angular/core';
import { form, FormField, maxLength, required, submit, validate } from '@angular/forms/signals';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

import { guardUnsavedChanges } from '../../../../shared/ui/unsaved-changes';
import { CaptureFacade } from '../../application/capture-facade';
import { fieldError, ObservedField, readingKey } from '../../domain/observation-fields';

/** Lectura de un conector. El formulario se reinicia con cada conector de la secuencia. */
@Component({
  selector: 'sarc-measurement-form',
  imports: [
    FormField,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
  ],
  template: `
    <h2 mat-dialog-title>Registrar medición</h2>
    <form novalidate (submit)="onSubmit($event, false)">
      <mat-dialog-content>
        @if (facade.current(); as connector) {
          <p class="target">
            {{ connector.equipmentName }} · Conector {{ connector.ordinal }} ·
            {{ connector.connectorTypeName }}
          </p>
        }
        <div class="block">
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Bloque de Enerlink (opcional)</mat-label>
            <textarea #firstField matInput rows="3" [formField]="block.text"></textarea>
          </mat-form-field>
          <button
            matButton="tonal"
            type="button"
            [disabled]="facade.busy() || !blockText().text.trim()"
            (click)="onParse()"
          >
            Interpretar
          </button>
        </div>
        @if (weekly()) {
          <div class="weekly-options">
            <mat-checkbox [checked]="percentOnly()" (change)="onPercentOnly($event.checked)">
              Enerlink solo informó el porcentaje
            </mat-checkbox>
            @if (!percentOnly()) {
              <button matButton type="button" [disabled]="facade.busy()" (click)="onFullWeek()">
                Semana completa fuera de línea
              </button>
            }
          </div>
        }
        <div class="fields">
          @if (weekly() && percentOnly()) {
            <p class="unreported wide">
              Disponible, Ocupado, Con falla y Fuera de línea: <strong>No informado</strong>. No se
              completan minutos.
            </p>
          } @else if (weekly()) {
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Horario real: Desde (opcional)</mat-label>
              <input
                matInput
                type="datetime-local"
                step="1"
                [formField]="measurement.periodStart"
              />
              <mat-hint>Vacío: Horario real no informado.</mat-hint>
            </mat-form-field>
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Horario real: Hasta (opcional)</mat-label>
              <input matInput type="datetime-local" step="1" [formField]="measurement.periodEnd" />
              <mat-hint>Hora de Ecuador, con segundos.</mat-hint>
            </mat-form-field>
          } @else {
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Desde (fecha)</mat-label>
              <input matInput type="date" [formField]="measurement.periodStart" />
              @for (error of measurement.periodStart().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Hasta (fecha, inclusive)</mat-label>
              <input matInput type="date" [formField]="measurement.periodEnd" />
              @for (error of measurement.periodEnd().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
          }
          @if (!(weekly() && percentOnly())) {
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Disponible (min)</mat-label>
              <input
                matInput
                inputmode="decimal"
                data-field="availableMinutes"
                [formField]="measurement.available"
              />
              @for (error of measurement.available().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Ocupado (min)</mat-label>
              <input
                matInput
                inputmode="decimal"
                data-field="occupiedMinutes"
                [formField]="measurement.occupied"
              />
              @for (error of measurement.occupied().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Con falla (min)</mat-label>
              <input
                matInput
                inputmode="decimal"
                data-field="faultMinutes"
                [formField]="measurement.fault"
              />
              @for (error of measurement.fault().errors(); track error.kind) {
                <mat-error>{{ error.message }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
              <mat-label>Fuera de línea (min)</mat-label>
              <input
                matInput
                inputmode="decimal"
                data-field="offlineMinutes"
                [formField]="measurement.offline"
              />
              @for (error of measurement.offline().errors(); track error.kind) {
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
            <mat-label>
              {{
                weekly() && percentOnly()
                  ? 'Porcentaje de Enerlink'
                  : 'Porcentaje de Enerlink (opcional)'
              }}
            </mat-label>
            <input
              matInput
              inputmode="decimal"
              data-field="reportedPercent"
              [formField]="measurement.reportedPercent"
            />
            @for (error of measurement.reportedPercent().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        </div>
        @if (nonNumeric()) {
          <div class="form-alert" role="alert"><p>Ingrese solo números en los tiempos.</p></div>
        }
        @if (facade.conflict()) {
          <mat-form-field
            floatLabel="always"
            appearance="outline"
            class="justification"
            subscriptSizing="dynamic"
          >
            <mat-label>Justificación de la corrección</mat-label>
            <textarea matInput rows="2" [formField]="correction.text"></textarea>
          </mat-form-field>
        }
        @if (facade.notice(); as notice) {
          <p class="note" role="status">Quedó observada: {{ notice }}</p>
        }
        @if (facade.error(); as error) {
          <div class="form-alert" role="alert" tabindex="-1">
            <p>{{ error }}</p>
            @if (facade.observed().length) {
              <ul>
                @for (detail of facade.observed(); track $index) {
                  <li>{{ detail.message }}</li>
                }
              </ul>
            }
          </div>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button matButton type="button" [disabled]="facade.busy()" (click)="unsaved.cancel()">
          Cerrar
        </button>
        @if (facade.conflict()) {
          <button
            matButton="filled"
            type="button"
            [disabled]="facade.busy() || !justification().text.trim()"
            (click)="onCorrect()"
          >
            Guardar como corrección
          </button>
        } @else {
          <button matButton="outlined" type="submit" [disabled]="facade.busy()">Guardar</button>
          <button
            matButton="filled"
            type="button"
            [disabled]="facade.busy()"
            (click)="onSubmit($event, true)"
          >
            Guardar y siguiente
          </button>
        }
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    @use '../../../../shared/ui/dialog-form';

    .target {
      margin: 0 0 var(--sarc-space-3);
      font: var(--mat-sys-title-small);
      overflow-wrap: anywhere;
    }

    .block {
      display: grid;
      grid-template-columns: minmax(0, 1fr) auto;
      align-items: start;
      gap: var(--sarc-space-3);

      @media (max-width: 599.98px) {
        grid-template-columns: minmax(0, 1fr);
      }
    }

    .fields {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: var(--sarc-space-3) var(--sarc-space-4);
      margin-top: var(--sarc-space-3);
      min-width: min(480px, 75vw);

      @media (max-width: 599.98px) {
        grid-template-columns: minmax(0, 1fr);
      }
    }

    .wide {
      grid-column: 1 / -1;
    }

    .weekly-options {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--sarc-space-2) var(--sarc-space-4);
      margin-top: var(--sarc-space-3);
    }

    .unreported {
      margin: 0;
      font: var(--mat-sys-body-medium);
      color: var(--mat-sys-on-surface-variant);
    }

    .form-alert ul {
      margin: var(--sarc-space-1) 0 0;
      padding-inline-start: var(--sarc-space-5);
    }

    .justification {
      width: 100%;
      margin-top: var(--sarc-space-3);
    }

    .note,
    .form-alert {
      margin-top: var(--sarc-space-2);
    }
  `,
})
export class MeasurementForm {
  /** Llega por datos: el dialogo vive fuera del arbol que provee la fachada de la pagina. */
  readonly facade = inject<CaptureFacade>(MAT_DIALOG_DATA);
  private readonly dialog = inject(MatDialogRef);
  private readonly firstField = viewChild.required<ElementRef<HTMLElement>>('firstField');
  /** Se reinicia al cambiar el conector porque el borrador de la fachada vuelve a blanco. */
  readonly model = linkedSignal(() => this.facade.draft());
  readonly measurement = form(this.model, (path) => {
    // El informe semanal oficial lleva el horario real solo si Enerlink lo entrego (FR-127).
    required(path.periodStart, { when: () => !this.weekly(), message: 'Indique la fecha Desde' });
    required(path.periodEnd, { when: () => !this.weekly(), message: 'Indique la fecha Hasta' });
    // Con «Enerlink solo informó el porcentaje» los estados no se piden y el porcentaje sí (FR-145).
    const states = () => !(this.weekly() && this.percentOnly());
    required(path.available, { message: 'Ingrese los minutos disponibles', when: states });
    required(path.occupied, { message: 'Ingrese los minutos ocupados', when: states });
    required(path.fault, { message: 'Ingrese los minutos con falla', when: states });
    required(path.offline, { message: 'Ingrese los minutos fuera de línea', when: states });
    required(path.reportedPercent, {
      message: 'Ingrese el porcentaje informado',
      when: () => !states(),
    });
    // Lo que el servidor observó se señala bajo cada campo mientras conserve ese valor (FR-146).
    validate(path.available, ({ value }) => this.observedError('availableMinutes', value()));
    validate(path.occupied, ({ value }) => this.observedError('occupiedMinutes', value()));
    validate(path.fault, ({ value }) => this.observedError('faultMinutes', value()));
    validate(path.offline, ({ value }) => this.observedError('offlineMinutes', value()));
    validate(path.reportedPercent, ({ value }) => this.observedError('reportedPercent', value()));
  });
  protected readonly weekly = computed(() => this.facade.period()?.weeklyReport === true);
  protected readonly percentOnly = computed(() => !this.model().statesReported);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);
  /** Lectura que el servidor observó; al cambiar cualquier campo se puede volver a guardar. */
  private readonly observedReading = signal<string | null>(null);
  protected readonly justification = signal({ text: '' });
  protected readonly correction = form(this.justification, (path) => maxLength(path.text, 500));
  protected readonly blockText = signal({ text: '' });
  protected readonly block = form(this.blockText, (path) => maxLength(path.text, 4000));
  protected readonly unsaved = guardUnsavedChanges(
    () => this.measurement().dirty() || this.block.text().dirty(),
  );
  protected readonly nonNumeric = computed(() => {
    const { available, occupied, fault, offline } = this.model();
    return [available, occupied, fault, offline].some(
      (value) => value !== '' && Number.isNaN(Number(value)),
    );
  });

  onPercentOnly(checked: boolean): void {
    this.model.update((value) => ({ ...value, statesReported: !checked }));
  }

  /** Rellena la semana completa sin perder lo demás; los valores quedan editables (FR-142). */
  onFullWeek(): void {
    this.facade.updateDraft(this.model());
    this.facade.fillFullWeekOffline();
  }

  private observedError(field: ObservedField, value: string) {
    if (readingKey(this.model()) !== this.observedReading()) return undefined;
    const message = fieldError(this.facade.observed(), field, value);
    return message ? { kind: 'observed', message } : undefined;
  }

  /** Al guardar con campos vacíos o inválidos, el foco va al primero de ellos (FR-163, FR-164). */
  private focusFirstInvalid(): void {
    afterNextRender(
      () =>
        this.host.nativeElement
          .querySelector<HTMLElement>(
            '.mat-form-field-invalid input, .mat-form-field-invalid mat-select',
          )
          ?.focus(),
      { injector: this.injector },
    );
  }

  /** Tras una observación, el foco va al primer campo señalado o, si no hay, al resumen. */
  private focusFirstObserved(): void {
    if (this.facade.observed().length === 0) return;
    this.observedReading.set(readingKey(this.model()));
    afterNextRender(
      () => {
        const field = this.facade.observed().find((detail) => detail.field)?.field;
        const root = this.host.nativeElement;
        const target =
          (field && root.querySelector<HTMLElement>(`[data-field="${field}"]`)) ||
          root.querySelector<HTMLElement>('.form-alert');
        target?.focus();
      },
      { injector: this.injector },
    );
  }

  async onParse(): Promise<void> {
    // El borrador de la fachada reinicia el formulario: se le entrega antes lo ya digitado
    // (p. ej. las fechas) para que interpretar el bloque no lo borre.
    this.facade.updateDraft(this.model());
    await this.facade.parseBlock(this.blockText().text.trim());
  }

  async onCorrect(): Promise<void> {
    if (this.nonNumeric()) return;
    this.facade.updateDraft(this.model());
    if (await this.facade.saveCorrection(this.justification().text.trim())) {
      this.measurement().reset();
      this.dialog.close();
    } else {
      this.focusFirstObserved();
    }
  }

  onSubmit(event: Event, advance: boolean): void {
    event.preventDefault();
    if (this.nonNumeric()) return;
    if (this.measurement().invalid()) this.focusFirstInvalid();
    void submit(this.measurement, async () => {
      this.facade.updateDraft(this.model());
      const saved = await this.facade.save(advance);
      if (saved) {
        this.measurement().reset();
        this.blockText.set({ text: '' });
        this.block().reset();
        if (!advance || !this.facade.current()) this.dialog.close();
        // El boton pulsado se deshabilita al guardar y el foco caeria fuera del dialogo.
        else this.firstField().nativeElement.focus();
      } else {
        this.focusFirstObserved();
      }
    });
  }
}
