import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { WeeklyDecisionData, WeeklyDecisionDialog } from './weekly-decision-dialog';
import { axeViolations } from '../../../../shared/testing/axe';

describe('WeeklyDecisionDialog', () => {
  const close = vi.fn();

  async function render(data: WeeklyDecisionData) {
    close.mockReset();
    TestBed.configureTestingModule({
      providers: [
        { provide: MatDialogRef, useValue: { close } },
        { provide: MAT_DIALOG_DATA, useValue: data },
      ],
    });
    const fixture = TestBed.createComponent(WeeklyDecisionDialog);
    await fixture.whenStable();
    return fixture;
  }

  const type = async (
    fixture: { whenStable(): Promise<unknown>; nativeElement: HTMLElement },
    selector: string,
    value: string,
  ) => {
    const field = fixture.nativeElement.querySelector(selector) as HTMLInputElement;
    field.value = value;
    field.dispatchEvent(new Event('input', { bubbles: true }));
    await fixture.whenStable();
  };

  const submit = async (fixture: {
    whenStable(): Promise<unknown>;
    nativeElement: HTMLElement;
  }) => {
    (fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement).click();
    await fixture.whenStable();
  };

  it('no cierra sin justificación y la pide con un mensaje', async () => {
    const fixture = await render({ title: 'Elegir', action: 'Elegir' });
    await submit(fixture);
    expect(close).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Indique la justificación de la decisión');
  });

  it('cierra con la justificación sin espacios sobrantes', async () => {
    const fixture = await render({ title: 'Elegir', action: 'Elegir' });
    await type(fixture, 'textarea', '  Coincide con el Excel  ');
    await submit(fixture);
    expect(close).toHaveBeenCalledWith({ justification: 'Coincide con el Excel' });
  });

  it('al asignar semana la exige además de la justificación', async () => {
    const fixture = await render({ title: 'Asignar', action: 'Asignar', withWeek: true });
    await type(fixture, 'textarea', 'Confirmado con Enerlink');
    await submit(fixture);
    expect(close).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Indique la semana de referencia');
    await type(fixture, 'input[type="date"]', '2026-11-09');
    await submit(fixture);
    expect(close).toHaveBeenCalledWith({
      justification: 'Confirmado con Enerlink',
      week: '2026-11-09',
    });
  });

  it('en lote pide la vía', async () => {
    const fixture = await render({ title: 'Lote', action: 'Resolver', withRoute: true });
    await type(fixture, 'textarea', 'Excel validado');
    await submit(fixture);
    expect(close).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Elija la vía');
  });

  it('rechaza más de 500 caracteres', async () => {
    const fixture = await render({ title: 'Elegir', action: 'Elegir' });
    await type(fixture, 'textarea', 'x'.repeat(501));
    await submit(fixture);
    expect(close).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Máximo 500 caracteres');
  });

  it('sin violaciones de axe al abrir y con los errores de un envío vacío (FR-163)', async () => {
    const fixture = await render({ title: 'Asignar semana', action: 'Asignar', withWeek: true });
    expect(await axeViolations(fixture.nativeElement)).toEqual([]);

    await submit(fixture);

    expect(await axeViolations(fixture.nativeElement)).toEqual([]);
  }, 30_000);
});
