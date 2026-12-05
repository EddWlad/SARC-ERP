import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';

export interface ConfirmDialogData {
  readonly title: string;
  readonly message: string;
  readonly confirmLabel: string;
  /** Accion de efecto amplio: el foco inicial queda en «Cancelar». */
  readonly focusCancel?: boolean;
}

/** Confirmacion generica. Se cierra con `true` solo si el usuario confirma. */
@Component({
  selector: 'sarc-confirm-dialog',
  imports: [MatDialogModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>
      <p>{{ data.message }}</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button
        matButton
        type="button"
        mat-dialog-close
        [attr.cdkFocusInitial]="data.focusCancel ? '' : null"
      >
        Cancelar
      </button>
      <button
        matButton="filled"
        type="button"
        [mat-dialog-close]="true"
        [attr.cdkFocusInitial]="data.focusCancel ? null : ''"
      >
        {{ data.confirmLabel }}
      </button>
    </mat-dialog-actions>
  `,
})
export class ConfirmDialog {
  protected readonly data = inject<ConfirmDialogData>(MAT_DIALOG_DATA);
}
