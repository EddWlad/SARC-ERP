import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { TicketlessDetailResponse } from '../../../core/api/generated';
import { TicketlessDetailFacade } from './ticketless-detail-facade';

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
    actionTaken: 'Liberación remota',
    resolutionConfirmation: 'El usuario confirmó',
    resolvedAt: '2026-11-30T14:25:00Z',
    evidence: [],
    history: [],
    version: 3,
    permissions: { canEdit: true, canOpenTicket: true },
    ...overrides,
  } as TicketlessDetailResponse;
}

describe('TicketlessDetailFacade', () => {
  let http: HttpTestingController;
  let facade: TicketlessDetailFacade;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), TicketlessDetailFacade],
    });
    http = TestBed.inject(HttpTestingController);
    facade = TestBed.inject(TicketlessDetailFacade);
  });

  afterEach(() => http.verify());

  async function open(): Promise<void> {
    const opening = facade.open('inc-1');
    http.expectOne(`${BASE}/inc-1`).flush(detail());
    await opening;
  }

  it('carga el detalle', async () => {
    await open();

    expect(facade.detail()?.stateLabel).toBe('Sin ticket · Resuelta');
    expect(facade.failed()).toBe(false);
    expect(facade.loading()).toBe(false);
  });

  it('una incidencia que no existe se dice y no deja detalle', async () => {
    const opening = facade.open('nada');
    http
      .expectOne(`${BASE}/nada`)
      .flush(
        { code: 'TICKETLESS_NOT_FOUND', detail: 'La incidencia no existe' },
        { status: 404, statusText: 'Not Found' },
      );
    await opening;

    expect(facade.failed()).toBe(true);
    expect(facade.notFound()).toBe(true);
    expect(facade.detail()).toBeUndefined();
  });

  it('corrige con la versión que leyó y reemplaza el detalle con la respuesta', async () => {
    await open();
    const saving = facade.correct('Hora mal digitada', { description: 'Nueva descripción' });

    const request = http.expectOne({ url: `${BASE}/inc-1/corrections`, method: 'POST' });
    expect(request.request.body).toEqual({
      version: 3,
      justification: 'Hora mal digitada',
      changes: { description: 'Nueva descripción' },
    });
    request.flush(detail({ description: 'Nueva descripción', version: 4 }));
    await saving;

    expect(facade.detail()?.description).toBe('Nueva descripción');
    expect(facade.detail()?.version).toBe(4);
  });

  it('anula con su motivo', async () => {
    await open();
    const saving = facade.annul('Registro duplicado');

    const request = http.expectOne({ url: `${BASE}/inc-1/annul`, method: 'POST' });
    expect(request.request.body).toEqual({ version: 3, reason: 'Registro duplicado' });
    request.flush(detail({ status: 'ANNULLED', stateLabel: 'Anulada', version: 4 }));
    await saving;

    expect(facade.detail()?.status).toBe('ANNULLED');
  });

  it('si otra persona guardó antes, ofrece recargar y conserva el detalle', async () => {
    await open();
    const saving = facade.correct('Texto', { description: 'x' });
    http
      .expectOne({ url: `${BASE}/inc-1/corrections`, method: 'POST' })
      .flush(
        { code: 'TICKETLESS_VERSION_CONFLICT', detail: 'Modificada por otra persona' },
        { status: 409, statusText: 'Conflict' },
      );

    await expect(saving).rejects.toBeDefined();
    expect(facade.conflict()).toBe(true);
    expect(facade.detail()?.version).toBe(3);

    const reloading = facade.reload();
    http.expectOne(`${BASE}/inc-1`).flush(detail({ version: 4 }));
    await reloading;
    expect(facade.conflict()).toBe(false);
  });

  it('agrega una evidencia con la descripción', async () => {
    await open();
    const saving = facade.addEvidence(
      new File(['x'], 'chat.png', { type: 'image/png' }),
      'Captura',
    );

    const request = http.expectOne({ url: `${BASE}/inc-1/evidence`, method: 'POST' });
    const body = request.request.body as FormData;
    expect(body.get('description')).toBe('Captura');
    expect((body.get('file') as File).name).toBe('chat.png');
    request.flush(detail());
    await saving;
  });

  it('abre el ticket con la version que leyo y devuelve su id', async () => {
    await open();
    const opening = facade.openTicket({ clientRequestId: 'req-1', t0Reason: undefined });

    const request = http.expectOne({ url: `${BASE}/inc-1/open-ticket`, method: 'POST' });
    expect(request.request.body).toEqual({ clientRequestId: 'req-1', version: 3 });
    request.flush({ summary: { id: 'ticket-9' } });

    await expect(opening).resolves.toBe('ticket-9');
  });

  it('si otra persona guardo antes al abrir el ticket, ofrece recargar', async () => {
    await open();
    const opening = facade.openTicket({ clientRequestId: 'req-1' });
    http
      .expectOne({ url: `${BASE}/inc-1/open-ticket`, method: 'POST' })
      .flush(
        { code: 'TICKETLESS_VERSION_CONFLICT', detail: 'Modificada por otra persona' },
        { status: 409, statusText: 'Conflict' },
      );

    await expect(opening).rejects.toBeDefined();
    expect(facade.conflict()).toBe(true);
  });
});
