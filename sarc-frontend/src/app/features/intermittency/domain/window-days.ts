import { WindowDayRowResponse, WindowDaySliceResponse } from '../../../core/api/generated';
import { STATE_LABELS } from './intermittency-labels';
import { durationText } from './intermittency-time';

/** Texto del limite de dia o del cierre pendiente de un tramo; el mismo del Excel y del PDF (US4-4). */
export function sliceLimit(slice: {
  readonly continuesFromPreviousDay: boolean;
  readonly continuesIntoNextDay: boolean;
  readonly pendingClose: boolean;
  readonly minutes: number;
}): string {
  const marks: string[] = [];
  if (slice.continuesFromPreviousDay) marks.push('Viene del día anterior');
  if (slice.pendingClose)
    marks.push(`Cierre pendiente (provisional ${durationText(slice.minutes)})`);
  else if (slice.continuesIntoNextDay) marks.push('Continúa al día siguiente');
  return marks.join('; ');
}

/** Estado en texto cuando no es Confirmada; el estado nunca depende solo del color. */
export function sliceStateText(slice: WindowDaySliceResponse): string {
  return slice.state === 'CONFIRMED' ? '' : STATE_LABELS[slice.state];
}

/** Hora de fin del tramo; un cierre pendiente no tiene fin. */
export function endTimeText(slice: { readonly endTime?: string | null }): string {
  return slice.endTime ?? '—';
}

/** Comentario autorizado de la fila: uno comun, o «Par n: texto» por cada par que lo tiene (FR-023). */
export function commentLines(row: WindowDayRowResponse): string[] {
  return row.comments.map((comment) =>
    comment.pair === null || comment.pair === undefined
      ? comment.text
      : `Par ${comment.pair}: ${comment.text}`,
  );
}

/** Rotulo accesible de un par: numero, cargador, fecha y estado si no es Confirmada. */
export function pairAriaLabel(row: WindowDayRowResponse, slice: WindowDaySliceResponse): string {
  const state = sliceStateText(slice);
  return `Ver el detalle de la ventana ${slice.pair} de ${row.name} del ${row.day}${state ? ', ' + state : ''}`;
}

/** Numeros de par 1..n para generar las columnas. */
export function pairNumbers(count: number): number[] {
  return Array.from({ length: count }, (_, index) => index + 1);
}
