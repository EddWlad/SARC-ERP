import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';

import { isClosedMonday, weekLabel, weekOptionOf, WeekOption } from './week-option';
import { WeekSelect } from './week-select';
import { axeViolations } from '../../../shared/testing/axe';

const WEEKS: WeekOption[] = [
  {
    weekStart: '2026-11-23',
    weekEnd: '2026-11-29',
    label: '23 nov – 29 nov 2026',
    hasReadings: true,
    officialStatus: 'OFFICIAL',
  },
  {
    weekStart: '2026-11-16',
    weekEnd: '2026-11-22',
    label: '16 nov – 22 nov 2026',
    hasReadings: false,
    officialStatus: 'NONE',
  },
  {
    weekStart: '2026-11-09',
    weekEnd: '2026-11-15',
    label: '9 nov – 15 nov 2026',
    hasReadings: true,
    officialStatus: 'IN_REVIEW',
  },
];

function create(
  weeks: readonly WeekOption[],
  inputs: Record<string, unknown> = {},
): ComponentFixture<WeekSelect> {
  TestBed.configureTestingModule({ imports: [WeekSelect] });
  const fixture = TestBed.createComponent(WeekSelect);
  fixture.componentRef.setInput('weeks', weeks);
  for (const [name, value] of Object.entries(inputs)) {
    fixture.componentRef.setInput(name, value);
  }
  fixture.detectChanges();
  return fixture;
}

function open(fixture: ComponentFixture<WeekSelect>): void {
  (fixture.nativeElement.querySelector('mat-select') as HTMLElement).click();
  fixture.detectChanges();
}

/** Texto de cada opción: el rango y, si lo hay, su nota, cada uno en su línea. */
function optionTexts(): string[] {
  return Array.from(document.querySelectorAll('mat-option')).map((option) => {
    const lines = Array.from(option.querySelectorAll('span.range, span.note'));
    const text =
      lines.length > 0
        ? lines.map((line) => line.textContent?.trim()).join(' ')
        : option.textContent;
    return (text ?? '').replace(/\s+/g, ' ').trim();
  });
}

describe('week-select', () => {
  it('muestra cada semana como rango legible y dice en texto si no tiene lecturas o está en revisión', () => {
    const fixture = create(WEEKS, { label: 'Semana de referencia' });
    open(fixture);

    expect(optionTexts()).toEqual([
      '23 nov – 29 nov 2026',
      '16 nov – 22 nov 2026 Sin lecturas',
      '9 nov – 15 nov 2026 En revisión',
    ]);
  });

  it('la etiqueta está asociada al campo', () => {
    const fixture = create(WEEKS, { label: 'Semana de referencia' });

    expect(fixture.nativeElement.querySelector('mat-label').textContent).toContain(
      'Semana de referencia',
    );
    expect(fixture.nativeElement.querySelector('mat-select')).not.toBeNull();
  });

  it('elegir una semana cambia el valor', () => {
    const fixture = create(WEEKS);
    open(fixture);

    (document.querySelectorAll('mat-option')[2] as HTMLElement).click();
    fixture.detectChanges();

    expect(fixture.componentInstance.value()).toBe('2026-11-09');
  });

  it('sin semanas se deshabilita y explica por qué', () => {
    const fixture = create([]);

    const select = fixture.nativeElement.querySelector('mat-select') as HTMLElement;
    expect(select.getAttribute('aria-disabled')).toBe('true');
    expect(fixture.nativeElement.textContent).toContain(
      'No hay semanas con datos para estos filtros',
    );
  });

  it('mientras carga se deshabilita y anuncia «Cargando semanas»', () => {
    const fixture = create(WEEKS, { loading: true });

    const select = fixture.nativeElement.querySelector('mat-select') as HTMLElement;
    expect(select.getAttribute('aria-disabled')).toBe('true');
    expect(select.getAttribute('aria-busy')).toBe('true');
    expect(fixture.nativeElement.textContent).toContain('Cargando semanas');
  });

  it('«Otra semana…» solo aparece cuando se permite', () => {
    const without = create(WEEKS);
    open(without);
    expect(optionTexts().some((text) => text.includes('Otra semana'))).toBe(false);
    TestBed.resetTestingModule();

    const withOther = create(WEEKS, { allowOther: true });
    open(withOther);
    expect(optionTexts().at(-1)).toBe('Otra semana…');
  });

  it('con «Otra semana…» una lista vacía sigue permitiendo elegir una semana', () => {
    const fixture = create([], { allowOther: true });

    const select = fixture.nativeElement.querySelector('mat-select') as HTMLElement;
    expect(select.getAttribute('aria-disabled')).not.toBe('true');
  });

  it('una semana elegida en el calendario se agrega a la lista y queda seleccionada', () => {
    const fixture = create(WEEKS, { allowOther: true });

    // 2026-09-07 es lunes y su semana ya terminó.
    (fixture.componentInstance as unknown as { onPicked(day: Date): void }).onPicked(
      new Date(2026, 8, 7),
    );
    fixture.detectChanges();
    open(fixture);

    expect(fixture.componentInstance.value()).toBe('2026-09-07');
    expect(optionTexts()).toContain('7 sep – 13 sep 2026');
  });
});

describe('week-option', () => {
  it('arma el rango legible de una semana y cruza el año', () => {
    expect(weekLabel(new Date(2026, 10, 23), new Date(2026, 10, 29))).toBe('23 nov – 29 nov 2026');
    expect(weekLabel(new Date(2026, 11, 28), new Date(2027, 0, 3))).toBe(
      '28 dic 2026 – 3 ene 2027',
    );
    expect(weekOptionOf(new Date(2026, 10, 23))).toEqual({
      weekStart: '2026-11-23',
      weekEnd: '2026-11-29',
      label: '23 nov – 29 nov 2026',
    });
  });

  it('el calendario solo habilita lunes de semanas cerradas', () => {
    const monday = new Date(2026, 10, 30, 10);

    expect(isClosedMonday(new Date(2026, 10, 23), monday)).toBe(true);
    // El lunes de hoy abre una semana en curso.
    expect(isClosedMonday(new Date(2026, 10, 30), monday)).toBe(false);
    // Un martes nunca.
    expect(isClosedMonday(new Date(2026, 10, 24), monday)).toBe(false);
    // Un domingo la semana anterior todavía no terminó.
    expect(isClosedMonday(new Date(2026, 10, 23), new Date(2026, 10, 29, 20))).toBe(false);
  });

  it('sin violaciones de axe, cerrado y deshabilitado sin semanas (FR-163)', async () => {
    expect(await axeViolations(create(WEEKS).nativeElement)).toEqual([]);
    TestBed.resetTestingModule();
    expect(await axeViolations(create([]).nativeElement)).toEqual([]);
  }, 30_000);
});
