import { TestBed } from '@angular/core/testing';
import { WritableSignal } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { ImportDialog, ImportDialogData } from './import-dialog';

function renderFixture(data: ImportDialogData) {
  TestBed.configureTestingModule({
    providers: [
      { provide: MAT_DIALOG_DATA, useValue: data },
      {
        provide: MatDialogRef,
        useValue: {
          close: vi.fn(),
          disableClose: false,
          backdropClick: () => ({ subscribe: vi.fn() }),
          keydownEvents: () => ({ subscribe: vi.fn() }),
        },
      },
    ],
  });
  const fixture = TestBed.createComponent(ImportDialog);
  fixture.detectChanges();
  return fixture;
}

function render(data: ImportDialogData) {
  return renderFixture(data).nativeElement as HTMLElement;
}

const base = {
  fileHint: 'Archivo',
  pasteHint: 'Filas',
  paste: () => Promise.reject(new Error('sin uso')),
};

describe('ImportDialog', () => {
  it('ofrece archivo y pegado cuando hay carga', () => {
    const element = render({ ...base, upload: () => Promise.reject(new Error('sin uso')) });

    expect(element.textContent).toContain('Pegar filas');
    expect(element.querySelector('input[type=file]')).not.toBeNull();
  });

  it('sin carga queda solo el pegado', () => {
    const element = render(base);

    expect(element.querySelector('input[type=file]')).toBeNull();
    expect(element.querySelector('mat-button-toggle-group')).toBeNull();
    expect(element.querySelector('textarea')).not.toBeNull();
  });
  it('al cargar un archivo pide su propia opción en lugar de la del pegado', () => {
    const choice = (label: string) => ({
      label,
      requiredMessage: 'Requerida',
      options: [{ value: 'x', label: 'X', hint: '' }],
    });
    const element = render({
      ...base,
      choice: choice('Ventana consultada'),
      fileChoice: choice('Semana del informe'),
      upload: () => Promise.reject(new Error('sin uso')),
    });

    expect(element.textContent).toContain('Semana del informe');
    expect(element.textContent).not.toContain('Ventana consultada');
  });

  it('exige portal para Enerlink y lo envía con el pegado', async () => {
    const paste = vi.fn().mockResolvedValue({ id: 'batch' });
    const option = (value: string, label: string) => ({ value, label, hint: '' });
    const fixture = renderFixture({
      ...base,
      paste,
      choice: {
        label: 'Plataforma',
        requiredMessage: 'Seleccione plataforma',
        options: [option('ENERLINK', 'Enerlink'), option('WALLBOX', 'Wallbox')],
      },
      secondaryChoice: {
        whenChoice: 'ENERLINK',
        label: 'Portal',
        requiredMessage: 'Seleccione portal',
        options: [option('AUTOEASTERN', 'Autoeastern')],
      },
    });
    const model = (
      fixture.componentInstance as unknown as {
        model: WritableSignal<{
          choice: string;
          fileChoice: string;
          secondaryChoice: string;
          text: string;
        }>;
      }
    ).model;
    model.set({ choice: 'ENERLINK', fileChoice: '', secondaryChoice: '', text: 'datos' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Portal');
    (fixture.nativeElement as HTMLElement)
      .querySelector('form')!
      .dispatchEvent(new Event('submit'));
    await vi.waitFor(() => expect(paste).not.toHaveBeenCalled());
    model.update((value) => ({ ...value, secondaryChoice: 'AUTOEASTERN' }));
    fixture.detectChanges();
    (fixture.nativeElement as HTMLElement)
      .querySelector('form')!
      .dispatchEvent(new Event('submit'));
    await vi.waitFor(() => expect(paste).toHaveBeenCalledWith('datos', 'ENERLINK', 'AUTOEASTERN'));
  });
});
