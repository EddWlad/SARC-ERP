import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { WindowDayRowResponse } from '../../../../core/api/generated';
import { sevenPairRow, windowDayRow, windowDaySlice } from '../../testing/window-fixtures';
import { WindowDayCards } from './window-day-cards';

@Component({
  imports: [WindowDayCards],
  template: `<sarc-window-day-cards [rows]="rows()" (open)="opened.push($event)" />`,
})
class Host {
  readonly rows = signal<WindowDayRowResponse[]>([]);
  readonly opened: string[] = [];
}

describe('WindowDayCards', () => {
  function render(rows: WindowDayRowResponse[]) {
    TestBed.resetTestingModule();
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.rows.set(rows);
    fixture.detectChanges();
    return { fixture, root: fixture.nativeElement as HTMLElement };
  }

  it('muestra una tarjeta por fecha y cargador con su total y todos sus pares', () => {
    const { root } = render([
      sevenPairRow(),
      windowDayRow({ equipmentId: 'p2', name: 'Punto Prueba Dos', code: null }),
    ]);

    const cards = root.querySelectorAll('.card');
    expect(cards).toHaveLength(2);
    expect(cards[0].querySelectorAll('ol.pairs > li')).toHaveLength(7);
    const first = (cards[0].textContent ?? '').replace(/\s+/g, ' ');
    expect(first).toContain('Punto Prueba Uno');
    expect(first).toContain('910001');
    expect(first).toContain('1:10');
    expect(first).toContain('70 min confirmados');
    expect(first).toContain('06:00 a 06:10');
    expect(cards[1].textContent ?? '').toContain('Sin código');
  });

  it('incluye el comentario autorizado con la misma regla de la tabla', () => {
    const { root } = render([
      windowDayRow({
        comments: [
          { pair: 1, text: 'Uno' },
          { pair: 2, text: 'Dos' },
        ],
      }),
    ]);

    const text = root.textContent ?? '';
    expect(text).toContain('Par 1: Uno');
    expect(text).toContain('Par 2: Dos');
  });

  it('rotula estado, límite de día y cierre pendiente como texto', () => {
    const { root } = render([
      windowDayRow({
        slices: [
          windowDaySlice({ continuesFromPreviousDay: true, endTime: '00:20', minutes: 20 }),
          windowDaySlice({
            pair: 2,
            windowId: 'w2',
            state: 'OPEN',
            endTime: null,
            minutes: 563,
            provisional: true,
            pendingClose: true,
          }),
        ],
      }),
    ]);
    const text = (root.textContent ?? '').replace(/\s+/g, ' ');

    expect(text).toContain('Viene del día anterior');
    expect(text).toContain('Abierta');
    expect(text).toContain('Cierre pendiente (provisional 9:23)');
    expect(text).toContain('08:00 a —');
  });

  it('cada par es un botón con nombre accesible que abre el detalle de su ventana', () => {
    const { fixture, root } = render([sevenPairRow()]);
    const buttons = Array.from(root.querySelectorAll<HTMLButtonElement>('button.pair'));

    expect(buttons).toHaveLength(7);
    expect(buttons[0].getAttribute('aria-label')).toBe(
      'Ver el detalle de la ventana 1 de Punto Prueba Uno del 2026-11-25',
    );
    buttons[4].click();
    expect(fixture.componentInstance.opened).toEqual(['w5']);
  });
});
