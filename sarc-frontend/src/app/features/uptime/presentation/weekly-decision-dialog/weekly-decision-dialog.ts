import { Component, inject, signal } from '@angular/core';
import { form, FormField, maxLength, required, submit } from '@angular/forms/signals';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';

import { WeeklyRoute } from '../../application/weekly-cases-facade';

export interface WeeklyDecisionData {
  readonly title: string;
  readonly action: string;
  /** Texto de ayuda bajo el titulo: que pasa con las lecturas. */
  readonly message?: string;
  /** Pide la semana de referencia (asignar semana). */
  readonly withWeek?: boolean;
  /** Pide la via (decision en lote). */
  readonly withRoute?: boolean;
}

export interface WeeklyDecisionResult {
  readonly justification: string;
  readonly week?: string;
  readonly route?: WeeklyRoute;
}

interface DecisionValue {
  justification: string;
  week: string;
  route: '' | WeeklyRoute;
}

/**
 * Decision sobre uno o varios casos semanales: la justificacion es obligatoria y queda en cada fila decidida; segun la
 * accion pide tambien la semana o la via (FR-124).
 */
@Component({
  selector: 'sarc-weekly-decision-dialog',
  imports: [
    FormField,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <form novalidate (submit)="onSubmit($event)">
      <mat-dialog-content class="fields">
        @if (data.message) {
          <p class="note">{{ data.message }}</p>
        }
        @if (data.withRoute) {
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Vía que representa el informe</mat-label>
            <mat-select [formField]="decision.route">
              <mat-option value="REPORT_FILE">Excel semanal</mat-option>
              <mat-option value="CAPTURE">Captura</mat-option>
            </mat-select>
            <mat-hint>Solo se resuelven los casos donde esa vía deja una candidata.</mat-hint>
            @for (error of decision.route().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        }
        @if (data.withWeek) {
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Semana de referencia (lunes)</mat-label>
            <input matInput type="date" [formField]="decision.week" />
            @for (error of decision.week().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        }
        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>Justificación</mat-label>
          <textarea matInput rows="3" [formField]="decision.justification"></textarea>
          <mat-hint>Queda en cada decisión y en la auditoría.</mat-hint>
          @for (error of decision.justification().errors(); track error.kind) {
            <mat-error>{{ error.message }}</mat-error>
          }
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button matButton type="button" (click)="cancel()">Cancelar</button>
        <button matButton="filled" type="submit">{{ data.action }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    @use '../../../../shared/ui/dialog-form';

    .fields {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-3);
      min-width: min(440px, 75vw);
    }

    .note {
      margin: 0;
    }
  `,
})
export class WeeklyDecisionDialog {
  protected readonly data = inject<WeeklyDecisionData>(MAT_DIALOG_DATA);
  private readonly dialogRef =
    inject<MatDialogRef<WeeklyDecisionDialog, WeeklyDecisionResult>>(MatDialogRef);

  protected readonly model = signal<DecisionValue>({ justification: '', week: '', route: '' });
  protected readonly decision = form(this.model, (path) => {
    required(path.justification, { message: 'Indique la justificación de la decisión' });
    maxLength(path.justification, 500, { message: 'Máximo 500 caracteres' });
    required(path.week, {
      when: () => this.data.withWeek === true,
      message: 'Indique la semana de referencia',
    });
    required(path.route, {
      when: () => this.data.withRoute === true,
      message: 'Elija la vía',
    });
  });

  protected cancel(): void {
    this.dialogRef.close();
  }

  protected onSubmit(event: Event): void {
    event.preventDefault();
    void submit(this.decision, async () => {
      const value = this.model();
      this.dialogRef.close({
        justification: value.justification.trim(),
        ...(this.data.withWeek ? { week: value.week } : {}),
        ...(this.data.withRoute && value.route ? { route: value.route } : {}),
      });
    });
  }
}
