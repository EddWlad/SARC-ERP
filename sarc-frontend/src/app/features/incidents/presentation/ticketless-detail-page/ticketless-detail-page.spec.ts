import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import type { MockInstance } from 'vitest';

import { OpenTicketDialog } from '../open-ticket-dialog/open-ticket-dialog';
import { TicketlessDetailResponse } from '../../../../core/api/generated';
import { Notifier } from '../../../../core/notifications/notifier';
import { TicketlessDetailPage } from './ticketless-detail-page';
import { axeViolations } from '../../../../shared/testing/axe';

const BASE = '/api/v1/incidents/ticketless';

function detail(overrides: Partial<TicketlessDetailResponse> = {}): TicketlessDetailResponse {
  return {
    id: 'inc-1',
    status: 'RECORDED',
    outcome: 'RESOLVED',
    stateLabel: 'Sin ticket · Resuelta',
    element: {
      elementClass: 'EQUIPMENT',
      label: 'EST-SINT-01 / Conector 2',
      network: 'KIA',
      connectors: [2],
    },
    incidentType: 'CONNECTOR_STUCK',
    incidentTypeLabel: 'Conector atascado',
    reportOrigin: 'CHATBOT',
    description: 'Conector no se liberaba',
    reportedAt: '2026-11-30T14:12:00Z',
    actionTaken: 'Liberación remota siguiendo al proveedor',
    resolutionConfirmation: 'El usuario confirmó por chat',
    resolvedAt: '2026-11-30T14:25:00Z',
    evidence: [
      {
        id: 'e1',
        format: 'PNG',
        originalName: 'chat.png',
        uploadedAt: '2026-11-30T14:30:00Z',
        uploadedBy: 'Analista Uno',
      },
    ],
    history: [
      { type: 'REGISTERED', recordedAt: '2026-11-30T14:26:00Z', recordedBy: 'Analista Uno' },
      {
        type: 'DATA_CORRECTED',
        recordedAt: '2026-11-30T14:40:00Z',
        recordedBy: 'Analista Uno',
        justification: 'Hora mal digitada',
        details: { description: { from: 'Antes', to: 'Después' } },
      },
    ],
    version: 3,
    permissions: { canEdit: true, canOpenTicket: true },
    ...overrides,
  } as TicketlessDetailResponse;
}

describe('TicketlessDetailPage', () => {
  let fixture: ComponentFixture<TicketlessDetailPage>;
  let http: HttpTestingController;
  let navigate: MockInstance<Router['navigate']>;
  const open = vi.fn().mockReturnValue({ afterClosed: () => of(false) });
  const root = () => fixture.nativeElement as HTMLElement;

  async function show(response: TicketlessDetailResponse = detail()): Promise<void> {
    // La pantalla navega al ticket al abrirlo o si la incidencia ya esta convertida: la prueba solo lo observa.
    navigate = vi.spyOn(Router.prototype, 'navigate').mockResolvedValue(true);
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: MatDialog, useValue: { open } },
        { provide: Notifier, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TicketlessDetailPage);
    fixture.componentRef.setInput('id', 'inc-1');
    fixture.detectChanges();
    http.expectOne(`${BASE}/inc-1`).flush(response);
    await fixture.whenStable();
    fixture.detectChanges();
  }

  afterEach(() => {
    http.verify();
    navigate.mockRestore();
    open.mockClear();
  });

  it('muestra el estado visible, el elemento, el resultado, las evidencias y la historia', async () => {
    await show();

    const text = root().textContent ?? '';
    expect(text).toContain('Sin ticket · Resuelta');
    expect(text).toContain('EST-SINT-01 / Conector 2');
    expect(text).toContain('Liberación remota siguiendo al proveedor');
    expect(text).toContain('El usuario confirmó por chat');
    expect(text).toContain('chat.png');
    expect(text).toContain('Registrada');
    expect(text).toContain('Hora mal digitada');
    expect(text).toContain('Descripción: Antes → Después');
  });

  it('el enlace de vuelta al Registro mide al menos 24 px de alto (FR-165)', async () => {
    await show();
    const back = root().querySelector<HTMLElement>('a.back');
    expect(back?.textContent?.trim()).toBe('Registro');
    expect(getComputedStyle(back!).minHeight).toBe('24px');
  });

  it('quien puede editar ve Corregir, Anular y Agregar evidencia', async () => {
    await show();

    const buttons = Array.from(root().querySelectorAll('.header-actions button')).map((button) =>
      button.textContent?.trim(),
    );
    expect(buttons).toEqual(['Abrir ticket', 'Agregar evidencia', 'Corregir', 'Anular']);
    expect(root().querySelector('input[type="file"]')).not.toBeNull();
  });

  it('quien solo consulta no ve acciones', async () => {
    await show(detail({ permissions: { canEdit: false, canOpenTicket: false } }));

    expect(root().querySelector('.header-actions')).toBeNull();
    expect(root().querySelector('input[type="file"]')).toBeNull();
    expect(root().textContent).not.toContain('datos personales de terceros');
  });

  it('«Sin acción requerida» muestra el motivo y no la acción ni la hora de solución', async () => {
    await show(
      detail({
        outcome: 'NO_ACTION_REQUIRED',
        stateLabel: 'Sin ticket · Sin acción requerida',
        actionTaken: null,
        resolutionConfirmation: null,
        resolvedAt: null,
        noActionReason: 'Consulta sin falla del equipo',
      }),
    );

    const text = root().textContent ?? '';
    expect(text).toContain('Sin ticket · Sin acción requerida');
    expect(text).toContain('Consulta sin falla del equipo');
    expect(text).not.toContain('Hora de la solución');
  });

  it('una incidencia anulada muestra su motivo y no ofrece acciones', async () => {
    await show(
      detail({
        status: 'ANNULLED',
        stateLabel: 'Anulada',
        annulment: {
          annulledAt: '2026-11-30T15:00:00Z',
          annulledBy: 'Analista Uno',
          reason: 'Registro duplicado',
        },
        permissions: { canEdit: false, canOpenTicket: false },
      }),
    );

    expect(root().textContent).toContain('Anulada');
    expect(root().textContent).toContain('Registro duplicado');
    expect(root().querySelector('.header-actions')).toBeNull();
  });

  it('una incidencia convertida enlaza al ticket y redirige a el', async () => {
    await show(
      detail({
        status: 'CONVERTED',
        stateLabel: 'Convertida en ticket',
        convertedTicket: {
          id: 't-9',
          code: 'TICKET-9001',
          openedAt: '2026-11-30T16:00:00Z',
          openedBy: 'Analista Uno',
        },
        permissions: { canEdit: false, canOpenTicket: false },
      }),
    );

    const link = root().querySelector('a[href*="TICKET"], dd a') as HTMLAnchorElement;
    expect(link.textContent).toContain('TICKET-9001');
    expect(navigate).toHaveBeenCalledWith(['/incidencias/tickets', 't-9'], { replaceUrl: true });
  });

  it('«Abrir ticket» abre el diálogo con el resumen y, al abrir, va al ticket nuevo', async () => {
    await show();
    open.mockReturnValueOnce({ afterClosed: () => of('t-77') });

    (Array.from(root().querySelectorAll('.header-actions button')) as HTMLElement[])
      .find((button) => button.textContent?.trim() === 'Abrir ticket')
      ?.click();
    await fixture.whenStable();

    expect(open).toHaveBeenCalledWith(OpenTicketDialog, expect.anything());
    const data = open.mock.calls[0][1].data as {
      summary: { elementLabel: string; stateLabel: string };
    };
    expect(data.summary.elementLabel).toBe('EST-SINT-01 / Conector 2');
    expect(data.summary.stateLabel).toBe('Sin ticket · Resuelta');
    expect(navigate).toHaveBeenCalledWith(['/incidencias/tickets', 't-77']);
  });

  it('si se cierra el diálogo sin abrir no cambia de pantalla', async () => {
    await show();

    (Array.from(root().querySelectorAll('.header-actions button')) as HTMLElement[])
      .find((button) => button.textContent?.trim() === 'Abrir ticket')
      ?.click();
    await fixture.whenStable();

    expect(navigate).not.toHaveBeenCalled();
  });

  it('Corregir y Anular abren sus diálogos', async () => {
    await show();
    const buttons = Array.from(root().querySelectorAll('.header-actions button')) as HTMLElement[];

    buttons.find((button) => button.textContent?.trim() === 'Corregir')?.click();
    buttons.find((button) => button.textContent?.trim() === 'Anular')?.click();

    expect(open).toHaveBeenCalledTimes(2);
  });

  it('sin violaciones de axe en el detalle (FR-163)', async () => {
    await show();

    expect(await axeViolations(root())).toEqual([]);
  }, 30_000);
});
