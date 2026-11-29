import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { WindowDayRowResponse } from '../../../../core/api/generated';
import { sevenPairRow, windowDayRow, windowDaySlice } from '../../testing/window-fixtures';
import { WindowDayTable } from './window-day-table';

@Component({
  imports: [WindowDayTable],
  template: `<sarc-window-day-table
    [rows]="rows()"
    [pairCount]="pairCount()"
    (open)="opened.push($event)"
  />`,
})
class Host {
  readonly rows = signal<WindowDayRowResponse[]>([]);
  readonly pairCount = signal(0);
  readonly opened: string[] = [];
}

describe('WindowDayTable', () => {
  function render(rows: WindowDayRowResponse[], pairCount: number) {
    TestBed.resetTestingModule();
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.rows.set(rows);
    fixture.componentInstance.pairCount.set(pairCount);
    fixture.detectChanges();
    return { fixture, root: fixture.nativeElement as HTMLElement };
  }

  it('fija Fecha, Código y Nombre y deja el comentario sin fijar', () => {
    const { root } = render([sevenPairRow()], 7);
    const header = Array.from(root.querySelectorAll('th'));

    const sticky = header
      .filter((cell) => cell.classList.contains('mat-mdc-table-sticky'))
      .map((cell) => cell.textContent?.trim());
    expect(sticky).toEqual(['Fecha', 'Código', 'Nombre']);
    expect(header.map((cell) => cell.textContent?.trim()).slice(0, 4)).toEqual([
      'Fecha',
      'Código',
      'Nombre',
      'Comentario',
    ]);
  });

  it('genera tantos pares de columnas como pairCount, sin tope de cinco', () => {
    const { root } = render([sevenPairRow()], 7);
    const text = Array.from(root.querySelectorAll('th')).map((cell) => cell.textContent?.trim());

    for (let pair = 1; pair <= 7; pair++) {
      expect(text).toContain(`Inicio ${pair}`);
      expect(text).toContain(`Fin ${pair}`);
    }
    expect(text).not.toContain('Inicio 8');
    expect(text.at(-1)).toBe('Total confirmado');
  });

  it('muestra el total en h:mm con sus minutos y el comentario común o por par', () => {
    const common = windowDayRow({ comments: [{ pair: null, text: 'Intermitencia' }] });
    const perPair = windowDayRow({
      equipmentId: 'p2',
      comments: [
        { pair: 1, text: 'Uno' },
        { pair: 2, text: 'Dos' },
      ],
    });
    const { root } = render([common, perPair], 1);
    const text = (root.textContent ?? '').replace(/\s+/g, ' ');

    expect(text).toContain('0:30');
    expect(text).toContain('30 min');
    expect(text).toContain('Intermitencia');
    expect(text).toContain('Par 1: Uno');
    expect(text).toContain('Par 2: Dos');
  });

  it('el estado, el límite de día y el cierre pendiente van como texto', () => {
    const row = windowDayRow({
      slices: [
        windowDaySlice({
          state: 'REVIEW',
          continuesFromPreviousDay: true,
          continuesIntoNextDay: true,
        }),
        windowDaySlice({
          pair: 2,
          state: 'OPEN',
          endTime: null,
          minutes: 563,
          provisional: true,
          pendingClose: true,
        }),
      ],
    });
    const { root } = render([row], 2);
    const text = (root.textContent ?? '').replace(/\s+/g, ' ');

    expect(text).toContain('Por revisar');
    expect(text).toContain('Abierta');
    expect(text).toContain('Viene del día anterior');
    expect(text).toContain('Continúa al día siguiente');
    expect(text).toContain('Cierre pendiente (provisional 9:23)');
    expect(text).toContain('—');
  });

  it('cada hora es un botón con nombre accesible completo que abre el detalle de su ventana', () => {
    const { fixture, root } = render([sevenPairRow()], 7);
    const buttons = Array.from(root.querySelectorAll<HTMLButtonElement>('button.time'));

    expect(buttons).toHaveLength(7);
    expect(buttons[2].getAttribute('aria-label')).toBe(
      'Ver el detalle de la ventana 3 de Punto Prueba Uno del 2026-11-25',
    );
    buttons[2].click();
    expect(fixture.componentInstance.opened).toEqual(['w3']);
  });

  it('el contenedor se puede desplazar con teclado y tiene nombre', () => {
    const { root } = render([sevenPairRow()], 7);
    const region = root.querySelector('[role="region"]');

    expect(region?.getAttribute('tabindex')).toBe('0');
    expect(region?.getAttribute('aria-label')).toContain('desplazamiento horizontal');
  });
});
