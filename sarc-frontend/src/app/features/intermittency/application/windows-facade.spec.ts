import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';

import { KiaPointResponse } from '../../../core/api/generated';
import { FileSaver } from '../../../core/files/file-saver';
import {
  sevenPairRow,
  windowDayPage,
  windowDayRow,
  windowDetail,
} from '../testing/window-fixtures';
import { WindowsFacade } from './windows-facade';

const URL = '/api/v1/intermittency/windows';
const DAILY = `${URL}/daily`;

const POINT: KiaPointResponse = {
  id: 'p1',
  name: 'Punto A',
  assignedCode: '900001',
  adminStatus: 'ACTIVE',
};

describe('WindowsFacade', () => {
  let facade: WindowsFacade;
  let http: HttpTestingController;
  const fileSaver = { download: vi.fn() };

  const list = () => http.expectOne((request) => request.url === DAILY);

  beforeEach(() => {
    fileSaver.download.mockReset().mockResolvedValue(undefined);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: FileSaver, useValue: fileSaver },
        WindowsFacade,
      ],
    });
    facade = TestBed.inject(WindowsFacade);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('carga la primera pagina de grupos sin filtros', async () => {
    const loading = facade.load();
    const request = list();
    expect(request.request.params.get('page')).toBe('0');
    expect(request.request.params.get('size')).toBe('20');
    expect(request.request.params.has('equipmentIds')).toBe(false);
    request.flush(windowDayPage([sevenPairRow()], { totalGroups: 41 }));
    await loading;

    expect(facade.rows()).toHaveLength(1);
    expect(facade.pairCount()).toBe(7);
    expect(facade.total()).toBe(41);
    expect(facade.cutOff()).toBe('2026-11-29T14:23:00Z');
    expect(facade.empty()).toBe(false);
  });

  it('el ultimo dia elegido se incluye: la API recibe el dia siguiente como fin exclusivo', async () => {
    const filtering = facade.filter({
      point: POINT,
      firstDay: '2026-10-01',
      lastDay: '2026-10-15',
      states: ['REVIEW', 'TEST'],
    });
    const request = list();
    expect(request.request.params.get('equipmentIds')).toBe('p1');
    expect(request.request.params.get('from')).toBe('2026-10-01');
    expect(request.request.params.get('to')).toBe('2026-10-16');
    expect(request.request.params.getAll('states')).toEqual(['REVIEW', 'TEST']);
    request.flush(windowDayPage([]));
    await filtering;

    expect(facade.empty()).toBe(true);
  });

  it('conserva los filtros al cambiar de pagina y vuelve a la primera al cambiar un filtro', async () => {
    const filtering = facade.filter({ firstDay: '2026-10-01' });
    list().flush(windowDayPage([]));
    await filtering;

    const paging = facade.changePage(3, 50);
    const paged = list();
    expect(paged.request.params.get('page')).toBe('3');
    expect(paged.request.params.get('size')).toBe('50');
    expect(paged.request.params.get('from')).toBe('2026-10-01');
    paged.flush(windowDayPage([]));
    await paging;
    expect(facade.pageIndex()).toBe(3);

    const again = facade.filter({ lastDay: '2026-10-20' });
    const request = list();
    expect(request.request.params.get('page')).toBe('0');
    expect(request.request.params.get('size')).toBe('50');
    request.flush(windowDayPage([]));
    await again;
  });

  it('una respuesta tardia de un filtro anterior no pisa la actual', async () => {
    const first = facade.load();
    const stale = list();
    const second = facade.filter({ firstDay: '2026-10-10' });
    const current = list();

    current.flush(windowDayPage([windowDayRow({ name: 'nueva' })]));
    await second;
    stale.flush(windowDayPage([windowDayRow({ name: 'vieja' })]));
    await first;

    expect(facade.rows().map((row) => row.name)).toEqual(['nueva']);
    expect(facade.loading()).toBe(false);
  });

  it('con un error muestra el mensaje y deja la lista vacia', async () => {
    const loading = facade.load();
    list().flush(
      { code: 'X', detail: 'Servicio no disponible.' },
      { status: 503, statusText: 'x' },
    );
    await loading;

    expect(facade.error()).toBe('Servicio no disponible.');
    expect(facade.rows()).toEqual([]);
    expect(facade.empty()).toBe(false);
  });

  it('descarga el informe con los filtros activos y sin pagina ni tamano', async () => {
    const filtering = facade.filter({
      point: POINT,
      firstDay: '2026-10-01',
      lastDay: '2026-10-15',
    });
    list().flush(windowDayPage([windowDayRow()]));
    await filtering;
    const paging = facade.changePage(2, 10);
    list().flush(windowDayPage([windowDayRow()]));
    await paging;
    fileSaver.download.mockImplementation((request) => firstValueFrom(request));

    const downloading = facade.downloadReport('PDF');
    const report = http.expectOne((request) => request.url === `${DAILY}/report`);
    expect(facade.downloading()).toBe('PDF');
    expect(report.request.params.get('format')).toBe('PDF');
    expect(report.request.params.get('equipmentIds')).toBe('p1');
    expect(report.request.params.get('from')).toBe('2026-10-01');
    expect(report.request.params.get('to')).toBe('2026-10-16');
    expect(report.request.params.has('page')).toBe(false);
    expect(report.request.params.has('size')).toBe(false);
    report.flush(new Blob(['x']));
    await downloading;

    expect(fileSaver.download.mock.calls[0][1]).toBe('ventanas-intermitencias.pdf');
    expect(facade.downloading()).toBeUndefined();
  });

  it('sin filas no pide ningun informe', async () => {
    const loading = facade.load();
    list().flush(windowDayPage([]));
    await loading;

    await facade.downloadReport('XLSX');

    expect(fileSaver.download).not.toHaveBeenCalled();
  });

  it('muestra el motivo si el servidor rechaza el informe', async () => {
    const loading = facade.load();
    list().flush(windowDayPage([windowDayRow()]));
    await loading;
    fileSaver.download.mockRejectedValue({
      code: 'REPORT_NO_DATA',
      detail: 'No hay ventanas con estos filtros',
    });

    await facade.downloadReport('PDF');

    expect(facade.reportError()).toBe('No hay ventanas con estos filtros');
    expect(facade.downloading()).toBeUndefined();
  });

  it('abre el detalle con el historial de revisiones', async () => {
    const opening = facade.openDetail('w1');
    http.expectOne(`${URL}/w1`).flush(windowDetail());
    const detail = await opening;

    expect(detail?.revisions).toHaveLength(2);
    expect(detail?.dailySlices).toHaveLength(1);
    expect(facade.detail()).toBe(detail);
  });

  it('si el detalle no se puede abrir informa el motivo', async () => {
    const opening = facade.openDetail('w1');
    http
      .expectOne(`${URL}/w1`)
      .flush(
        { code: 'NOT_FOUND', detail: 'No se encontró la ventana.' },
        { status: 404, statusText: 'x' },
      );

    expect(await opening).toBeNull();
    expect(facade.detailError()).toBe('No se encontró la ventana.');
  });
});
