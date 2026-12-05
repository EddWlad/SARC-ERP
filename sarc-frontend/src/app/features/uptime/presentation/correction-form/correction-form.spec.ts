import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { EMPTY } from 'rxjs';

import { CorrectionForm } from './correction-form';
import { axeViolations } from '../../../../shared/testing/axe';

describe('CorrectionForm (uptime)', () => {
  function setup(detail: Record<string, unknown>) {
    const facade = {
      detail: signal(detail),
      busy: signal(false),
      error: signal(''),
      correct: vi.fn(async () => true),
    };
    TestBed.configureTestingModule({
      providers: [
        { provide: MAT_DIALOG_DATA, useValue: facade },
        { provide: MatDialog, useValue: { open: vi.fn() } },
        {
          provide: MatDialogRef,
          useValue: {
            close: vi.fn(),
            backdropClick: () => EMPTY,
            keydownEvents: () => EMPTY,
            disableClose: false,
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(CorrectionForm);
    fixture.detectChanges();
    return { fixture, facade, host: fixture.nativeElement as HTMLElement };
  }

  async function submit(fixture: ReturnType<typeof setup>['fixture'], host: HTMLElement) {
    const justification = host.querySelector('textarea') as HTMLTextAreaElement;
    justification.value = 'Corrige el informe';
    justification.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    (host.querySelector('button[type="submit"]') as HTMLButtonElement).click();
    await fixture.whenStable();
  }

  it('sin estados informados muestra «No informado» y corrige sin enviar minutos', async () => {
    const { fixture, facade, host } = setup({
      periodType: 'EXACT_WEEK',
      uptimeBasis: 'REPORTED_PERCENT',
      statesReported: false,
      reportedPercent: '0',
    });

    expect(host.querySelector('[data-field="availableMinutes"]')).toBeNull();
    expect(host.textContent).toContain('No informado');

    await submit(fixture, host);

    expect(facade.correct).toHaveBeenCalledWith(
      expect.not.objectContaining({ availableMinutes: expect.anything() }),
    );
  });

  it('sin justificación lo dice bajo el campo y no corrige (FR-164)', async () => {
    const { fixture, facade, host } = setup({
      periodType: 'EXACT_WEEK',
      uptimeBasis: 'REPORTED_PERCENT',
      statesReported: false,
      reportedPercent: '0',
    });

    (host.querySelector('button[type="submit"]') as HTMLButtonElement).click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(facade.correct).not.toHaveBeenCalled();
    const field = host.querySelector('textarea')?.closest('mat-form-field');
    expect(field?.querySelector('mat-error')?.textContent?.trim()).toBe(
      'Escriba la justificación de la corrección',
    );
  });

  it('señala bajo el campo lo que impide validar mientras conserve ese valor', () => {
    const { fixture, host } = setup({
      periodType: 'EXACT_WEEK',
      uptimeBasis: 'REPORTED_PERCENT',
      statesReported: true,
      availableMinutes: 720,
      faultMinutes: 0,
      offlineMinutes: 9360,
      observationDetails: [
        {
          code: 'ZERO_PERCENT_WITH_UPTIME_STATES',
          validatable: false,
          field: 'availableMinutes',
          entered: '720',
          expected: '0',
          message: 'Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h',
        },
      ],
    });
    const available = host.querySelector<HTMLInputElement>('[data-field="availableMinutes"]')!;
    available.dispatchEvent(new Event('blur'));
    fixture.detectChanges();
    expect(host.querySelector('mat-error')?.textContent).toContain('Disponible debería ser 0 h');

    available.value = '0';
    available.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(host.querySelector('mat-error')).toBeNull();
  });

  it('sin violaciones de axe al abrir y con los errores de un envío vacío (FR-163)', async () => {
    const { fixture, host } = setup({
      periodType: 'EXACT_WEEK',
      uptimeBasis: 'REPORTED_PERCENT',
      statesReported: false,
      reportedPercent: '0',
    });
    expect(await axeViolations(host)).toEqual([]);

    (host.querySelector('button[type="submit"]') as HTMLButtonElement).click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(await axeViolations(host)).toEqual([]);
  }, 30_000);
});
