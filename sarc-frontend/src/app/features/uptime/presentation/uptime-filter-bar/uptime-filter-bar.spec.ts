import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { WeekOption } from '../../../../shared/ui/week-select/week-option';
import { UptimeFilters } from '../../application/dashboard-facade';
import { UptimeFilterBar } from './uptime-filter-bar';
import { axeViolations } from '../../../../shared/testing/axe';

const WEEKS: WeekOption[] = [
  {
    weekStart: '2026-11-23',
    weekEnd: '2026-11-29',
    label: '23 nov – 29 nov 2026',
    hasReadings: true,
  },
  {
    weekStart: '2026-11-16',
    weekEnd: '2026-11-22',
    label: '16 nov – 22 nov 2026',
    hasReadings: true,
  },
  {
    weekStart: '2026-11-09',
    weekEnd: '2026-11-15',
    label: '9 nov – 15 nov 2026',
    hasReadings: true,
  },
];

@Component({
  imports: [UptimeFilterBar],
  template: `
    <sarc-uptime-filter-bar
      [filters]="filters()"
      [scope]="[]"
      [hasFilters]="false"
      [weeks]="weeks()"
      [applied]="applied()"
      (filtersChange)="changes.push($event); filters.set({ ...filters(), ...$event })"
    />
  `,
})
class Host {
  readonly filters = signal<UptimeFilters>({});
  readonly weeks = signal<readonly WeekOption[]>(WEEKS);
  readonly applied = signal('');
  readonly changes: Partial<UptimeFilters>[] = [];
}

describe('UptimeFilterBar', () => {
  function setup() {
    const fixture = TestBed.createComponent(Host);
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
    const host = fixture.nativeElement as HTMLElement;
    const chip = (label: string) =>
      Array.from(host.querySelectorAll<HTMLElement>('mat-chip-option')).find(
        (item) => item.textContent?.trim() === label,
      ) as HTMLElement;
    const choose = async (label: string) => {
      (
        (chip(label).querySelector('button, [role="option"]') as HTMLElement) ?? chip(label)
      ).click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();
    };
    return { fixture, host, chip, choose };
  }

  it('«Últimos 7 días» usa el selector de semanas, no un campo de fecha', async () => {
    const { fixture, host, choose } = setup();

    await choose('Últimos 7 días');

    expect(host.querySelector('sarc-week-select')).not.toBeNull();
    expect(host.querySelector('input[type="date"]')).toBeNull();
    expect(host.querySelector('mat-date-range-input')).toBeNull();
    expect(fixture.componentInstance.changes.at(-1)).toEqual(
      expect.objectContaining({ periodKind: 'PROVISIONAL', periodType: 'ROLLING_7D' }),
    );
    fixture.nativeElement.remove();
  });

  it('el chip activo queda seleccionado y el período aplicado se lee debajo', async () => {
    const { fixture, host, chip, choose } = setup();
    fixture.componentInstance.applied.set('Semana 23 nov – 29 nov 2026');

    await choose('Últimos 7 días');

    expect(host.querySelector('mat-chip-listbox')?.getAttribute('aria-label')).toBe('Período');
    const selected = (element: HTMLElement) =>
      element.matches('[aria-selected="true"]') ||
      !!element.querySelector('[aria-selected="true"]');
    expect(selected(chip('Últimos 7 días'))).toBe(true);
    expect(selected(chip('Más reciente'))).toBe(false);

    // Pulsar otra vez el chip activo no deja la barra sin período.
    await choose('Últimos 7 días');
    expect(selected(chip('Últimos 7 días'))).toBe(true);
    expect(host.querySelector('.applied')?.textContent).toContain('Semana 23 nov – 29 nov 2026');
    fixture.nativeElement.remove();
  });

  it('el calendario de rango solo aparece con «Personalizado»', async () => {
    const { fixture, host, choose } = setup();
    expect(host.querySelector('mat-date-range-input')).toBeNull();

    await choose('Personalizado');

    expect(host.querySelector('mat-date-range-input')).not.toBeNull();
    expect(host.querySelector('sarc-week-select')).toBeNull();
    fixture.nativeElement.remove();
  });

  it('«Semanas oficiales» muestra «Desde la semana» y «Hasta la semana» y aplica lunes a lunes', async () => {
    const { fixture, host, choose } = setup();

    await choose('Semanas oficiales');

    const selects = host.querySelectorAll('sarc-week-select');
    expect(selects.length).toBe(2);
    const text = host.textContent ?? '';
    expect(text).toContain('Desde la semana');
    expect(text).toContain('Hasta la semana');
    expect(fixture.componentInstance.changes.at(-1)).toEqual(
      expect.objectContaining({ periodKind: 'OFFICIAL', from: undefined, to: undefined }),
    );

    const bar = fixture.debugElement.children[0].componentInstance as unknown as {
      officialChanged(from: string | null, to: string | null): void;
    };
    bar.officialChanged('2026-11-09', null);
    expect(fixture.componentInstance.changes.at(-1)).toEqual(
      expect.objectContaining({ periodKind: 'OFFICIAL', from: '2026-11-09', to: '2026-11-30' }),
    );
    bar.officialChanged('2026-11-23', '2026-11-09');
    fixture.detectChanges();
    expect(host.querySelector('.range-error')?.textContent).toContain('no puede ser posterior');
    fixture.nativeElement.remove();
  });

  it('cambiar de semana son dos acciones: abrir el selector y elegir', async () => {
    const { fixture, host, choose } = setup();
    await choose('Últimos 7 días');

    const trigger = host.querySelector('sarc-week-select mat-select') as HTMLElement;
    trigger.click();
    fixture.detectChanges();
    await fixture.whenStable();
    const option = Array.from(document.querySelectorAll<HTMLElement>('mat-option')).find((item) =>
      item.textContent?.includes('16 nov – 22 nov 2026'),
    ) as HTMLElement;
    option.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.changes.at(-1)).toEqual(
      expect.objectContaining({ periodType: 'ROLLING_7D', referenceWeek: '2026-11-16' }),
    );
    fixture.nativeElement.remove();
  });

  it('si la fachada descarta el rango oficial, «Desde» y «Hasta» quedan vacíos', async () => {
    const { fixture, choose } = setup();
    await choose('Semanas oficiales');
    const bar = fixture.debugElement.children[0].componentInstance as unknown as {
      officialFrom(): string | null;
      officialTo(): string | null;
    };
    fixture.componentInstance.filters.set({
      periodKind: 'OFFICIAL',
      from: '2026-11-09',
      to: '2026-11-30',
    });
    fixture.detectChanges();
    expect([bar.officialFrom(), bar.officialTo()]).toEqual(['2026-11-09', '2026-11-23']);

    fixture.componentInstance.filters.set({ periodKind: 'OFFICIAL' });
    fixture.detectChanges();
    expect([bar.officialFrom(), bar.officialTo()]).toEqual([null, null]);
    fixture.nativeElement.remove();
  });

  it('sin violaciones de axe con «Últimos 7 días» y con «Semanas oficiales» (FR-163)', async () => {
    const { fixture, host, choose } = setup();
    expect(await axeViolations(host)).toEqual([]);

    await choose('Semanas oficiales');

    expect(await axeViolations(host)).toEqual([]);
    fixture.nativeElement.remove();
  }, 30_000);
});
