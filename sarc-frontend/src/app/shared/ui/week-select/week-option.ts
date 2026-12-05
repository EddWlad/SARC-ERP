/** Una semana lunes-domingo del selector compacto (FR-151). */
export interface WeekOption {
  /** Lunes, ISO yyyy-MM-dd. */
  readonly weekStart: string;
  /** Domingo, ISO yyyy-MM-dd. */
  readonly weekEnd: string;
  /** Rango legible, «23 nov – 29 nov 2026». */
  readonly label: string;
  /** Falso: la semana no tiene lecturas. Ausente cuando no se sabe (semana elegida en el calendario). */
  readonly hasReadings?: boolean;
  readonly officialStatus?: 'OFFICIAL' | 'IN_REVIEW' | 'PARTIAL' | 'NONE';
}

const MONTHS = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];

/** La semana de ese lunes, armada igual que la lista del servidor. */
export function weekOptionOf(monday: Date): WeekOption {
  const start = new Date(monday.getFullYear(), monday.getMonth(), monday.getDate());
  const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + 6);
  return { weekStart: isoDay(start), weekEnd: isoDay(end), label: weekLabel(start, end) };
}

/** «23 nov – 29 nov 2026»; si la semana cruza de año, cada extremo lleva el suyo. */
export function weekLabel(start: Date, end: Date): string {
  const first = `${start.getDate()} ${MONTHS[start.getMonth()]}`;
  const last = `${end.getDate()} ${MONTHS[end.getMonth()]} ${end.getFullYear()}`;
  return start.getFullYear() === end.getFullYear()
    ? `${first} – ${last}`
    : `${first} ${start.getFullYear()} – ${last}`;
}

export function isoDay(day: Date): string {
  const month = String(day.getMonth() + 1).padStart(2, '0');
  const date = String(day.getDate()).padStart(2, '0');
  return `${day.getFullYear()}-${month}-${date}`;
}

/** Un lunes cuya semana ya terminó: el lunes siguiente es hoy o pasó. */
export function isClosedMonday(day: Date, today: Date): boolean {
  const nextMonday = new Date(day.getFullYear(), day.getMonth(), day.getDate() + 7);
  const startOfToday = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  return day.getDay() === 1 && nextMonday.getTime() <= startOfToday.getTime();
}

/** La semana del lunes ISO dado, para rotular un período ya elegido. */
export function weekOfDay(isoMonday: string): WeekOption {
  const [year, month, day] = isoMonday.split('-').map(Number);
  return weekOptionOf(new Date(year, month - 1, day));
}
