import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { EMPTY } from 'rxjs';

import { ObservationDetailResponse } from '../../../../core/api/generated';
import { axeViolations } from '../../../../shared/testing/axe';
import { MeasurementForm } from './measurement-form';

describe('MeasurementForm', () => {
  const blank = {
    periodStart: '',
    periodEnd: '',
    available: '',
    occupied: '',
    fault: '',
    offline: '',
    reportedPercent: '',
    statesReported: true,
  };

  function setup(weeklyReport = false) {
    const current = signal({
      equipmentName: 'Estación',
      ordinal: 1,
      connectorTypeName: 'CCS2',
    });
    const draft = signal({
      ...blank,
      periodStart: weeklyReport ? '' : '2026-10-26',
      periodEnd: weeklyReport ? '' : '2026-11-01',
      available: '1296',
      occupied: '105',
      fault: '0',
      offline: '39',
    });
    const busy = signal(false);
    const period = signal<{ weeklyReport?: boolean } | null>(
      weeklyReport ? { weeklyReport } : null,
    );
    const facade = {
      period,
      current,
      draft,
      busy,
      conflict: signal(false),
      notice: signal(undefined),
      error: signal(undefined),
      observed: signal<ObservationDetailResponse[]>([]),
      updateDraft: vi.fn(),
      fillFullWeekOffline: vi.fn(() =>
        draft.update((value) => ({
          ...value,
          available: '0',
          occupied: '0',
          fault: '0',
          offline: '10080',
          reportedPercent: '0',
        })),
      ),
      parseBlock: vi.fn(async () => true),
      save: vi.fn(async () => {
        busy.set(true);
        await Promise.resolve();
        current.set({ equipmentName: 'Estación', ordinal: 2, connectorTypeName: 'CCS2' });
        draft.set({ ...blank });
        busy.set(false);
        return true;
      }),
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
    const fixture = TestBed.createComponent(MeasurementForm);
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
    return { fixture, host: fixture.nativeElement as HTMLElement };
  }

  it('solicita solo las fechas del conector, sin hora ni segundos', () => {
    const { fixture, host } = setup();
    const dates = host.querySelectorAll<HTMLInputElement>('input[type="date"]');
    expect(dates.length).toBe(2);
    expect(host.querySelector('input[type="datetime-local"]')).toBeNull();
    expect(dates[0].value).toBe('2026-10-26');
    expect(dates[1].value).toBe('2026-11-01');
    fixture.nativeElement.remove();
  });

  describe('informe semanal oficial', () => {
    it('el horario real es opcional, con segundos, y vacío dice que no se informó', () => {
      const { fixture, host } = setup(true);
      const times = host.querySelectorAll<HTMLInputElement>('input[type="datetime-local"]');

      expect(times.length).toBe(2);
      expect(times[0].step).toBe('1');
      expect(times[1].step).toBe('1');
      expect(host.querySelector('input[type="date"]')).toBeNull();
      const text = host.textContent?.replace(/\s+/g, ' ') ?? '';
      expect(text).toContain('Horario real: Desde (opcional)');
      expect(text).toContain('Horario real: Hasta (opcional)');
      expect(text).toContain('Vacío: Horario real no informado');
      fixture.nativeElement.remove();
    });

    it('«Enerlink solo informó el porcentaje» oculta los estados y los muestra «No informado»', () => {
      const { fixture, host } = setup(true);
      expect(host.querySelector('[data-field="availableMinutes"]')).not.toBeNull();
      const check = host.querySelector<HTMLInputElement>('mat-checkbox input') as HTMLInputElement;

      check.click();
      fixture.detectChanges();

      expect(host.querySelector('[data-field="availableMinutes"]')).toBeNull();
      expect(host.querySelector('input[type="datetime-local"]')).toBeNull();
      expect(host.textContent).toContain('No informado');
      fixture.nativeElement.remove();
    });

    it('«Semana completa fuera de línea» rellena 0, 0, 0, 10.080 y 0 % editables', () => {
      const { fixture, host } = setup(true);
      const facade = TestBed.inject<{
        updateDraft: ReturnType<typeof vi.fn>;
        fillFullWeekOffline: ReturnType<typeof vi.fn>;
      }>(MAT_DIALOG_DATA);
      const full = Array.from(host.querySelectorAll('button')).find((button) =>
        button.textContent?.includes('Semana completa fuera de línea'),
      ) as HTMLButtonElement;

      full.click();
      fixture.detectChanges();

      expect(facade.updateDraft).toHaveBeenCalled();
      expect(facade.fillFullWeekOffline).toHaveBeenCalled();
      const value = (field: string) =>
        host.querySelector<HTMLInputElement>(`[data-field="${field}"]`)?.value;
      expect(value('availableMinutes')).toBe('0');
      expect(value('offlineMinutes')).toBe('10080');
      expect(value('reportedPercent')).toBe('0');
      expect(host.querySelector<HTMLInputElement>('[data-field="offlineMinutes"]')?.readOnly).toBe(
        false,
      );
      fixture.nativeElement.remove();
    });

    it('señala bajo el campo lo observado, conserva lo digitado y enfoca el primer error', async () => {
      const { fixture, host } = setup(true);
      const facade = TestBed.inject<{
        save: ReturnType<typeof vi.fn>;
        observed: ReturnType<typeof signal<ObservationDetailResponse[]>>;
        error: ReturnType<typeof signal<string | undefined>>;
      }>(MAT_DIALOG_DATA);
      facade.save.mockImplementation(async () => {
        facade.observed.set([
          {
            code: 'ZERO_PERCENT_WITH_UPTIME_STATES',
            validatable: false,
            field: 'availableMinutes',
            entered: '1296',
            expected: '0',
            message: 'Con 0 % informado, Disponible debería ser 0 h; se digitó 21,6 h',
          },
        ]);
        facade.error.set('La medición quedó guardada como observada y no se puede validar.');
        return false;
      });
      const save = Array.from(host.querySelectorAll('button')).find(
        (button) => button.textContent?.trim() === 'Guardar',
      ) as HTMLButtonElement;

      save.click();
      await vi.waitFor(() => {
        fixture.detectChanges();
        const available = host.querySelector<HTMLInputElement>('[data-field="availableMinutes"]');
        expect(available?.value).toBe('1296');
        expect(host.querySelector('mat-error')?.textContent).toContain(
          'Disponible debería ser 0 h',
        );
        expect(host.querySelector('[role="alert"]')?.textContent).toContain('observada');
        expect(document.activeElement).toBe(available);
      });

      // Corregir otro campo (el porcentaje) también habilita guardar de nuevo.
      const percent = host.querySelector<HTMLInputElement>('[data-field="reportedPercent"]')!;
      percent.value = '98';
      percent.dispatchEvent(new Event('input'));
      fixture.detectChanges();
      expect(host.querySelector('mat-error')).toBeNull();
      fixture.nativeElement.remove();
    });

    it('sin estados dice qué falta junto a cada campo y enfoca el primero (FR-164)', async () => {
      const { fixture, host } = setup(true);
      const facade = TestBed.inject<{
        save: ReturnType<typeof vi.fn>;
        draft: { update: (fn: (value: typeof blank) => typeof blank) => void };
      }>(MAT_DIALOG_DATA);
      facade.draft.update((value) => ({
        ...value,
        available: '',
        occupied: '',
        fault: '',
        offline: '',
      }));
      fixture.detectChanges();
      const save = Array.from(host.querySelectorAll('button')).find(
        (button) => button.textContent?.trim() === 'Guardar',
      ) as HTMLButtonElement;

      save.click();
      fixture.detectChanges();
      await fixture.whenStable();

      expect(facade.save).not.toHaveBeenCalled();
      for (const message of [
        'Ingrese los minutos disponibles',
        'Ingrese los minutos ocupados',
        'Ingrese los minutos con falla',
        'Ingrese los minutos fuera de línea',
      ]) {
        expect(host.textContent).toContain(message);
      }
      expect(host.textContent).not.toContain('Requerido');
      expect(document.activeElement?.closest('mat-form-field')?.textContent).toContain(
        'Disponible (min)',
      );
      fixture.nativeElement.remove();
    });

    it('sin fechas dice cuál falta junto a Desde y Hasta y enfoca Desde (FR-164)', async () => {
      const { fixture, host } = setup();
      const facade = TestBed.inject<{
        save: ReturnType<typeof vi.fn>;
        draft: { update: (fn: (value: typeof blank) => typeof blank) => void };
      }>(MAT_DIALOG_DATA);
      facade.draft.update((value) => ({ ...value, periodStart: '', periodEnd: '' }));
      fixture.detectChanges();
      const save = Array.from(host.querySelectorAll('button')).find(
        (button) => button.textContent?.trim() === 'Guardar',
      ) as HTMLButtonElement;

      save.click();
      fixture.detectChanges();
      await fixture.whenStable();

      expect(facade.save).not.toHaveBeenCalled();
      const fieldText = (label: string) =>
        Array.from(host.querySelectorAll('mat-form-field')).find((field) =>
          field.querySelector('mat-label')?.textContent?.includes(label),
        )?.textContent;
      expect(fieldText('Desde (fecha)')).toContain('Indique la fecha Desde');
      expect(fieldText('Hasta (fecha')).toContain('Indique la fecha Hasta');
      expect(document.activeElement?.closest('mat-form-field')?.textContent).toContain(
        'Desde (fecha)',
      );
      fixture.nativeElement.remove();
    });

    it('guarda sin horario real: no exige Desde ni Hasta', async () => {
      const { fixture, host } = setup(true);
      const facade = TestBed.inject<{ save: ReturnType<typeof vi.fn> }>(MAT_DIALOG_DATA);
      const save = Array.from(host.querySelectorAll('button')).find(
        (button) => button.textContent?.trim() === 'Guardar',
      ) as HTMLButtonElement;

      save.click();
      await fixture.whenStable();

      expect(facade.save).toHaveBeenCalledWith(false);
      expect(host.textContent).not.toContain('Indique la fecha Desde');
      fixture.nativeElement.remove();
    });
  });

  it('entrega a la fachada lo digitado antes de interpretar el bloque', async () => {
    const { fixture, host } = setup();
    const facade = TestBed.inject<{
      updateDraft: ReturnType<typeof vi.fn>;
      parseBlock: ReturnType<typeof vi.fn>;
    }>(MAT_DIALOG_DATA);
    const text = host.querySelector('textarea') as HTMLTextAreaElement;
    text.value = '163 hrs 35 mins - Disponible';
    text.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    const parse = Array.from(host.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Interpretar'),
    ) as HTMLButtonElement;

    parse.click();
    await fixture.whenStable();

    expect(facade.updateDraft).toHaveBeenCalledWith(
      expect.objectContaining({ periodStart: '2026-10-26', periodEnd: '2026-11-01' }),
    );
    expect(facade.updateDraft.mock.invocationCallOrder[0]).toBeLessThan(
      facade.parseBlock.mock.invocationCallOrder[0],
    );
    expect(facade.parseBlock).toHaveBeenCalledWith('163 hrs 35 mins - Disponible');
    fixture.nativeElement.remove();
  });

  it('keeps the keyboard inside the form after moving to the next connector', async () => {
    const { fixture, host } = setup();
    const next = Array.from(host.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Guardar y siguiente'),
    ) as HTMLButtonElement;

    next.focus();
    next.click();
    await vi.waitFor(() => {
      fixture.detectChanges();
      expect(host.querySelector('.target')?.textContent).toContain('Conector 2');
      expect(document.activeElement).toBe(host.querySelector('textarea'));
    });
    fixture.nativeElement.remove();
  });

  it('sin violaciones de axe, con datos y con los errores de un guardado vacío (FR-163)', async () => {
    const { fixture, host } = setup();
    expect(await axeViolations(host)).toEqual([]);

    const facade = TestBed.inject<{
      draft: { update: (fn: (value: typeof blank) => typeof blank) => void };
    }>(MAT_DIALOG_DATA);
    facade.draft.update(() => ({ ...blank }));
    fixture.detectChanges();
    (
      Array.from(host.querySelectorAll('button')).find(
        (button) => button.textContent?.trim() === 'Guardar',
      ) as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(await axeViolations(host)).toEqual([]);
    fixture.nativeElement.remove();
  }, 30_000);
});
