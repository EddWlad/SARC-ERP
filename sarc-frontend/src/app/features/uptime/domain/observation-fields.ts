import { ObservationDetailResponse } from '../../../core/api/generated';

/** Campos de la lectura a los que el servidor puede señalar una observación (FR-146). */
export type ObservedField =
  'availableMinutes' | 'occupiedMinutes' | 'faultMinutes' | 'offlineMinutes' | 'reportedPercent';

/** Minutos de una semana completa: «Semana completa fuera de línea» (FR-142). */
export const FULL_WEEK_MINUTES = 10080;

/** Observaciones que impiden validar: son las que se corrigen antes de seguir. */
export function blockingDetails(
  details: readonly ObservationDetailResponse[] | null | undefined,
): ObservationDetailResponse[] {
  return (details ?? []).filter((detail) => !detail.validatable);
}

/**
 * Mensaje bajo el campo mientras conserve el valor que el servidor observó. Al cambiarlo, el error
 * desaparece y se puede volver a guardar; lo digitado nunca se borra.
 */
export function fieldError(
  details: readonly ObservationDetailResponse[],
  field: ObservedField,
  value: string,
): string | undefined {
  const detail = details.find((item) => item.field === field);
  if (!detail) return undefined;
  return sameNumber(value, detail.entered) ? detail.message : undefined;
}

/** Lectura tal como se digitó. */
export interface TypedReading {
  readonly available: string;
  readonly occupied: string;
  readonly fault: string;
  readonly offline: string;
  readonly reportedPercent?: string;
  readonly statesReported?: boolean;
}

/**
 * Huella de la lectura observada. Los errores por campo solo valen mientras la lectura siga igual:
 * corregir cualquier campo (también uno no señalado, como el porcentaje) permite volver a guardar.
 */
export function readingKey(reading: TypedReading): string {
  return [
    reading.available,
    reading.occupied,
    reading.fault,
    reading.offline,
    reading.reportedPercent ?? '',
    reading.statesReported ?? true,
  ]
    .map((value) => String(value).trim())
    .join('|');
}

function sameNumber(value: string, entered: string | null | undefined): boolean {
  if (entered == null) return true;
  const typed = Number(value.trim().replace(',', '.'));
  return value.trim() !== '' && !Number.isNaN(typed) && typed === Number(entered);
}
