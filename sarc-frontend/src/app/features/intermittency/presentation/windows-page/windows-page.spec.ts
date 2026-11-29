import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';

import { Role } from '../../../../core/auth/role';
import { SessionStore } from '../../../../core/auth/session-store';
import { WindowsFacade } from '../../application/windows-facade';
import {
  sevenPairRow,
  windowDayRow,
  windowDaySlice,
  windowDetail,
} from '../../testing/window-fixtures';
import { IntermittencyWindowsPage } from './windows-page';

const MIDNIGHT = windowDayRow({
  day: '2026-11-26',
  name: 'Punto Prueba Cuatro',
  code: '910004',
  comments: [{ pair: null, text: 'Intermitencia' }],
  confirmedMinutes: 20,
  confirmedText: '0:20',
  slices: [
    windowDaySlice({
      windowId: 'w4',
      startTime: '00:00',
      endTime: '00:20',
      minutes: 20,
      continuesFromPreviousDay: true,
    }),
    windowDaySlice({
      pair: 2,
      windowId: 'w5',
      state: 'OPEN',
      startTime: '09:00',
      endTime: null,
      minutes: 23,
      provisional: true,
      pendingClose: true,
    }),
  ],
});

describe('IntermittencyWindowsPage', () => {
  const facade = {
    point: signal(null),
    firstDay: signal(''),
    lastDay: signal(''),
    states: signal([]),
    pageIndex: signal(0),
    pageSize: signal(20),
    rows: signal([sevenPairRow(), MIDNIGHT]),
    pairCount: signal(7),
    total: signal(2),
    cutOff: signal('2026-11-29T14:23:00Z'),
    downloading: signal<string | undefined>(undefined),
    reportError: signal(''),
    loading: signal(false),
    error: signal(''),
    empty: signal(false),
    detailError: signal(''),
    load: vi.fn(),
    filter: vi.fn(),
    changePage: vi.fn(),
    openDetail: vi.fn(),
    downloadReport: vi.fn(),
  };
  const dialog = { open: vi.fn() };

  function render(roles: readonly Role[]) {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [IntermittencyWindowsPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: SessionStore,
          useValue: {
            hasAnyRole: (wanted: readonly Role[]) => wanted.some((role) => roles.includes(role)),
          },
        },
      ],
    });
    TestBed.overrideComponent(IntermittencyWindowsPage, {
      set: { providers: [{ provide: WindowsFacade, useValue: facade }] },
    });
    TestBed.overrideProvider(MatDialog, { useValue: dialog });
    const fixture = TestBed.createComponent(IntermittencyWindowsPage);
    fixture.detectChanges();
    return { fixture, root: fixture.nativeElement as HTMLElement };
  }

  beforeEach(() => {
    facade.load.mockReset().mockResolvedValue(undefined);
    facade.filter.mockReset().mockResolvedValue(undefined);
    facade.openDetail.mockReset();
    dialog.open.mockReset();
    facade.rows.set([sevenPairRow(), MIDNIGHT]);
    facade.pairCount.set(7);
    facade.downloadReport.mockReset().mockResolvedValue(undefined);
    facade.downloading.set(undefined);
    facade.reportError.set('');
    facade.empty.set(false);
    facade.error.set('');
    facade.detailError.set('');
  });

  it('carga al abrir y muestra una fila por fecha y cargador con todos sus pares', () => {
    const { root } = render(['ANALISTA']);

    expect(facade.load).toHaveBeenCalledOnce();
    const text = root.textContent ?? '';
    expect(text).toContain('Punto Prueba Uno');
    expect(text).toContain('Punto Prueba Cuatro');
    expect(root.querySelectorAll('tr.mat-mdc-row')).toHaveLength(2);
    for (let pair = 1; pair <= 7; pair++) {
      expect(text).toContain(`Inicio ${pair}`);
      expect(text).toContain(`Fin ${pair}`);
    }
    expect(text).toContain('1:10');
    expect(text).toContain('Intermitencia');
  });

  it('marca el limite de dia, el cierre pendiente y el estado como texto', () => {
    const { root } = render(['ANALISTA']);
    const text = (root.textContent ?? '').replace(/\s+/g, ' ');

    expect(text).toContain('Viene del día anterior');
    expect(text).toContain('Cierre pendiente (provisional 0:23)');
    expect(text).toContain('Abierta');
    expect(root.textContent).toContain('Corte:');
  });

  it('el editor puede filtrar por estado; el resto solo ve las confirmadas', () => {
    const editor = render(['ANALISTA']);
    expect(editor.root.querySelector('.filters mat-select')).not.toBeNull();
    expect(editor.root.textContent).not.toContain('Se muestran solo las ventanas confirmadas');

    const reader = render(['GERENTE']);
    expect(reader.root.querySelector('.filters mat-select')).toBeNull();
    expect(reader.root.textContent).toContain('Se muestran solo las ventanas confirmadas');
  });

  it('sin resultados muestra el estado vacio', () => {
    facade.empty.set(true);
    facade.rows.set([]);
    const { root } = render(['GERENTE']);

    expect(root.textContent).toContain('No hay ventanas con estos filtros');
  });

  it('un error de carga se avisa con un reintento', () => {
    facade.error.set('Servicio no disponible.');
    const { root } = render(['GERENTE']);

    expect(root.querySelector('[role="alert"]')?.textContent).toContain('Servicio no disponible.');
    const retry = Array.from(root.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Reintentar'),
    );
    retry!.click();
    expect(facade.load).toHaveBeenCalledTimes(2);
  });

  it('cambiar el primer dia filtra desde ese dia', () => {
    const { root } = render(['GERENTE']);
    const first = root.querySelector('input[type="date"]') as HTMLInputElement;

    first.value = '2026-10-01';
    first.dispatchEvent(new Event('change', { bubbles: true }));

    expect(facade.filter).toHaveBeenCalledWith({ firstDay: '2026-10-01' });
  });

  it('el detalle abre con el historial que devolvio el servidor', async () => {
    const detail = windowDetail();
    facade.openDetail.mockResolvedValue(detail);
    const { fixture, root } = render(['ANALISTA']);

    (root.querySelector('td button.time') as HTMLButtonElement).click();
    await fixture.whenStable();

    expect(facade.openDetail).toHaveBeenCalledWith('w1');
    expect(dialog.open).toHaveBeenCalledOnce();
    expect(dialog.open.mock.calls[0][1].data).toEqual({ detail });
  });

  it('si el detalle no se puede abrir no se abre el dialogo', async () => {
    facade.openDetail.mockResolvedValue(null);
    const { fixture, root } = render(['GERENTE']);

    (root.querySelector('td button.time') as HTMLButtonElement).click();
    await fixture.whenStable();

    expect(dialog.open).not.toHaveBeenCalled();
  });

  it('ofrece Informe PDF y Excel, que piden el informe completo de los filtros', () => {
    const { root } = render(['GERENTE']);
    const buttons = Array.from(root.querySelectorAll('.header-actions button'));

    expect(buttons.map((button) => button.textContent?.trim())).toEqual(['Informe PDF', 'Excel']);
    (buttons[0] as HTMLButtonElement).click();
    (buttons[1] as HTMLButtonElement).click();
    expect(facade.downloadReport.mock.calls).toEqual([['PDF'], ['XLSX']]);
  });

  it('sin filas deshabilita las acciones de informe', () => {
    facade.rows.set([]);
    facade.empty.set(true);
    const { root } = render(['ANALISTA']);

    const buttons = Array.from(
      root.querySelectorAll('.header-actions button'),
    ) as HTMLButtonElement[];
    expect(buttons.every((button) => button.disabled)).toBe(true);
  });

  it('muestra el motivo si el servidor rechaza el informe', () => {
    facade.reportError.set('El informe supera 50000 ventanas');
    const { root } = render(['ANALISTA']);

    expect(root.querySelector('[role="alert"]')?.textContent).toContain('supera 50000');
  });
});
