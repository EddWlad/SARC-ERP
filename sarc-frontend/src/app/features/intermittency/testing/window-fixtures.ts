import {
  WindowDayPageResponse,
  WindowDayRowResponse,
  WindowDaySliceResponse,
  WindowDetailResponse,
  WindowPageResponse,
  WindowResponse,
} from '../../../core/api/generated';

/** Datos de prueba de las ventanas guardadas: lo que el backend devolveria, con codigos ficticios. */
export function windowResponse(overrides: Partial<WindowResponse> = {}): WindowResponse {
  return {
    id: 'w1',
    version: 2,
    equipmentId: 'p1',
    pointLabel: 'Punto A (900001)',
    startAt: '2026-10-05T13:00:00Z',
    endAt: '2026-10-05T13:30:00Z',
    durationMinutes: 30,
    durationText: '0:30',
    state: 'CONFIRMED',
    reviewReasons: [],
    comment: 'Sin enlace',
    source: 'MANUAL',
    revision: 1,
    ...overrides,
  };
}

export function windowPage(
  content: WindowResponse[],
  overrides: Partial<WindowPageResponse> = {},
): WindowPageResponse {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1, ...overrides };
}

export function windowDetail(overrides: Partial<WindowDetailResponse> = {}): WindowDetailResponse {
  return {
    window: windowResponse(),
    revisions: [
      {
        revision: 2,
        change: 'CORRECTED',
        startAt: '2026-10-05T13:00:00Z',
        endAt: '2026-10-05T13:30:00Z',
        durationMinutes: 30,
        state: 'CONFIRMED',
        reviewReasons: [],
        comment: 'Sin enlace',
        justification: 'Se corrigió el fin según el reporte',
        actorId: 'u1',
        at: '2026-10-06T14:00:00Z',
      },
      {
        revision: 1,
        change: 'CREATED',
        startAt: '2026-10-05T13:00:00Z',
        endAt: '2026-10-05T13:20:00Z',
        durationMinutes: 20,
        state: 'CONFIRMED',
        reviewReasons: [],
        actorId: 'u1',
        at: '2026-10-05T23:00:00Z',
      },
    ],
    dailySlices: [
      {
        day: '2026-10-05',
        startTime: '08:00',
        endTime: '08:30',
        minutes: 30,
        provisional: false,
        continuesFromPreviousDay: false,
        continuesIntoNextDay: false,
        pendingClose: false,
      },
    ],
    ...overrides,
  };
}

/** Tramo de una ventana dentro de un dia; por defecto, una confirmada de 08:00 a 08:30. */
export function windowDaySlice(
  overrides: Partial<WindowDaySliceResponse> = {},
): WindowDaySliceResponse {
  return {
    pair: 1,
    windowId: 'w1',
    state: 'CONFIRMED',
    startTime: '08:00',
    endTime: '08:30',
    minutes: 30,
    provisional: false,
    continuesFromPreviousDay: false,
    continuesIntoNextDay: false,
    pendingClose: false,
    ...overrides,
  };
}

/** Fila de un punto ficticio en un dia, con los tramos dados. */
export function windowDayRow(overrides: Partial<WindowDayRowResponse> = {}): WindowDayRowResponse {
  const slices = overrides.slices ?? [windowDaySlice()];
  return {
    day: '2026-11-25',
    equipmentId: 'p1',
    code: '910001',
    name: 'Punto Prueba Uno',
    comments: [],
    confirmedMinutes: slices
      .filter((slice) => slice.state === 'CONFIRMED')
      .reduce((sum, slice) => sum + slice.minutes, 0),
    confirmedText: '0:30',
    slices,
    ...overrides,
  };
}

/** Fila con siete pares de 10 minutos, sin tope de cinco. */
export function sevenPairRow(): WindowDayRowResponse {
  const slices = Array.from({ length: 7 }, (_, index) =>
    windowDaySlice({
      pair: index + 1,
      windowId: `w${index + 1}`,
      startTime: `${String(6 + index).padStart(2, '0')}:00`,
      endTime: `${String(6 + index).padStart(2, '0')}:10`,
      minutes: 10,
    }),
  );
  return windowDayRow({ slices, confirmedText: '1:10', confirmedMinutes: 70 });
}

/** Pagina de grupos; `totalGroups` cuenta grupos, no ventanas. */
export function windowDayPage(
  rows: WindowDayRowResponse[],
  overrides: Partial<WindowDayPageResponse> = {},
): WindowDayPageResponse {
  return {
    rows,
    pairCount: Math.max(0, ...rows.map((row) => row.slices.length)),
    page: 0,
    size: 20,
    totalGroups: rows.length,
    totalPages: 1,
    cutOff: '2026-11-29T14:23:00Z',
    from: '2026-11-25',
    to: '2026-11-27',
    appliedStates: ['CONFIRMED'],
    timeZone: 'America/Guayaquil',
    ...overrides,
  };
}
