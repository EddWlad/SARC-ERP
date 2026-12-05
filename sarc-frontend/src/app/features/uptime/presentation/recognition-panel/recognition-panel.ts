import { DatePipe } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { firstValueFrom } from 'rxjs';

import { RecognitionPreview } from '../../../../core/api/generated';
import {
  ConfirmDialog,
  ConfirmDialogData,
} from '../../../../shared/ui/confirm-dialog/confirm-dialog';
import { PanelState, RecognitionFacade } from '../../application/recognition-facade';
import {
  JustificationDialog,
  JustificationData,
} from '../justification-dialog/justification-dialog';

const STATE_LABELS: Readonly<Record<PanelState, string>> = {
  NONE: 'Sin aplicar',
  RUNNING: 'En curso',
  INTERRUPTED: 'Interrumpido',
  FAILED_ERROR: 'Falló',
  FAILED_CHECKSUM: 'Falló',
  COMPLETED: 'Aplicado',
  REVOKED: 'Revertido',
};

/** Motivo por el que una lectura no entra en lo oficial; «OFFICIAL» es el total reconocido. */
const REASON_LABELS: Readonly<Record<string, string>> = {
  OFFICIAL: 'Reconocidas como oficiales',
  DUPLICATE: 'Duplicado en revisión',
  NO_REFERENCE_WEEK: 'Sin semana de referencia',
  INCOHERENT_WEEK: 'Semana incoherente',
  NOT_VALIDATED: 'No validada',
  HAS_OBSERVATIONS: 'Con observaciones',
  EXCLUDED: 'Excluida',
  OUT_OF_SCOPE: 'Fuera del alcance',
  NOT_WEEKLY: 'No es informe semanal',
  WEEK_NOT_CLOSED: 'Semana no cerrada',
  WINDOW_MARGIN: 'Fuera del margen de siete días',
};

const SCHEDULE_WARNING =
  'Ejecute el reconocimiento fuera del horario de captura y avise a los analistas: si alguien valida, corrige, excluye o importa lecturas mientras corre, habrá que revertirlo y volver a aplicarlo.';

/**
 * «Reconocimiento del histórico» (solo Administrador, FR-126): simula, aplica, continúa y revierte el reconocimiento de
 * los informes semanales ya registrados. Nunca cambia lecturas ni decide qué es oficial: cada lectura semanal validada ya
 * cuenta en el informe oficial; el reconocimiento deja constancia del histórico en el libro.
 */
@Component({
  selector: 'sarc-recognition-panel',
  imports: [DatePipe, MatButtonModule, MatProgressBarModule],
  providers: [RecognitionFacade],
  template: `
    <section class="panel" aria-labelledby="recognition-title">
      <header>
        <h2 id="recognition-title">Reconocimiento del histórico</h2>
        <p class="state">
          Estado: <strong>{{ stateLabel() }}</strong> · Política 012-WEEKLY-1
        </p>
      </header>

      <p class="note">
        Las lecturas semanales validadas ya cuentan en el informe oficial. El reconocimiento solo
        deja constancia del histórico en el libro.
      </p>
      <p class="note">{{ warning }}</p>

      @if (facade.error(); as message) {
        <div class="form-alert" role="alert">
          <p>{{ message }}</p>
        </div>
      }

      <div class="live" aria-live="polite">
        @if (facade.previewing()) {
          <span>Calculando resumen…</span>
        }
        @if (facade.inProgress()) {
          <span>{{ progressText() }}</span>
        }
      </div>

      @if (facade.inProgress()) {
        <mat-progress-bar
          [mode]="progressValue() === null ? 'indeterminate' : 'determinate'"
          [value]="progressValue() ?? 0"
          aria-label="Avance del reconocimiento"
          [attr.aria-valuenow]="progressValue()"
        />
      }

      @if (facade.state() === 'FAILED_CHECKSUM') {
        <p class="note">
          Las mediciones cambiaron durante la ejecución. Revierta y vuelva a aplicar fuera del
          horario de captura.
        </p>
      } @else if (facade.state() === 'FAILED_ERROR') {
        <p class="note">La ejecución falló por un error. Puede continuarla o revertirla.</p>
      }

      @if (facade.run(); as run) {
        @if (run.status === 'COMPLETED') {
          <p class="note">
            Aplicado el {{ run.finishedAt | date: 'dd/MM/yyyy HH:mm' : '-0500' }} ·
            {{ run.processed }} lecturas procesadas ·
            {{
              run.beforeChecksum && run.beforeChecksum === run.afterChecksum
                ? 'Las lecturas coinciden antes y después.'
                : 'Las lecturas no coinciden antes y después.'
            }}
          </p>
        }
        @if (run.status === 'REVOKED') {
          <p class="note">
            Revertido el {{ run.revokedAt | date: 'dd/MM/yyyy HH:mm' : '-0500' }}:
            {{ run.revokeReason }}
          </p>
        }
      }

      <div class="actions">
        @if (
          facade.state() === 'NONE' ||
          facade.state() === 'REVOKED' ||
          facade.state() === 'COMPLETED'
        ) {
          <button
            matButton="outlined"
            type="button"
            [disabled]="facade.previewing() || facade.busy()"
            (click)="facade.viewSummary()"
          >
            Ver resumen
          </button>
        }
        @if (facade.state() === 'NONE' || facade.state() === 'REVOKED') {
          <button
            matButton="filled"
            type="button"
            [disabled]="!facade.canApply()"
            (click)="apply()"
          >
            Aplicar reconocimiento
          </button>
        }
        @if (facade.state() === 'INTERRUPTED' || facade.state() === 'FAILED_ERROR') {
          <button
            matButton="filled"
            type="button"
            [disabled]="facade.busy()"
            (click)="facade.retry()"
          >
            Continuar
          </button>
        }
        @if (
          facade.state() === 'INTERRUPTED' ||
          facade.state() === 'FAILED_ERROR' ||
          facade.state() === 'FAILED_CHECKSUM' ||
          facade.state() === 'COMPLETED'
        ) {
          <button matButton="outlined" type="button" [disabled]="facade.busy()" (click)="revoke()">
            Revertir
          </button>
        }
      </div>

      @if (facade.previewFailed()) {
        <div class="form-alert" role="alert">
          <p>No se pudo calcular el resumen. Intente de nuevo.</p>
        </div>
      }

      @if (facade.preview(); as preview) {
        <div class="summary">
          <h3>Resumen de la simulación</h3>
          <p class="note">
            @if (facade.previewing()) {
              Resumen anterior del
            } @else {
              Simulación del
            }
            {{ facade.previewAt() | date: 'dd/MM/yyyy HH:mm' }} ·
            {{ preview.evaluatedMeasurements }} lecturas evaluadas
          </p>

          <div class="scroll">
            <table class="grid" aria-label="Resumen por semana">
              <thead>
                <tr>
                  <th scope="col">Semana</th>
                  <th scope="col" class="number">Reconocidas</th>
                  <th scope="col" class="number">En revisión</th>
                  <th scope="col" class="number">No aplican</th>
                </tr>
              </thead>
              <tbody>
                @for (week of preview.byWeek; track week.weekStart) {
                  <tr>
                    <th scope="row">{{ week.weekStart }}</th>
                    <td class="number">{{ week.official }}</td>
                    <td class="number">{{ sum(week.inReview) }}</td>
                    <td class="number">{{ sum(week.notApplicable) }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>

          <div class="scroll">
            <table class="grid" aria-label="Totales por motivo">
              <thead>
                <tr>
                  <th scope="col">Motivo</th>
                  <th scope="col" class="number">Lecturas</th>
                </tr>
              </thead>
              <tbody>
                @for (entry of reasons(preview); track entry.key) {
                  <tr>
                    <th scope="row">{{ entry.label }}</th>
                    <td class="number">{{ entry.value }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>

          <div class="scroll">
            <table class="grid">
              <caption>
                Margen entre el fin de la semana y la captura (días)
              </caption>
              <thead>
                <tr>
                  <th scope="col">Margen</th>
                  <th scope="col" class="number">Lecturas</th>
                </tr>
              </thead>
              <tbody>
                @for (entry of entries(preview.marginHistogram); track entry.key) {
                  <tr>
                    <th scope="row">{{ entry.key }} días</th>
                    <td class="number">{{ entry.value }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>

          <div class="scroll">
            <table class="grid">
              <caption>
                Lecturas elegibles según el margen permitido
              </caption>
              <thead>
                <tr>
                  <th scope="col">Margen permitido</th>
                  <th scope="col" class="number">Lecturas elegibles</th>
                </tr>
              </thead>
              <tbody>
                @for (entry of entries(preview.marginSensitivity); track entry.key) {
                  <tr>
                    <th scope="row">{{ entry.key }} días</th>
                    <td class="number">{{ entry.value }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </div>
      }
    </section>
  `,
  styles: `
    @use '../../../../shared/ui/dialog-form';

    :host {
      display: block;
    }

    .panel {
      margin-block: var(--sarc-space-4);
      padding: var(--sarc-space-4);
      border: 1px solid var(--mat-sys-outline-variant);
      border-radius: var(--sarc-radius-md);
      background: var(--mat-sys-surface-container-low);
    }

    h2 {
      margin: 0 0 var(--sarc-space-1);
      font: var(--mat-sys-title-medium);
    }

    h3 {
      margin: var(--sarc-space-3) 0 var(--sarc-space-1);
      font: var(--mat-sys-title-small);
    }

    .state,
    .note {
      margin: 0 0 var(--sarc-space-3);
    }

    .form-alert {
      margin-bottom: var(--sarc-space-3);
    }

    .live {
      min-height: 1.5em;
    }

    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: var(--sarc-space-2);
      margin-block: var(--sarc-space-3);
    }

    .scroll {
      overflow-x: auto;
      margin-bottom: var(--sarc-space-3);
    }

    .grid {
      width: 100%;
      border-collapse: collapse;

      caption {
        padding-block-end: var(--sarc-space-1);
        text-align: start;
        font: var(--mat-sys-label-large);
      }

      th,
      td {
        padding: var(--sarc-space-2) var(--sarc-space-3);
        border-bottom: 1px solid var(--mat-sys-outline-variant);
        text-align: start;
        font-weight: normal;
      }

      thead th {
        color: var(--mat-sys-on-surface-variant);
        font: var(--mat-sys-label-large);
      }

      .number {
        text-align: end;
        font-variant-numeric: tabular-nums;
      }
    }
  `,
})
export class RecognitionPanel {
  protected readonly facade = inject(RecognitionFacade);
  private readonly dialog = inject(MatDialog);
  protected readonly warning = SCHEDULE_WARNING;
  protected readonly stateLabel = computed(() => STATE_LABELS[this.facade.state()]);

  /** Lecturas procesadas sobre las evaluadas en la ultima simulacion; sin simulacion, el avance es indeterminado. */
  protected readonly progressValue = computed<number | null>(() => {
    const total = this.facade.preview()?.evaluatedMeasurements ?? 0;
    const processed = this.facade.run()?.processed ?? 0;
    return total > 0 ? Math.min(100, Math.round((processed / total) * 100)) : null;
  });
  protected readonly progressText = computed(() => {
    const processed = this.facade.run()?.processed ?? 0;
    const total = this.facade.preview()?.evaluatedMeasurements;
    return total
      ? `Procesadas ${processed} de ${total} lecturas`
      : `Procesadas ${processed} lecturas`;
  });

  constructor() {
    void this.facade.loadCurrent();
  }

  protected sum(counts: Readonly<Record<string, number>>): number {
    return Object.values(counts).reduce((total, value) => total + value, 0);
  }

  protected entries(counts: Readonly<Record<string, number>>): { key: string; value: number }[] {
    return Object.entries(counts).map(([key, value]) => ({ key, value }));
  }

  protected reasons(preview: RecognitionPreview): { key: string; label: string; value: number }[] {
    return this.entries(preview.byReason).map(({ key, value }) => ({
      key,
      value,
      label: REASON_LABELS[key] ?? key,
    }));
  }

  protected async apply(): Promise<void> {
    const preview = this.facade.preview();
    const official = preview?.byReason['OFFICIAL'] ?? 0;
    const data: ConfirmDialogData = {
      title: 'Aplicar reconocimiento',
      message:
        `Se reconocerán ${official} de ${preview?.evaluatedMeasurements ?? 0} lecturas como oficiales. ` +
        'Ninguna lectura cambia. ' +
        SCHEDULE_WARNING,
      confirmLabel: 'Aplicar',
      focusCancel: true,
    };
    const confirmed = await firstValueFrom(this.dialog.open(ConfirmDialog, { data }).afterClosed());
    if (confirmed === true) await this.facade.apply();
  }

  protected async revoke(): Promise<void> {
    const data: JustificationData = {
      title: 'Revertir reconocimiento',
      action: 'Revertir',
      required: true,
      message: 'La vista volverá a la presentación anterior; ninguna lectura cambia.',
    };
    const result = await firstValueFrom(
      this.dialog
        .open<JustificationDialog, JustificationData, { text: string }>(JustificationDialog, {
          data,
        })
        .afterClosed(),
    );
    if (result?.text) await this.facade.revoke(result.text);
  }
}
