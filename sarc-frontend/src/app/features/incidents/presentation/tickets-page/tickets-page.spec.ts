import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { RegistryItem, RegistryPageResponse } from '../../../../core/api/generated';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { vi } from 'vitest';

import { SessionStore } from '../../../../core/auth/session-store';
import { MessageDialog } from '../message-dialog/message-dialog';
import { TicketCreateDialog } from '../ticket-create-dialog/ticket-create-dialog';
import { TicketsPage } from './tickets-page';

const URL = '/api/v1/incidents/registry';
const TICKETS_URL = '/api/v1/incidents/tickets';

function ticket(code: string, overrides: Partial<RegistryItem> = {}): RegistryItem {
  return {
    kind: 'TICKET',
    id: `id-${code}`,
    code,
    numberLabel: code,
    state: 'OPEN',
    stateLabel: 'Abierto',
    elementClass: 'EQUIPMENT',
    elementLabel: 'KIA Norte / Conector 2',
    network: 'KIA',
    incidentType: 'DISCONNECTION',
    incidentTypeLabel: 'Desconexión',
    priority: 'HIGH',
    responsibleName: 'Ana Analista',
    reportedAt: '2026-11-21T15:00:00Z',
    lastActivityAt: '2026-11-21T20:30:00Z',
    ...overrides,
  };
}

function withoutTicket(id: string, overrides: Partial<RegistryItem> = {}): RegistryItem {
  return {
    kind: 'TICKETLESS',
    id,
    code: null,
    numberLabel: 'Sin ticket',
    state: 'TICKETLESS_RESOLVED',
    stateLabel: 'Sin ticket · Resuelta',
    elementClass: 'EQUIPMENT',
    elementLabel: 'ESTACIÓN 1 / Conector 2',
    network: 'KIA',
    incidentType: 'CONNECTOR_STUCK',
    incidentTypeLabel: 'Conector retenido en el vehículo',
    reportedAt: '2026-11-30T14:12:00Z',
    lastActivityAt: '2026-11-30T14:30:00Z',
    ...overrides,
  };
}

function page(
  items: RegistryItem[],
  extra: Partial<RegistryPageResponse> = {},
): RegistryPageResponse {
  return { items, page: 0, size: 20, totalElements: items.length, totalPages: 1, ...extra };
}

describe('TicketsPage', () => {
  let http: HttpTestingController;

  function setup(roles: boolean): ComponentFixture<TicketsPage> {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: SessionStore, useValue: { hasAnyRole: () => roles } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TicketsPage);
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => http.verify());

  async function load(fixture: ComponentFixture<TicketsPage>, response: RegistryPageResponse) {
    http.expectOne((r) => r.url === URL).flush(response);
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const text = (fixture: ComponentFixture<TicketsPage>) =>
    (fixture.nativeElement as HTMLElement).textContent?.replace(/\s+/g, ' ') ?? '';

  it('lista los tickets con su codigo, elemento actual, tipo, estado y responsable', async () => {
    const fixture = setup(true);
    await load(
      fixture,
      page([
        ticket('TICKET-9001'),
        ticket('TICKET-9002', { state: 'CLOSED', stateLabel: 'Cerrado' }),
      ]),
    );
    const content = text(fixture);
    expect(content).toContain('TICKET-9001');
    expect(content).toContain('KIA Norte / Conector 2');
    expect(content).toContain('Desconexión');
    expect(content).toContain('Alta');
    expect(content).toContain('Ana Analista');
    expect(content).toContain('Abierto');
    expect(content).toContain('Cerrado');
  });

  it('un editor ve «Registrar incidencia» a la derecha del encabezado; un rol de consulta no', async () => {
    const editor = setup(true);
    await load(editor, page([]));
    expect(editor.nativeElement.querySelector('.header-actions button')?.textContent).toContain(
      'Registrar incidencia',
    );

    const reader = setup(false);
    await load(reader, page([]));
    expect(reader.nativeElement.querySelector('.header-actions')).toBeNull();
  });

  it('«Registrar incidencia» abre el registro en un diálogo y no cambia de pestaña', async () => {
    const fixture = setup(true);
    await load(fixture, page([]));
    const open = vi
      .spyOn(TestBed.inject(MatDialog), 'open')
      .mockReturnValue({ afterClosed: () => of(undefined) } as never);

    (
      (fixture.nativeElement as HTMLElement).querySelector('.header-actions button') as HTMLElement
    ).click();
    await fixture.whenStable();

    expect(open).toHaveBeenCalledWith(TicketCreateDialog, expect.anything());
  });

  it('sin resultados muestra el estado vacio', async () => {
    const fixture = setup(true);
    await load(fixture, page([]));
    expect(text(fixture)).toContain('No hay incidencias que coincidan con los filtros');
  });

  it('una sola lista distingue cada caso: «Sin ticket» como numero y el estado en texto', async () => {
    const fixture = setup(true);
    await load(
      fixture,
      page([
        ticket('TICKET-9001'),
        withoutTicket('inc-1'),
        withoutTicket('inc-2', {
          state: 'TICKETLESS_NO_ACTION',
          stateLabel: 'Sin ticket · Sin acción requerida',
        }),
      ]),
    );

    const content = text(fixture);
    expect(content).toContain('TICKET-9001');
    expect(content).toContain('Sin ticket · Resuelta');
    expect(content).toContain('Sin ticket · Sin acción requerida');
    const rows = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('tr[mat-row]'),
    ) as HTMLElement[];
    expect(rows[1].querySelector('td')?.textContent?.trim()).toBe('Sin ticket');
    // Una incidencia sin ticket no tiene prioridad ni responsable.
    expect(rows[1].textContent).toContain('—');
  });

  it('el enlace de cada fila va al detalle que le corresponde', async () => {
    const fixture = setup(true);
    await load(fixture, page([ticket('TICKET-9001'), withoutTicket('inc-1')]));

    const links = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('tr[mat-row] td:first-child a'),
    ) as HTMLAnchorElement[];
    expect(links[0].getAttribute('href')).toContain('tickets/id-TICKET-9001');
    expect(links[1].getAttribute('href')).toContain('sin-ticket/inc-1');
  });

  it('«Todas / Con ticket / Sin ticket» arranca en «Todas» y cambia el caso consultado', async () => {
    const fixture = setup(true);
    await load(fixture, page([]));
    const toggles = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('mat-button-toggle'),
    ) as HTMLElement[];
    expect(toggles.map((toggle) => toggle.textContent?.trim())).toEqual([
      'Todas',
      'Con ticket',
      'Sin ticket',
    ]);
    expect(toggles[0].classList).toContain('mat-button-toggle-checked');

    (toggles[2].querySelector('button') as HTMLButtonElement).click();
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('record')).toBe('TICKETLESS');
    request.flush(page([withoutTicket('inc-1')]));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(text(fixture)).toContain('Sin ticket · Resuelta');
  });

  it('prioridad y condicion avisan que son solo de tickets', async () => {
    const fixture = setup(true);
    await load(fixture, page([]));

    const hints = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('mat-hint'),
    ).map((hint) => hint.textContent?.trim());
    expect(hints.filter((hint) => hint === 'Solo tickets').length).toBe(2);
  });

  it('muestra el aviso del servidor cuando un filtro deja fuera las incidencias sin ticket', async () => {
    const fixture = setup(true);
    await load(
      fixture,
      page([], { notice: 'Las incidencias sin ticket no tienen prioridad ni responsable' }),
    );
    expect(text(fixture)).toContain(
      'Las incidencias sin ticket no tienen prioridad ni responsable',
    );
  });

  it('una incidencia sin ticket no tiene menu de acciones: el mensaje es del ticket', async () => {
    const fixture = setup(true);
    await load(fixture, page([withoutTicket('inc-1')]));

    expect(
      (fixture.nativeElement as HTMLElement).querySelector('button[aria-label^="Acciones de"]'),
    ).toBeNull();
  });

  it('un codigo anterior al numero inicial avisa que es de la secuencia anterior', async () => {
    const fixture = setup(true);
    await load(fixture, page([], { notice: 'TICKET_BEFORE_START' }));
    expect(text(fixture)).toContain(
      'Ese ticket pertenece a la secuencia externa anterior y no está registrado en SARC',
    );
  });

  it('si la carga falla muestra el error con «Reintentar»', async () => {
    const fixture = setup(true);
    http
      .expectOne((r) => r.url === URL)
      .flush({ code: 'X', detail: 'No se pudo cargar' }, { status: 500, statusText: 'Error' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain(
      'No se pudo cargar',
    );
    expect(text(fixture)).toContain('Reintentar');
  });

  it('muestra la hora de la ultima actualizacion', async () => {
    const fixture = setup(true);
    await load(fixture, page([ticket('TICKET-9001')]));
    expect(text(fixture)).toContain('Actualizado a las');
  });

  it('ordenar por una columna consulta con ese campo, y el elemento afectado no se ordena', async () => {
    const fixture = setup(true);
    await load(fixture, page([ticket('TICKET-9001')]));
    const headers = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('th'),
    ) as HTMLElement[];
    const sortable = headers.filter((header) => header.querySelector('button.sort'));
    const elementHeader = headers.find((header) => header.textContent?.trim() === 'Elemento');
    expect(elementHeader?.querySelector('button')).toBeNull();
    expect(sortable.length).toBe(8);

    (sortable[0].querySelector('button') as HTMLButtonElement).click();
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('sort')).toBe('CODE');
    expect(request.request.params.get('direction')).toBe('ASC');
    request.flush(page([ticket('TICKET-9001')]));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(sortable[0].getAttribute('aria-sort')).toBe('ascending');
  });

  describe('mensaje para WhatsApp', () => {
    it('cada fila tiene un menu con «Mensaje para WhatsApp», tambien para los roles de consulta', async () => {
      for (const editor of [true, false]) {
        const fixture = setup(editor);
        await load(fixture, page([ticket('TICKET-9001')]));
        const trigger = (fixture.nativeElement as HTMLElement).querySelector(
          'button[aria-label="Acciones de TICKET-9001"]',
        ) as HTMLButtonElement;
        expect(trigger).not.toBeNull();
        trigger.click();
        fixture.detectChanges();
        await fixture.whenStable();
        const items = Array.from(document.querySelectorAll('[role="menuitem"]')).map((i) =>
          i.textContent?.trim(),
        );
        expect(items).toEqual(['Mensaje para WhatsApp']);
      }
    });

    it('abrir el mensaje pide el texto del ticket sin opciones y no ofrece registrar el envio', async () => {
      const fixture = setup(true);
      await load(fixture, page([ticket('TICKET-9001')]));
      const dialog = TestBed.inject(MatDialog);
      const open = vi
        .spyOn(dialog, 'open')
        .mockReturnValue({ afterClosed: () => of(undefined) } as never);

      (fixture.nativeElement as HTMLElement)
        .querySelector<HTMLButtonElement>('button[aria-label="Acciones de TICKET-9001"]')
        ?.click();
      fixture.detectChanges();
      await fixture.whenStable();
      (document.querySelector('[role="menuitem"]') as HTMLButtonElement).click();
      await fixture.whenStable();

      expect(open).toHaveBeenCalledWith(MessageDialog, expect.anything());
      const data = open.mock.calls[0][1]?.data as {
        load: (o: { includeDetection: boolean; includeActions: boolean }) => Promise<unknown>;
        record?: unknown;
      };
      expect(data.record).toBeUndefined();
      const loading = data.load({ includeDetection: false, includeActions: false });
      const request = http.expectOne((r) => r.url === `${TICKETS_URL}/id-TICKET-9001/message`);
      expect(request.request.params.get('includeDetection')).toBe('false');
      expect(request.request.params.get('includeActions')).toBe('false');
      request.flush({ text: 'x', missingFields: [], ticketCode: 'TICKET-9001', state: 'OPEN' });
      await loading;
    });
  });
});
