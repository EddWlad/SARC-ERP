import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { RegistryItem, RegistryPageResponse } from '../../../core/api/generated';
import { RegistryFacade } from './registry-facade';

const URL = '/api/v1/incidents/registry';

function item(id: string, overrides: Partial<RegistryItem> = {}): RegistryItem {
  return {
    kind: 'TICKET',
    id,
    code: id,
    numberLabel: id,
    state: 'OPEN',
    stateLabel: 'Abierto',
    elementLabel: 'Equipo',
    elementClass: 'EQUIPMENT',
    incidentType: 'DISCONNECTION',
    incidentTypeLabel: 'Desconexión',
    reportedAt: '2026-11-21T15:00:00Z',
    lastActivityAt: '2026-11-21T15:00:00Z',
    priority: 'HIGH',
    responsibleName: 'Ana',
    ...overrides,
  };
}

function page(ids: string[], extra: Partial<RegistryPageResponse> = {}): RegistryPageResponse {
  return {
    items: ids.map((id) => item(id)),
    page: 0,
    size: 20,
    totalElements: ids.length,
    totalPages: 1,
    ...extra,
  };
}

describe('RegistryFacade', () => {
  let http: HttpTestingController;
  let facade: RegistryFacade;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), RegistryFacade],
    });
    http = TestBed.inject(HttpTestingController);
    facade = TestBed.inject(RegistryFacade);
  });

  afterEach(() => http.verify());

  async function reply(response: RegistryPageResponse): Promise<void> {
    http.expectOne((r) => r.url === URL).flush(response);
    await Promise.resolve();
    await new Promise((resolve) => setTimeout(resolve));
  }

  it('el filtro inicial es «Todas», con la hora del aviso descendente y sin filtros vacios', async () => {
    void facade.load();
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('record')).toBe('ALL');
    expect(request.request.params.get('sort')).toBe('REPORTED_AT');
    expect(request.request.params.get('direction')).toBe('DESC');
    expect(request.request.params.get('page')).toBe('0');
    expect(request.request.params.get('size')).toBe('20');
    expect(request.request.params.has('state')).toBe(false);
    expect(request.request.params.has('search')).toBe(false);
    request.flush(page(['A', 'B'], { totalElements: 42 }));
    await new Promise((resolve) => setTimeout(resolve));

    expect(facade.items().length).toBe(2);
    expect(facade.total()).toBe(42);
    expect(facade.hasFilters()).toBe(false);
  });

  it('cambiar a «Con ticket» o «Sin ticket» vuelve a la primera pagina y consulta', async () => {
    facade.goToPage(3);
    await reply(page([]));

    facade.showRecord('TICKETLESS');
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('record')).toBe('TICKETLESS');
    expect(request.request.params.get('page')).toBe('0');
    request.flush(page([]));
    await new Promise((resolve) => setTimeout(resolve));

    facade.showRecord('TICKETLESS');
    http.expectNone((r) => r.url === URL);
  });

  it('un filtro vuelve a la primera pagina y se envia; el filtro de vista no cuenta como filtro', async () => {
    facade.showRecord('TICKET');
    await reply(page([]));
    expect(facade.hasFilters()).toBe(false);

    facade.filter('priority', 'CRITICAL');
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('priority')).toBe('CRITICAL');
    expect(request.request.params.get('record')).toBe('TICKET');
    request.flush(page([]));
    await new Promise((resolve) => setTimeout(resolve));
    expect(facade.hasFilters()).toBe(true);
  });

  it('ordenar por el mismo campo invierte la direccion; otro campo empieza ascendente y las fechas descendente', async () => {
    facade.sortBy('CODE');
    let request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('sort')).toBe('CODE');
    expect(request.request.params.get('direction')).toBe('ASC');
    request.flush(page([]));
    await new Promise((resolve) => setTimeout(resolve));

    facade.sortBy('CODE');
    request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('direction')).toBe('DESC');
    request.flush(page([]));
    await new Promise((resolve) => setTimeout(resolve));

    facade.sortBy('LAST_ACTIVITY');
    request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('direction')).toBe('DESC');
    request.flush(page([]));
  });

  it('la paginacion consulta la pagina pedida', async () => {
    facade.goToPage(2);
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.get('page')).toBe('2');
    request.flush(page([]));
  });

  it('muestra el aviso del servidor: solo tickets o codigo anterior al numero inicial', async () => {
    void facade.load();
    await reply(
      page([], { notice: 'Las incidencias sin ticket no tienen prioridad ni responsable' }),
    );
    expect(facade.notice()).toBe('Las incidencias sin ticket no tienen prioridad ni responsable');

    void facade.load();
    await reply(page([]));
    expect(facade.notice()).toBeNull();
  });

  it('si la primera carga falla no hay nada que mostrar', async () => {
    void facade.load();
    http
      .expectOne((r) => r.url === URL)
      .flush({ code: 'X', detail: 'No se pudo cargar' }, { status: 500, statusText: 'Error' });
    await new Promise((resolve) => setTimeout(resolve));

    expect(facade.failed()).toBe(true);
    expect(facade.errorMessage()).toBe('No se pudo cargar');
  });

  it('si una actualizacion falla conserva lo mostrado y lo avisa', async () => {
    void facade.load();
    await reply(page(['A']));

    void facade.load();
    http
      .expectOne((r) => r.url === URL)
      .flush({ code: 'X', detail: 'Sin conexión' }, { status: 500, statusText: 'Error' });
    await new Promise((resolve) => setTimeout(resolve));

    expect(facade.failed()).toBe(false);
    expect(facade.refreshFailed()).toBe(true);
    expect(facade.items().length).toBe(1);
  });

  it('limpiar los filtros consulta de nuevo sin ellos y conserva la vista elegida', async () => {
    facade.showRecord('TICKETLESS');
    await reply(page([]));
    facade.searchFor('chat');
    await reply(page([]));
    facade.filter('network', 'KIA');
    await reply(page([]));

    facade.clearFilters();
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.has('search')).toBe(false);
    expect(request.request.params.has('network')).toBe(false);
    expect(request.request.params.get('record')).toBe('TICKETLESS');
    request.flush(page([]));
    await new Promise((resolve) => setTimeout(resolve));
    expect(facade.hasFilters()).toBe(false);
  });

  it('una respuesta tardia de una consulta anterior no pisa la actual', async () => {
    facade.showRecord('TICKET');
    const first = http.expectOne((r) => r.url === URL);
    facade.showRecord('TICKETLESS');
    const second = http.expectOne((r) => r.url === URL);

    second.flush(page(['NUEVA']));
    await new Promise((resolve) => setTimeout(resolve));
    first.flush(page(['VIEJA']));
    await new Promise((resolve) => setTimeout(resolve));

    expect(facade.items().map((i) => i.id)).toEqual(['NUEVA']);
  });

  it('al cambiar de vista quita los filtros que esa vista no ofrece', async () => {
    facade.filter('state', 'OPEN');
    await reply(page([]));
    facade.filter('priority', 'HIGH');
    await reply(page([]));

    facade.showRecord('TICKETLESS');
    const request = http.expectOne((r) => r.url === URL);
    expect(request.request.params.has('state')).toBe(false);
    expect(request.request.params.has('priority')).toBe(false);
    request.flush(page([]));
    await new Promise((resolve) => setTimeout(resolve));

    facade.filter('state', 'TICKETLESS_RESOLVED');
    await reply(page([]));
    facade.showRecord('ALL');
    expect(http.expectOne((r) => r.url === URL).request.params.get('state')).toBe(
      'TICKETLESS_RESOLVED',
    );
  });
});
