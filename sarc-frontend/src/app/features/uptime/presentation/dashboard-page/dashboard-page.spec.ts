import { Component, input, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { LucideFileSpreadsheet, LucideFileText } from '@lucide/angular';

import { UptimeSummaryResponse } from '../../../../core/api/generated';
import { Notifier } from '../../../../core/notifications/notifier';
import { DashboardFacade } from '../../application/dashboard-facade';
import { DashboardPage } from './dashboard-page';

/** Doble de ChartView: recuerda lo que la pantalla le entrega sin dibujar un canvas. */
@Component({ selector: 'sarc-chart-view', template: '' })
class ChartStub {
  readonly kind = input<string>();
  readonly labels = input<readonly string[]>([]);
  readonly series = input<{ label: string; values: readonly (number | null)[] }>();
  readonly horizontal = input(false);
  readonly format = input<(value: number) => string>();
  readonly description = input<string>();
}

@Component({ selector: 'sarc-states-chart', template: '' })
class StatesStub {
  readonly composition = input<unknown>();
}

@Component({ selector: 'sarc-dashboard-results', template: '' })
class ResultsStub {
  readonly connectors = input<unknown>();
  readonly equipment = input<unknown>();
  readonly exclusions = input<unknown>();
  readonly scope = input<string>();
  readonly scopeLabel = input<string>();
}

@Component({ selector: 'sarc-uptime-filter-bar', template: '' })
class FilterBarStub {
  readonly filters = input<unknown>();
  readonly scope = input<unknown>();
  readonly hasFilters = input<boolean>();
  readonly weeks = input<unknown>();
  readonly weeksLoading = input<boolean>();
  readonly applied = input<string>();
}

function summary(overrides: Record<string, unknown> = {}): UptimeSummaryResponse {
  return {
    resolvedPeriod: { kind: 'NONE', timeZone: 'America/Guayaquil' },
    trend: [],
    notices: [],
    cutOff: '2026-12-01T17:00:00Z',
    selection: { basis: 'NONE', timeZone: 'America/Guayaquil' },
    temporalReconciliationCount: 0,
    ...overrides,
  } as UptimeSummaryResponse;
}

const WEEKLY = {
  enabled: true,
  method: 'ENERLINK_WEEKLY_REPORT',
  methodLabel: 'Porcentaje informado por Enerlink',
  label: 'Informe semanal oficial',
  fromWeek: '2026-11-02',
  toWeek: '2026-11-23',
  kpi: { value: '80.00', pairs: 3, expectedPairs: 4, coverage: 75, inReview: 1 },
  weeks: [
    { weekStart: '2026-11-02', value: '98.00', status: 'MEASURED', pairs: 1 },
    { weekStart: '2026-11-09', value: '0.00', status: 'MEASURED', pairs: 1 },
    { weekStart: '2026-11-16', status: 'NO_MEASUREMENT', pairs: 0 },
    { weekStart: '2026-11-23', status: 'IN_REVIEW', pairs: 0 },
  ],
  connectors: [
    {
      connectorId: 'c1',
      label: 'Estación / Conector 1',
      weekStart: '2026-11-02',
      value: '98.00',
      provenance: 'REPORTED',
      provenanceLabel: 'Porcentaje informado por Enerlink',
      route: 'REPORT_FILE',
    },
    {
      connectorId: 'c2',
      label: 'Estación / Conector 2',
      weekStart: '2026-11-09',
      value: '0.00',
      provenance: 'DERIVED_FROM_STATES',
      provenanceLabel: 'Calculado con los cuatro estados entregados por Enerlink',
      route: 'CAPTURE',
      realStart: '2026-11-10T13:00:05Z',
      realEnd: '2026-11-17T13:00:05Z',
      states: { available: 0, occupied: 0, fault: 0, offline: 10080 },
    },
  ],
};

describe('DashboardPage · informe semanal oficial', () => {
  let fixture: ComponentFixture<DashboardPage>;

  function setup(data: UptimeSummaryResponse, trendAvailable = false): void {
    const facade = {
      filters: signal({}),
      scope: signal([]),
      hasFilters: signal(false),
      downloading: signal(undefined),
      loading: signal(false),
      error: signal(''),
      summary: signal<UptimeSummaryResponse | null>(data),
      refreshFailed: signal(false),
      notices: signal([]),
      headline: signal(null),
      secondary: signal(null),
      rangeLabel: signal(''),
      weeks: signal([]),
      weeksLoading: signal(false),
      appliedLabel: signal(''),
      announcement: signal(''),
      trendAvailable: signal(trendAvailable),
      connectors: signal([]),
      equipment: signal([]),
      exclusions: signal([]),
      referenceConnectors: signal([]),
      referenceEquipment: signal([]),
      referenceExclusions: signal([]),
      load: vi.fn(async () => undefined),
      searchScope: vi.fn(async () => undefined),
    };
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [{ provide: Notifier, useValue: { success: vi.fn(), error: vi.fn() } }],
    });
    TestBed.overrideComponent(DashboardPage, {
      set: {
        imports: [
          ChartStub,
          StatesStub,
          ResultsStub,
          FilterBarStub,
          MatButtonModule,
          MatProgressBarModule,
          LucideFileSpreadsheet,
          LucideFileText,
        ],
        providers: [{ provide: DashboardFacade, useValue: facade }],
      },
    });
    fixture = TestBed.createComponent(DashboardPage);
    fixture.detectChanges();
  }

  const text = () => (fixture.nativeElement as HTMLElement).textContent?.replace(/\s+/g, ' ') ?? '';

  it('sin reconocimiento no hay bloque oficial y el tablero es el de siempre', () => {
    setup(summary());

    expect(text()).not.toContain('Informe semanal oficial');
    expect(text()).toContain('Tendencia semanal oficial');
  });

  it('muestra el bloque con la cifra, la cobertura, «En revisión: N» y el método', () => {
    setup(summary({ weeklyOfficial: WEEKLY }));

    const content = text();
    expect(content).toContain('Informe semanal oficial');
    expect(content).toContain('Porcentaje informado por Enerlink');
    expect(content).toMatch(/80[.,]00/);
    expect(content).toContain('Cobertura · 3 de 4 pares');
    expect(content).toContain('En revisión: 1');
    expect(content).not.toContain('PROVISIONAL');
  });

  it('dos gráficas, una por método, cada una con su título', () => {
    setup(summary({ weeklyOfficial: WEEKLY }), true);

    const titles = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.charts h2'),
    ).map((title) => title.textContent?.replace(/\s+/g, ' ').trim());
    expect(titles).toContain('Informe semanal oficial · Porcentaje informado por Enerlink');
    expect(titles).toContain('Uptime calculado con minutos de la semana calendario exacta');
  });

  it('una semana sin cifra es un hueco y un 0,00 % es una caída medida', () => {
    setup(summary({ weeklyOfficial: WEEKLY }));

    const chart = fixture.debugElement.query((element) => element.name === 'sarc-chart-view')
      ?.componentInstance as ChartStub;
    expect(chart.series()?.values).toEqual([98, 0, null, null]);
    const rows = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll(
        'table[aria-label^="Valores de la tendencia"] tbody tr',
      ),
    ).map((row) => row.textContent?.replace(/\s+/g, ' ').trim());
    expect(rows[0]).toContain('2 nov – 8 nov 2026');
    expect(rows[0]).toMatch(/98[.,]00/);
    expect(rows[1]).toMatch(/0[.,]00/);
    expect(rows[2]).toContain('Sin medición');
    expect(rows[3]).toContain('En revisión');
  });

  it('un solo informe es un solo punto con su valor visible en la tabla', () => {
    const one = {
      ...WEEKLY,
      weeks: [{ weekStart: '2026-11-02', value: '97.68', status: 'MEASURED', pairs: 1 }],
      kpi: { value: '97.68', pairs: 1, expectedPairs: 1, coverage: 100, inReview: 0 },
    };
    setup(summary({ weeklyOfficial: one }));

    const chart = fixture.debugElement.query((element) => element.name === 'sarc-chart-view')
      ?.componentInstance as ChartStub;
    expect(chart.series()?.values).toEqual([97.68]);
    expect(text()).toMatch(/97[.,]68/);
  });

  it('sin ningún punto dice que no se dibuja tendencia', () => {
    const none = {
      ...WEEKLY,
      weeks: [{ weekStart: '2026-11-02', status: 'NO_MEASUREMENT', pairs: 0 }],
      connectors: [],
      kpi: { pairs: 0, expectedPairs: 1, coverage: 0, inReview: 0 },
    };
    setup(summary({ weeklyOfficial: none }));

    expect(text()).toContain('Sin semanas oficiales no se dibuja tendencia');
    expect(text()).toContain('Sin medición');
  });

  it('la tabla desplazable de conectores se alcanza con el teclado y tiene nombre (FR-163)', () => {
    setup(summary({ weeklyOfficial: WEEKLY }));
    const region = (fixture.nativeElement as HTMLElement).querySelector('.weekly-scroll');

    expect(region?.getAttribute('tabindex')).toBe('0');
    expect(region?.getAttribute('role')).toBe('region');
    expect(region?.getAttribute('aria-labelledby')).toBe('weekly-connectors-title');
  });

  it('la tabla de conectores trae Procedencia y Vía, el horario con segundos y «No informado»', () => {
    setup(summary({ weeklyOfficial: WEEKLY }));

    const headers = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.weekly-table th'),
    ).map((header) => header.textContent?.trim());
    expect(headers).toContain('Procedencia');
    expect(headers).toContain('Vía');
    const content = text();
    expect(content).toContain('Porcentaje informado por Enerlink');
    expect(content).toContain('Calculado con los cuatro estados entregados por Enerlink');
    expect(content).toContain('Excel semanal');
    expect(content).toContain('Captura');
    expect(content).toContain('Horario real no informado');
    expect(content).toContain('08:00:05');
    expect(content).toContain('0 · 0 · 0 · 10080');
    expect(content).toContain('No informado');
  });
});
