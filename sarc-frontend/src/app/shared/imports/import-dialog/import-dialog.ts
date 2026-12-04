import { Component, inject, signal } from '@angular/core';
import { form, FormField, maxLength, required, submit } from '@angular/forms/signals';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { LucideFileUp, LucideTriangleAlert } from '@lucide/angular';

import { toProblem } from '../../../core/http/problem';
import { ImportBatchLike, MAX_IMPORT_BYTES } from '../import-batch';
import { guardUnsavedChanges } from '../../ui/unsaved-changes';

/** Opcion que el usuario elige antes de cargar (p. ej. la plataforma de origen). */
export interface ImportChoice {
  readonly label: string;
  readonly requiredMessage: string;
  readonly options: readonly {
    readonly value: string;
    readonly label: string;
    readonly hint: string;
  }[];
}

export interface ImportDialogData {
  /** Que archivo se espera, bajo el boton de elegir archivo. */
  readonly fileHint: string;
  /** Ayuda bajo el area de pegado. */
  readonly pasteHint: string;
  readonly choice?: ImportChoice;
  /** Si el archivo pide otra opcion (p. ej. la semana del informe), reemplaza a {@code choice} al cargarlo. */
  readonly fileChoice?: ImportChoice;
  /** Opcion adicional obligatoria solo para el valor indicado de choice. */
  readonly secondaryChoice?: ImportChoice & { readonly whenChoice: string };
  /** Sin carga de archivo, el dialogo ofrece solo el pegado. */
  readonly upload?: (
    file: File,
    choice: string,
    secondaryChoice: string,
  ) => Promise<ImportBatchLike>;
  readonly paste: (
    text: string,
    choice: string,
    secondaryChoice: string,
  ) => Promise<ImportBatchLike>;
}

interface ImportFormValue {
  choice: string;
  fileChoice: string;
  secondaryChoice: string;
  text: string;
}

const ACCEPTED = '.xlsx,.xls,.csv,.txt';

/**
 * Nueva importacion: un archivo (CSV/XLSX, sin transformarlo) o filas pegadas desde la hoja, con
 * su encabezado. El resultado es el lote recien creado; su vista previa se prepara en segundo plano.
 */
@Component({
  selector: 'sarc-import-dialog',
  imports: [
    FormField,
    MatButtonModule,
    MatButtonToggleModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    LucideFileUp,
    LucideTriangleAlert,
  ],
  templateUrl: './import-dialog.html',
  styleUrl: './import-dialog.scss',
})
export class ImportDialog {
  protected readonly data = inject<ImportDialogData>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<ImportDialog, ImportBatchLike>>(MatDialogRef);
  /** Esc, clic fuera o Cancelar no descartan cambios sin confirmarlo. */
  protected readonly unsaved = guardUnsavedChanges(() => this.importForm().dirty());

  protected readonly accepted = ACCEPTED;
  protected readonly mode = signal<'file' | 'paste'>(this.data.upload ? 'file' : 'paste');
  protected readonly file = signal<File | undefined>(undefined);
  protected readonly fileError = signal<string | undefined>(undefined);
  protected readonly errorMessage = signal<string | undefined>(undefined);
  protected readonly busy = signal(false);

  protected readonly model = signal<ImportFormValue>({
    choice: '',
    fileChoice: '',
    secondaryChoice: '',
    text: '',
  });
  protected readonly importForm = form(this.model, (path) => {
    required(path.choice, {
      message: this.data.choice?.requiredMessage ?? '',
      when: () => this.data.choice !== undefined && !this.usesFileChoice(),
    });
    required(path.fileChoice, {
      message: this.data.fileChoice?.requiredMessage ?? '',
      when: () => this.usesFileChoice(),
    });
    required(path.secondaryChoice, {
      message: this.data.secondaryChoice?.requiredMessage ?? '',
      when: () =>
        !this.usesFileChoice() && this.data.secondaryChoice?.whenChoice === this.model().choice,
    });
    required(path.text, {
      message: 'Pegue las filas con su encabezado',
      when: () => this.mode() === 'paste',
    });
    maxLength(path.text, MAX_IMPORT_BYTES, { message: 'El texto supera 20 MiB' });
  });

  /** El archivo usa su propia opcion cuando la tiene. */
  protected usesFileChoice(): boolean {
    return this.mode() === 'file' && this.data.fileChoice !== undefined;
  }

  /** Ayuda de la opcion elegida (p. ej. las columnas que se esperan de esa plataforma). */
  protected choiceHint(choice: ImportChoice, value: string): string | undefined {
    return choice.options.find((option) => option.value === value)?.hint;
  }

  protected onChoiceChange(): void {
    this.model.update((value) => ({ ...value, secondaryChoice: '' }));
  }

  protected onFile(input: HTMLInputElement): void {
    const file = input.files?.item(0) ?? undefined;
    input.value = '';
    if (file !== undefined && file.size > MAX_IMPORT_BYTES) {
      this.fileError.set('El archivo supera 20 MiB.');
      this.file.set(undefined);
      return;
    }
    this.fileError.set(undefined);
    this.file.set(file);
  }

  protected onSubmit(event: Event): void {
    event.preventDefault();
    if (this.mode() === 'file' && this.file() === undefined) {
      this.fileError.set('Elija el archivo que va a importar.');
    }
    void submit(this.importForm, async () => {
      const { choice, fileChoice, secondaryChoice, text } = this.model();
      const file = this.file();
      if (this.mode() === 'file' && file === undefined) {
        return;
      }
      this.busy.set(true);
      this.errorMessage.set(undefined);
      try {
        this.dialogRef.close(
          this.mode() === 'file' && file !== undefined && this.data.upload !== undefined
            ? await this.data.upload(
                file,
                this.usesFileChoice() ? fileChoice : choice,
                secondaryChoice,
              )
            : await this.data.paste(text, choice, secondaryChoice),
        );
      } catch (error) {
        this.errorMessage.set(toProblem(error).detail);
      } finally {
        this.busy.set(false);
      }
    });
  }
}
