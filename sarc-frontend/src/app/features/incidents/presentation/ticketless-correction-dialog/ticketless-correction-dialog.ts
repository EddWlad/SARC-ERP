import { Component, computed, inject, signal } from '@angular/core';
import { form, FormField, maxLength, required, submit } from '@angular/forms/signals';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { LucideTriangleAlert } from '@lucide/angular';

import { toProblem } from '../../../../core/http/problem';
import { guardUnsavedChanges } from '../../../../shared/ui/unsaved-changes';
import { TicketlessChanges } from '../../application/ticketless-detail-facade';
import { localInput, operatingInstant } from '../../domain/incident-time';

export interface TicketlessCorrectionData {
  readonly description: string;
  readonly reportedAt: string;
  readonly outcome: 'RESOLVED' | 'NO_ACTION_REQUIRED';
  readonly actionTaken: string | null | undefined;
  readonly resolutionConfirmation: string | null | undefined;
  readonly resolvedAt: string | null | undefined;
  readonly noActionReason: string | null | undefined;
  readonly save: (justification: string, changes: TicketlessChanges) => Promise<void>;
}

interface CorrectionValue {
  description: string;
  reportedAt: string;
  outcome: 'RESOLVED' | 'NO_ACTION_REQUIRED';
  actionTaken: string;
  resolutionConfirmation: string;
  resolvedAt: string;
  noActionReason: string;
  justification: string;
}

/**
 * Corrige los datos de una incidencia sin ticket con una justificación obligatoria (FR-114): descripción, hora del
 * aviso y resultado con sus campos. El elemento afectado no se corrige aquí: se anula y se registra otra incidencia.
 * Cambiar el resultado pide los campos de la otra rama; el servidor revalida todas las reglas.
 */
@Component({
  selector: 'sarc-ticketless-correction-dialog',
  imports: [
    FormField,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    LucideTriangleAlert,
  ],
  template: `
    <h2 mat-dialog-title>Corregir datos</h2>
    <form novalidate (submit)="onSubmit($event)">
      <mat-dialog-content class="fields">
        @if (errorMessage(); as message) {
          <div class="form-alert" role="alert">
            <svg lucideTriangleAlert [size]="20" aria-hidden="true"></svg>
            <p>{{ message }}</p>
          </div>
        }
        <p class="note">
          El elemento afectado no se corrige aquí. Si es el equivocado, anule la incidencia y
          regístrela de nuevo.
        </p>

        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>Descripción breve</mat-label>
          <textarea matInput rows="3" [formField]="correctionForm.description"></textarea>
          <mat-hint align="end">{{ model().description.length }} / 500</mat-hint>
          @for (error of correctionForm.description().errors(); track error.kind) {
            <mat-error>{{ error.message }}</mat-error>
          }
        </mat-form-field>

        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>Hora del aviso</mat-label>
          <input matInput type="datetime-local" [formField]="correctionForm.reportedAt" />
          <mat-hint>Hora de Ecuador.</mat-hint>
          @for (error of correctionForm.reportedAt().errors(); track error.kind) {
            <mat-error>{{ error.message }}</mat-error>
          }
        </mat-form-field>

        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>Resultado</mat-label>
          <mat-select [formField]="correctionForm.outcome">
            <mat-option value="RESOLVED">Resuelta</mat-option>
            <mat-option value="NO_ACTION_REQUIRED">Sin acción requerida</mat-option>
          </mat-select>
        </mat-form-field>

        @if (model().outcome === 'RESOLVED') {
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Acción realizada</mat-label>
            <textarea matInput rows="2" [formField]="correctionForm.actionTaken"></textarea>
            @for (error of correctionForm.actionTaken().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Cómo se confirmó la solución</mat-label>
            <input
              matInput
              autocomplete="off"
              [formField]="correctionForm.resolutionConfirmation"
            />
            @for (error of correctionForm.resolutionConfirmation().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Hora de la solución</mat-label>
            <input matInput type="datetime-local" [formField]="correctionForm.resolvedAt" />
            @for (error of correctionForm.resolvedAt().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        } @else {
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Motivo</mat-label>
            <textarea matInput rows="2" [formField]="correctionForm.noActionReason"></textarea>
            @for (error of correctionForm.noActionReason().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        }

        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>Justificación</mat-label>
          <textarea matInput rows="2" [formField]="correctionForm.justification"></textarea>
          <mat-hint>Queda en la historia con el valor anterior y el nuevo.</mat-hint>
          @for (error of correctionForm.justification().errors(); track error.kind) {
            <mat-error>{{ error.message }}</mat-error>
          }
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button matButton type="button" [disabled]="busy()" (click)="unsaved.cancel()">
          Cancelar
        </button>
        <button matButton="filled" type="submit" [disabled]="busy() || !changed()">
          {{ busy() ? 'Guardando…' : 'Guardar corrección' }}
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    @use '../../../../shared/ui/dialog-form';

    .fields {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-3);
      min-width: min(520px, 80vw);
    }
  `,
})
export class TicketlessCorrectionDialog {
  protected readonly data = inject<TicketlessCorrectionData>(MAT_DIALOG_DATA);
  private readonly dialogRef =
    inject<MatDialogRef<TicketlessCorrectionDialog, boolean>>(MatDialogRef);
  protected readonly unsaved = guardUnsavedChanges(() => this.correctionForm().dirty());

  private readonly original: CorrectionValue = {
    description: this.data.description,
    reportedAt: localInput(this.data.reportedAt),
    outcome: this.data.outcome,
    actionTaken: this.data.actionTaken ?? '',
    resolutionConfirmation: this.data.resolutionConfirmation ?? '',
    resolvedAt: this.data.resolvedAt ? localInput(this.data.resolvedAt) : '',
    noActionReason: this.data.noActionReason ?? '',
    justification: '',
  };

  protected readonly model = signal<CorrectionValue>({ ...this.original });
  protected readonly errorMessage = signal<string | undefined>(undefined);
  protected readonly busy = signal(false);

  /** Hay algo que corregir: sin cambios no se envía nada. */
  protected readonly changed = computed(() => Object.keys(this.changes()).length > 0);

  protected readonly correctionForm = form(this.model, (path) => {
    required(path.description, { message: 'Escriba una descripción breve' });
    maxLength(path.description, 500, { message: 'Máximo 500 caracteres' });
    required(path.reportedAt, { message: 'Indique la hora del aviso' });
    required(path.actionTaken, {
      when: ({ valueOf }) => valueOf(path.outcome) === 'RESOLVED',
      message: 'Indique la acción realizada',
    });
    maxLength(path.actionTaken, 500, { message: 'Máximo 500 caracteres' });
    required(path.resolutionConfirmation, {
      when: ({ valueOf }) => valueOf(path.outcome) === 'RESOLVED',
      message: 'Indique cómo se confirmó la solución',
    });
    maxLength(path.resolutionConfirmation, 300, { message: 'Máximo 300 caracteres' });
    required(path.resolvedAt, {
      when: ({ valueOf }) => valueOf(path.outcome) === 'RESOLVED',
      message: 'Indique la hora de la solución',
    });
    required(path.noActionReason, {
      when: ({ valueOf }) => valueOf(path.outcome) === 'NO_ACTION_REQUIRED',
      message: 'Indique el motivo',
    });
    maxLength(path.noActionReason, 500, { message: 'Máximo 500 caracteres' });
    required(path.justification, { message: 'Indique la justificación de la corrección' });
    maxLength(path.justification, 500, { message: 'Máximo 500 caracteres' });
  });

  /** Solo lo que cambió. Cambiar el resultado envía todos los campos de su rama. */
  private changes(): TicketlessChanges {
    const now = this.model();
    const before = this.original;
    const changes: Record<string, string> = {};
    if (now.description.trim() !== before.description.trim())
      changes['description'] = now.description;
    if (now.reportedAt !== before.reportedAt) {
      const instant = operatingInstant(now.reportedAt);
      if (instant !== null) changes['reportedAt'] = instant;
    }
    const outcomeChanged = now.outcome !== before.outcome;
    if (outcomeChanged) changes['outcome'] = now.outcome;
    if (now.outcome === 'RESOLVED') {
      if (outcomeChanged || now.actionTaken.trim() !== before.actionTaken.trim()) {
        changes['actionTaken'] = now.actionTaken;
      }
      if (
        outcomeChanged ||
        now.resolutionConfirmation.trim() !== before.resolutionConfirmation.trim()
      ) {
        changes['resolutionConfirmation'] = now.resolutionConfirmation;
      }
      if (outcomeChanged || now.resolvedAt !== before.resolvedAt) {
        const instant = operatingInstant(now.resolvedAt);
        if (instant !== null) changes['resolvedAt'] = instant;
      }
    } else if (outcomeChanged || now.noActionReason.trim() !== before.noActionReason.trim()) {
      changes['noActionReason'] = now.noActionReason;
    }
    return changes as TicketlessChanges;
  }

  protected onSubmit(event: Event): void {
    event.preventDefault();
    void submit(this.correctionForm, async () => {
      this.busy.set(true);
      this.errorMessage.set(undefined);
      try {
        await this.data.save(this.model().justification.trim(), this.changes());
        this.dialogRef.close(true);
      } catch (error) {
        this.errorMessage.set(toProblem(error).detail);
      } finally {
        this.busy.set(false);
      }
    });
  }
}
