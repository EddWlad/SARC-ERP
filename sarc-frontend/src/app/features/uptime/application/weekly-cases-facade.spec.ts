import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';

import { WeeklyCaseItem } from '../../../core/api/generated';
import { UptimeApi } from '../data-access/uptime-api';
import { isBatchable, WeeklyCasesFacade } from './weekly-cases-facade';

function item(overrides: Partial<WeeklyCaseItem> = {}): WeeklyCaseItem {
  return {
    caseId: 'c1',
    connectorId: 'k1',
    connectorLabel: 'Equipo 1 · Conector 1',
    referenceWeek: '2026-11-16',
    reason: 'DUPLICATE',
    samePercent: true,
    candidates: [
      { measurementId: 'm1', validatedRevisionId: 'r1', route: 'CAPTURE', percent: 97.5 },
      { measurementId: 'm2', validatedRevisionId: 'r2', route: 'REPORT_FILE', percent: 97.5 },
    ],
    ...overrides,
  };
}

const PAGE = (items: WeeklyCaseItem[]) => ({
  items,
  totals: { duplicate: items.length, noReferenceWeek: 0, incoherentWeek: 0 },
  page: 0,
  size: 100,
  totalElements: items.length,
});

describe('WeeklyCasesFacade', () => {
  const api = {
    weeklyCases: vi.fn(),
    decideWeekly: vi.fn(),
    decideWeeklyBatch: vi.fn(),
  };

  function facade(items: WeeklyCaseItem[] = [item()]): WeeklyCasesFacade {
    vi.resetAllMocks();
    api.weeklyCases.mockReturnValue(of(PAGE(items)));
    TestBed.configureTestingModule({
      providers: [WeeklyCasesFacade, { provide: UptimeApi, useValue: api }],
    });
    return TestBed.inject(WeeklyCasesFacade);
  }

  it('solo un duplicado de igual porcentaje con semana se resuelve en lote', () => {
    expect(isBatchable(item())).toBe(true);
    expect(isBatchable(item({ samePercent: false }))).toBe(false);
    expect(isBatchable(item({ reason: 'NO_REFERENCE_WEEK', referenceWeek: null }))).toBe(false);
    expect(isBatchable(item({ reason: 'INCOHERENT_WEEK' }))).toBe(false);
  });

  it('carga los casos con el filtro por motivo y por mismo porcentaje', async () => {
    const f = facade();
    f.filterByReason('DUPLICATE');
    f.setSamePercent(true);
    await vi.waitFor(() => expect(api.weeklyCases).toHaveBeenCalledTimes(2));
    expect(api.weeklyCases).toHaveBeenLastCalledWith({
      reason: 'DUPLICATE',
      samePercent: true,
      size: 100,
    });
  });

  it('no deja seleccionar un caso que no admite lote', async () => {
    const f = facade([item(), item({ caseId: 'c2', samePercent: false })]);
    await f.load();
    f.toggle('c2');
    expect(f.selected().size).toBe(0);
    f.toggle('c1');
    expect([...f.selected()]).toEqual(['c1']);
    f.toggle('c1');
    expect(f.selected().size).toBe(0);
    f.selectAll();
    expect([...f.selected()]).toEqual(['c1']);
  });

  it('elige una candidata enviando la revisión que vio el analista', async () => {
    const f = facade();
    await f.load();
    api.decideWeekly.mockReturnValue(of(undefined));
    expect(await f.choose(f.items()[0], 'm2', 'Coincide con el Excel')).toBe(true);
    expect(api.decideWeekly).toHaveBeenCalledWith({
      connectorId: 'k1',
      referenceWeek: '2026-11-16',
      candidateRevisions: { m1: 'r1', m2: 'r2' },
      action: 'CHOOSE',
      chosenMeasurementId: 'm2',
      justification: 'Coincide con el Excel',
    });
    // Tras decidir, se vuelve a consultar la lista.
    expect(api.weeklyCases).toHaveBeenCalledTimes(2);
  });

  it('asigna la semana a una lectura sin semana', async () => {
    const orphan = item({
      caseId: 'c3',
      reason: 'NO_REFERENCE_WEEK',
      referenceWeek: null,
      candidates: [
        { measurementId: 'm9', validatedRevisionId: 'r9', route: 'CAPTURE', percent: 80 },
      ],
    });
    const f = facade([orphan]);
    await f.load();
    api.decideWeekly.mockReturnValue(of(undefined));
    await f.assignWeek(orphan, '2026-11-09', 'Semana confirmada con Enerlink');
    expect(api.decideWeekly).toHaveBeenCalledWith(
      expect.objectContaining({
        action: 'ASSIGN_WEEK',
        measurementId: 'm9',
        assignedWeek: '2026-11-09',
        justification: 'Semana confirmada con Enerlink',
      }),
    );
  });

  it('resuelve en lote por vía y muestra aplicados y los que siguen en revisión', async () => {
    const f = facade([item(), item({ caseId: 'c2', connectorId: 'k2' })]);
    await f.load();
    f.selectAll();
    api.decideWeeklyBatch.mockReturnValue(
      of({
        applied: 1,
        keptInReview: [{ connectorId: 'k2', referenceWeek: '2026-11-16' }],
        rejected: [],
      }),
    );
    expect(await f.resolveBatch('REPORT_FILE', 'Excel validado')).toBe(true);
    const body = api.decideWeeklyBatch.mock.calls[0][0];
    expect(body.route).toBe('REPORT_FILE');
    expect(body.justification).toBe('Excel validado');
    expect(body.cases).toHaveLength(2);
    expect(f.batch()?.applied).toBe(1);
    expect(f.selected().size).toBe(0);
  });

  it('si las candidatas cambiaron, muestra el error y recarga el caso vigente', async () => {
    const f = facade();
    await f.load();
    api.decideWeekly.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { code: 'UPTIME_WEEKLY_CASE_CHANGED', detail: 'El caso cambió.' },
          }),
      ),
    );
    expect(await f.choose(f.items()[0], 'm1', 'Motivo')).toBe(false);
    expect(f.error()).toBe('El caso cambió.');
    expect(api.weeklyCases).toHaveBeenCalledTimes(2);
  });
});
