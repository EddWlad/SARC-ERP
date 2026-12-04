import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { FileSaver } from '../../../core/files/file-saver';
import { DashboardFacade } from './dashboard-facade';

const BASE = '/api/v1/uptime';
const page = (content: unknown[] = []) => ({
  content,
  page: 0,
  size: 100,
  totalElements: content.length,
  totalPages: 1,
});

const summary = (over: object = {}) => ({
  resolvedPeriod: {
    kind: 'PROVISIONAL',
    periodType: 'ROLLING_7D',
    from: '2026-10-24T19:00:00Z',
    to: '2026-10-31T19:00:00Z',
    timeZone: 'America/Guayaquil',
  },
  provisional: { uptimePercent: '97.29' },
  coverage: { included: 1, denominator: 2, byState: {}, pendingLink: 0 },
  trend: [],
  notices: ['NO_OFFICIAL_WEEK'],
  cutOff: '2026-11-01T17:00:00Z',
  ...over,
});

describe('DashboardFacade', () => {
  let facade: DashboardFacade;
  let http: HttpTestingController;
  const files = {
    download: vi.fn((response: { subscribe: (next: object) => void }) => {
      response.subscribe({});
      return Promise.resolve();
    }),
  };

  it('applies a filter at once, drops empty values and clears them all', () => {
    facade.updateFilters({ network: 'JAC', brand: '' });
    expect(facade.filters()).toEqual({ network: 'JAC' });
    expect(facade.hasFilters()).toBe(true);
    facade.clearFilters();
    expect(facade.filters()).toEqual({});
    expect(facade.hasFilters()).toBe(false);
    http.match(() => true);
  });

  it('ignores a slower answer for filters that were already replaced', async () => {
    const summaryFor = (network: string) =>
      http.expectOne((r) => r.url === `${BASE}/summary` && r.params.get('network') === network);
    facade.updateFilters({ network: 'JAC' });
    const stale = summaryFor('JAC');
    facade.updateFilters({ network: 'KIA' });
    summaryFor('KIA').flush(summary({ cutOff: '2026-11-02T17:00:00Z' }));
    stale.flush(summary({ cutOff: '2026-11-01T17:00:00Z' }));
    await vi.waitFor(() => {
      http.match(() => true).forEach((request) => request.flush(page()));
      expect(facade.summary()?.cutOff).toBe('2026-11-02T17:00:00Z');
    });
  });

  it('downloads the report with the applied filters', async () => {
    facade.filters.set({ periodKind: 'OFFICIAL', network: 'JAC' });

    await facade.downloadReport('PDF');

    const request = http.expectOne((item) => item.url === `${BASE}/report`);
    expect(request.request.params.get('format')).toBe('PDF');
    expect(request.request.params.get('periodKind')).toBe('OFFICIAL');
    expect(request.request.params.get('network')).toBe('JAC');
    expect((files.download.mock.calls.at(-1) as unknown[])[1]).toBe('uptime.pdf');
    expect(facade.downloading()).toBeUndefined();
  });

  async function answer(body: object) {
    const loading = facade.load();
    http.expectOne((request) => request.url === `${BASE}/summary`).flush(body);
    await vi.waitFor(() => {
      http.expectOne((request) => request.url === `${BASE}/results/connectors`).flush(page());
      http.expectOne((request) => request.url === `${BASE}/results/equipment`).flush(page());
      http.expectOne((request) => request.url === `${BASE}/results/exclusions`).flush(page());
    });
    await loading;
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        DashboardFacade,
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: FileSaver, useValue: files },
      ],
    });
    facade = TestBed.inject(DashboardFacade);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('rotula la cifra con el tipo y el rango real', async () => {
    await answer(summary());

    // Sin «provisional»: la ventana se nombra por su período (CC-PRD-012).
    expect(facade.headline()?.label).toBe('ÚLTIMOS 7 DÍAS');
    expect(facade.headline()?.kpiLabel).toBe('Uptime');
    expect(facade.headline()?.official).toBe(false);
    expect(facade.headline()?.uptimePercent).toBe('97.29');
    expect(facade.rangeLabel()).toContain('24/10/2026');
    expect(facade.rangeLabel()).toContain('America/Guayaquil');
  });

  it('traduce los avisos', async () => {
    await answer(summary());

    expect(facade.notices()[0]).toContain('cifra oficial');
  });

  it('sin tendencia explica por que', async () => {
    await answer(summary());

    expect(facade.trendAvailable()).toBe(false);
  });

  it('oculta el bloque operativo si no llega', async () => {
    await answer(summary());
    expect(facade.summary()?.operations).toBeUndefined();

    await answer(
      summary({ operations: { observed: 1, readyToValidate: 0, correctionsPending: 0 } }),
    );
    expect(facade.summary()?.operations?.observed).toBe(1);
  });

  it('el filtro de periodo viaja al backend', async () => {
    facade.filters.update((filters) => ({ ...filters, network: 'JAC' }));
    const loading = facade.load();
    const request = http.expectOne((call) => call.url === `${BASE}/summary`);
    expect(request.request.params.get('network')).toBe('JAC');
    expect(request.request.params.has('from')).toBe(false);
    request.flush({ detail: 'x' }, { status: 500, statusText: 'Error' });
    await loading;
  });

  it('un fallo de refresco conserva los datos y avisa', async () => {
    await answer(summary());

    const refreshing = facade.refresh();
    http
      .expectOne((request) => request.url === `${BASE}/summary`)
      .flush({ detail: 'x' }, { status: 500, statusText: 'Error' });
    await refreshing;

    expect(facade.refreshFailed()).toBe(true);
    expect(facade.headline()?.uptimePercent).toBe('97.29');
  });

  it('un refresco correcto limpia el aviso', async () => {
    await answer(summary());
    facade.refreshFailed.set(true);

    await answer(summary());

    expect(facade.refreshFailed()).toBe(false);
  });
  it('fija la referencia resuelta y consulta los dos apartados sin limites falsos', async () => {
    const loading = facade.load();
    http
      .expectOne((request) => request.url === BASE + '/summary')
      .flush({
        ...summary(),
        resolvedPeriod: {
          kind: 'PROVISIONAL',
          periodType: 'ROLLING_7D',
          timeZone: 'America/Guayaquil',
        },
        selection: {
          basis: 'REFERENCE_WEEK',
          referenceWeek: '2026-10-26',
          periodType: 'ROLLING_7D',
          timeZone: 'America/Guayaquil',
        },
        referenceReport: { uptimePercent: '50.00', aggregationMethod: 'REPORT_MEAN' },
      });
    await Promise.resolve();
    const requests = http.match((request) => request.url.includes(BASE + '/results/'));
    requests.forEach((request) => request.flush(page()));
    await loading;
    expect(requests.length).toBe(6);
    expect(
      requests.every((request) => request.request.params.get('referenceWeek') === '2026-10-26'),
    ).toBe(true);
    expect(
      requests.some(
        (request) => request.request.params.get('temporalSection') === 'REFERENCE_WEEK',
      ),
    ).toBe(true);
    expect(requests.every((request) => !request.request.params.has('from'))).toBe(true);
    expect(facade.rangeLabel()).toContain('2026-10-26');
    facade.updateFilters({ network: 'KIA' });
    const filtered = http.expectOne((request) => request.url === BASE + '/summary');
    expect(filtered.request.params.get('referenceWeek')).toBe('2026-10-26');
    filtered.flush({
      ...summary(),
      selection: { basis: 'REFERENCE_WEEK', referenceWeek: '2026-10-26' },
      referenceReport: { uptimePercent: null },
      cutOff: '2026-11-02T17:00:00Z',
    });
    await vi.waitFor(() => {
      http
        .match((request) => request.url.includes(BASE + '/results/'))
        .forEach((request) => request.flush(page()));
      expect(facade.summary()?.cutOff).toBe('2026-11-02T17:00:00Z');
    });
    expect(facade.summary()?.referenceReport?.uptimePercent).toBeNull();
    const refreshing = facade.refresh();
    http
      .expectOne((request) => request.url === BASE + '/summary')
      .flush({ detail: 'Fallo' }, { status: 500, statusText: 'Error' });
    await refreshing;
    expect(facade.refreshFailed()).toBe(true);
    expect(facade.summary()?.cutOff).toBe('2026-11-02T17:00:00Z');
  });

  describe('semanas del selector (US7)', () => {
    const week = (weekStart: string, label: string) => ({
      weekStart,
      weekEnd: weekStart,
      label,
      hasReadings: true,
      officialStatus: 'OFFICIAL' as const,
    });
    const weeks = (list: ReturnType<typeof week>[], defaultWeek?: string) => ({
      weeks: list,
      defaultWeek: defaultWeek ?? list[0]?.weekStart ?? null,
    });

    function flushWeeks(body: object, network?: string) {
      const request = http.expectOne((item) => item.url === `${BASE}/weeks`);
      expect(request.request.params.get('purpose')).toBe('DASHBOARD');
      expect(request.request.params.get('network')).toBe(network ?? null);
      expect(request.request.params.has('periodType')).toBe(false);
      request.flush(body);
    }

    async function flushSummary() {
      await vi.waitFor(() => {
        http.expectOne((item) => item.url === `${BASE}/summary`).flush(summary());
      });
      await vi.waitFor(() => {
        http.match(() => true).forEach((request) => request.flush(page()));
        expect(facade.loading()).toBe(false);
      });
    }

    it('«Últimos 7 días» toma la semana por defecto antes de pedir las cifras', async () => {
      facade.updateFilters({ periodKind: 'PROVISIONAL', periodType: 'ROLLING_7D' });
      flushWeeks(
        weeks([
          week('2026-11-23', '23 nov – 29 nov 2026'),
          week('2026-11-16', '16 nov – 22 nov 2026'),
        ]),
      );
      await vi.waitFor(() => expect(facade.filters().referenceWeek).toBe('2026-11-23'));
      await vi.waitFor(() => {
        const request = http.expectOne((item) => item.url === `${BASE}/summary`);
        expect(request.request.params.get('referenceWeek')).toBe('2026-11-23');
        request.flush(summary());
      });
      await vi.waitFor(() => {
        http.match(() => true).forEach((request) => request.flush(page()));
        expect(facade.loading()).toBe(false);
      });
      expect(facade.appliedLabel()).toBe('Semana 23 nov – 29 nov 2026');
      expect(facade.announcement()).toBe('');
    });

    it('al cambiar los filtros recarga la lista; si la semana desaparece elige la más reciente y lo anuncia', async () => {
      facade.updateFilters({
        periodKind: 'PROVISIONAL',
        periodType: 'ROLLING_7D',
        referenceWeek: '2026-11-16',
      });
      flushWeeks(
        weeks([
          week('2026-11-23', '23 nov – 29 nov 2026'),
          week('2026-11-16', '16 nov – 22 nov 2026'),
        ]),
      );
      await flushSummary();
      expect(facade.filters().referenceWeek).toBe('2026-11-16');

      facade.updateFilters({ network: 'JAC' });
      flushWeeks(weeks([week('2026-11-23', '23 nov – 29 nov 2026')]), 'JAC');
      await vi.waitFor(() => expect(facade.filters().referenceWeek).toBe('2026-11-23'));
      expect(facade.announcement()).toBe(
        'La semana 16 nov – 22 nov 2026 no tiene datos con estos filtros. Se muestra la más reciente, 23 nov – 29 nov 2026.',
      );
      await flushSummary();
    });

    it('con la misma lista de filtros no vuelve a pedir semanas; lista vacía queda vacía', async () => {
      facade.updateFilters({ periodKind: 'PROVISIONAL', periodType: 'ROLLING_7D' });
      flushWeeks(weeks([]));
      await flushSummary();
      expect(facade.weeks()).toEqual([]);
      expect(facade.filters().referenceWeek).toBeUndefined();

      facade.updateFilters({ periodKind: 'PROVISIONAL', periodType: 'ROLLING_7D' });
      http.expectNone((item) => item.url === `${BASE}/weeks`);
      await flushSummary();
    });

    it('«Semanas oficiales» rotula el rango aplicado', async () => {
      facade.updateFilters({ periodKind: 'OFFICIAL' });
      flushWeeks(
        weeks([
          week('2026-11-23', '23 nov – 29 nov 2026'),
          week('2026-11-02', '2 nov – 8 nov 2026'),
        ]),
      );
      await flushSummary();
      expect(facade.appliedLabel()).toBe(
        'Desde el primer informe semanal oficial hasta la última semana cerrada',
      );

      facade.updateFilters({ from: '2026-11-02', to: '2026-11-30' });
      await flushSummary();
      expect(facade.appliedLabel()).toBe('Semanas del 2 nov – 8 nov 2026 al 23 nov – 29 nov 2026');
    });
  });
});
