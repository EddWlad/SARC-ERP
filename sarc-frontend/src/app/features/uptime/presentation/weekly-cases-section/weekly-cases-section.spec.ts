import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';

import { WeeklyCaseItem } from '../../../../core/api/generated';
import { provideUptimeApiStub } from '../../testing/uptime-api-stub';
import { WeeklyCasesSection } from './weekly-cases-section';
import { axeViolations } from '../../../../shared/testing/axe';

const candidates = (percent: number) => [
  { measurementId: 'm1', validatedRevisionId: 'r1', route: 'CAPTURE' as const, percent },
  { measurementId: 'm2', validatedRevisionId: 'r2', route: 'REPORT_FILE' as const, percent },
];

const ITEMS: WeeklyCaseItem[] = [
  {
    caseId: 'same',
    connectorId: 'k1',
    connectorLabel: 'Estación 1 · Conector 1',
    referenceWeek: '2026-11-16',
    reason: 'DUPLICATE',
    samePercent: true,
    candidates: candidates(97.5),
  },
  {
    caseId: 'different',
    connectorId: 'k2',
    connectorLabel: 'Estación 2 · Conector 1',
    referenceWeek: '2026-11-16',
    reason: 'DUPLICATE',
    samePercent: false,
    candidates: candidates(90),
  },
  {
    caseId: 'orphan',
    connectorId: 'k3',
    connectorLabel: 'Estación 3 · Conector 1',
    referenceWeek: null,
    reason: 'NO_REFERENCE_WEEK',
    samePercent: false,
    candidates: [{ measurementId: 'm9', validatedRevisionId: 'r9', route: 'CAPTURE', percent: 80 }],
  },
];

describe('WeeklyCasesSection', () => {
  const api = { weeklyCases: vi.fn(), decideWeekly: vi.fn(), decideWeeklyBatch: vi.fn() };
  const dialog = { open: vi.fn() };

  async function render(items: WeeklyCaseItem[] = ITEMS, total = items.length) {
    vi.resetAllMocks();
    api.weeklyCases.mockReturnValue(
      of({
        items,
        totals: { duplicate: 2, noReferenceWeek: 1, incoherentWeek: 0 },
        page: 0,
        size: 100,
        totalElements: total,
      }),
    );
    TestBed.configureTestingModule({
      providers: [provideUptimeApiStub(api), { provide: MatDialog, useValue: dialog }],
    });
    const fixture = TestBed.createComponent(WeeklyCasesSection);
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  const button = (root: HTMLElement, label: string) =>
    Array.from(root.querySelectorAll('button')).find((candidate) =>
      candidate.textContent?.includes(label),
    ) as HTMLButtonElement;

  it('muestra los totales por motivo y los casos con su motivo', async () => {
    const root = (await render()).nativeElement as HTMLElement;
    expect(root.textContent).toContain('Todos (3)');
    expect(root.textContent).toContain('Duplicado (2)');
    expect(root.textContent).toContain('Sin semana de referencia (1)');
    expect(root.textContent).toContain('Estación 3 · Conector 1');
    expect(root.textContent).toContain('Sin semana');
  });

  it('solo ofrece casilla en el duplicado de igual porcentaje', async () => {
    const root = (await render()).nativeElement as HTMLElement;
    const boxes = Array.from(root.querySelectorAll('tbody mat-checkbox'));
    expect(boxes).toHaveLength(1);
    expect(boxes[0].querySelector('input')?.getAttribute('aria-label')).toBe(
      'Seleccionar Estación 1 · Conector 1',
    );
  });

  it('«Resolver en lote» queda deshabilitado hasta elegir casos', async () => {
    const fixture = await render();
    const root = fixture.nativeElement as HTMLElement;
    expect(button(root, 'Resolver en lote').disabled).toBe(true);
    (root.querySelector('tbody input[type="checkbox"]') as HTMLInputElement).click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(button(root, 'Resolver en lote').textContent).toContain('(1)');
    expect(button(root, 'Resolver en lote').disabled).toBe(false);
  });

  it('elegir una candidata pide justificación y envía la decisión', async () => {
    const fixture = await render();
    dialog.open.mockReturnValue({
      afterClosed: () => of({ justification: 'Coincide con el Excel' }),
    });
    api.decideWeekly.mockReturnValue(of(undefined));
    const root = fixture.nativeElement as HTMLElement;
    button(root, 'Elegir esta').click();
    await vi.waitFor(() => expect(api.decideWeekly).toHaveBeenCalledOnce());
    expect(api.decideWeekly).toHaveBeenCalledWith(
      expect.objectContaining({
        action: 'CHOOSE',
        chosenMeasurementId: 'm1',
        justification: 'Coincide con el Excel',
      }),
    );
  });

  it('cancelar el diálogo no envía nada', async () => {
    const fixture = await render();
    dialog.open.mockReturnValue({ afterClosed: () => of(undefined) });
    button(fixture.nativeElement as HTMLElement, 'Elegir esta').click();
    await fixture.whenStable();
    expect(api.decideWeekly).not.toHaveBeenCalled();
  });

  it('muestra «Aplicados N · Siguen en revisión M» tras un lote', async () => {
    const fixture = await render();
    const root = fixture.nativeElement as HTMLElement;
    (root.querySelector('tbody input[type="checkbox"]') as HTMLInputElement).click();
    await fixture.whenStable();
    fixture.detectChanges();
    dialog.open.mockReturnValue({
      afterClosed: () => of({ justification: 'Excel validado', route: 'REPORT_FILE' }),
    });
    api.decideWeeklyBatch.mockReturnValue(
      of({
        applied: 0,
        keptInReview: [{ connectorId: 'k1', referenceWeek: '2026-11-16' }],
        rejected: [],
      }),
    );
    button(root, 'Resolver en lote').click();
    await vi.waitFor(() => expect(api.decideWeeklyBatch).toHaveBeenCalledOnce());
    await fixture.whenStable();
    fixture.detectChanges();
    expect(root.textContent).toContain('Aplicados 0 · Siguen en revisión 1');
  });

  it('una lectura fuera del margen se puede aceptar como oficial con justificación', async () => {
    const late: WeeklyCaseItem = {
      caseId: 'late',
      connectorId: 'k4',
      connectorLabel: 'Estación 4 · Conector 1',
      referenceWeek: '2026-11-23',
      reason: 'INCOHERENT_WEEK',
      samePercent: false,
      candidates: [
        {
          measurementId: 'm7',
          validatedRevisionId: 'r7',
          route: 'CAPTURE',
          percent: 91,
          realStart: '2026-11-23T05:00:00Z',
          realEnd: '2026-11-29T04:59:00Z',
        },
      ],
    };
    const fixture = await render([late]);
    const root = fixture.nativeElement as HTMLElement;
    expect(button(root, 'Elegir esta')).toBeUndefined();
    dialog.open.mockReturnValue({
      afterClosed: () => of({ justification: 'Termina a las 23:59' }),
    });
    api.decideWeekly.mockReturnValue(of(undefined));
    button(root, 'Aceptar como oficial').click();
    await vi.waitFor(() => expect(api.decideWeekly).toHaveBeenCalledOnce());
    expect(api.decideWeekly).toHaveBeenCalledWith(
      expect.objectContaining({
        action: 'CHOOSE',
        chosenMeasurementId: 'm7',
        justification: 'Termina a las 23:59',
      }),
    );
  });

  it('si hay más casos que los mostrados lo avisa', async () => {
    const root = (await render(ITEMS, 130)).nativeElement as HTMLElement;
    expect(root.textContent).toContain('Se muestran 3 de 130 casos');
  });

  it('sin casos muestra el estado vacío', async () => {
    const root = (await render([])).nativeElement as HTMLElement;
    expect(root.textContent).toContain('No hay casos semanales por revisar.');
  });

  it('sin violaciones de axe en la lista de casos (FR-163)', async () => {
    const root = (await render()).nativeElement as HTMLElement;

    expect(await axeViolations(root)).toEqual([]);
  }, 30_000);
});
