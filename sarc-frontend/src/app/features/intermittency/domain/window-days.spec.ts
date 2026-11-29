import { windowDayRow, windowDaySlice } from '../testing/window-fixtures';
import {
  commentLines,
  endTimeText,
  pairAriaLabel,
  pairNumbers,
  sliceLimit,
  sliceStateText,
} from './window-days';

describe('window-days', () => {
  it('marca el limite de dia y el cierre pendiente con el mismo texto del Excel', () => {
    expect(sliceLimit(windowDaySlice())).toBe('');
    expect(sliceLimit(windowDaySlice({ continuesIntoNextDay: true }))).toBe(
      'Continúa al día siguiente',
    );
    expect(sliceLimit(windowDaySlice({ continuesFromPreviousDay: true }))).toBe(
      'Viene del día anterior',
    );
    expect(
      sliceLimit(
        windowDaySlice({
          continuesFromPreviousDay: true,
          pendingClose: true,
          minutes: 563,
          endTime: null,
        }),
      ),
    ).toBe('Viene del día anterior; Cierre pendiente (provisional 9:23)');
  });

  it('el estado va como texto salvo en una confirmada, y un cierre pendiente no tiene fin', () => {
    expect(sliceStateText(windowDaySlice())).toBe('');
    expect(sliceStateText(windowDaySlice({ state: 'REVIEW' }))).toBe('Por revisar');
    expect(endTimeText(windowDaySlice())).toBe('08:30');
    expect(endTimeText({ endTime: null })).toBe('—');
    expect(endTimeText(windowDaySlice({ endTime: '24:00' }))).toBe('24:00');
  });

  it('el comentario es unico o lleva el numero de su par', () => {
    expect(
      commentLines(windowDayRow({ comments: [{ pair: null, text: 'Intermitencia' }] })),
    ).toEqual(['Intermitencia']);
    expect(
      commentLines(
        windowDayRow({
          comments: [
            { pair: 1, text: 'Uno' },
            { pair: 2, text: 'Dos' },
          ],
        }),
      ),
    ).toEqual(['Par 1: Uno', 'Par 2: Dos']);
    expect(commentLines(windowDayRow())).toEqual([]);
  });

  it('da un nombre accesible completo a cada par y numera las columnas', () => {
    const row = windowDayRow();
    expect(pairAriaLabel(row, windowDaySlice({ state: 'TEST' }))).toBe(
      'Ver el detalle de la ventana 1 de Punto Prueba Uno del 2026-11-25, Prueba',
    );
    expect(pairNumbers(3)).toEqual([1, 2, 3]);
    expect(pairNumbers(0)).toEqual([]);
  });
});
