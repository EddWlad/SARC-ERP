import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ReviewPage } from './review-page';
import { ReviewFacade } from '../../application/review-facade';
import { SessionStore } from '../../../../core/auth/session-store';
import { RecognitionPanel } from '../recognition-panel/recognition-panel';
import { WeeklyCasesSection } from '../weekly-cases-section/weekly-cases-section';

@Component({ selector: 'sarc-weekly-cases', template: '<p>Casos semanales</p>' })
class WeeklyCasesStub {}

@Component({ selector: 'sarc-recognition-panel', template: '<p>Reconocimiento del histórico</p>' })
class RecognitionStub {}

function configure(roles: string[]): void {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      {
        provide: SessionStore,
        useValue: { hasAnyRole: (wanted: string[]) => wanted.some((role) => roles.includes(role)) },
      },
    ],
  });
  TestBed.overrideComponent(ReviewPage, {
    remove: { imports: [WeeklyCasesSection, RecognitionPanel] },
    add: { imports: [WeeklyCasesStub, RecognitionStub] },
  });
}

describe('ReviewPage Casos semanales y reconocimiento', () => {
  async function render(roles: string[]): Promise<HTMLElement> {
    sessionStorage.clear();
    configure(roles);
    const fixture = TestBed.createComponent(ReviewPage);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http
      .expectOne((request) => request.url === '/api/v1/uptime/measurements')
      .flush({ content: [], totalPages: 0 });
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('el Administrador ve los casos y el panel de reconocimiento', async () => {
    const page = await render(['ADMINISTRADOR']);
    expect(page.textContent).toContain('Casos semanales');
    expect(page.textContent).toContain('Reconocimiento del histórico');
  });

  it('el Analista ve los casos pero no el panel de reconocimiento', async () => {
    const page = await render(['ANALISTA']);
    expect(page.textContent).toContain('Casos semanales');
    expect(page.textContent).not.toContain('Reconocimiento del histórico');
  });
});

describe('ReviewPage temporal', () => {
  it('separa comprobación temporal de validación de valores', async () => {
    sessionStorage.clear();
    configure(['ANALISTA']);
    const fixture = TestBed.createComponent(ReviewPage);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http
      .expectOne((request) => request.url === '/api/v1/uptime/measurements')
      .flush({ content: [], totalPages: 0 });
    await fixture.whenStable();
    const facade = fixture.debugElement.injector.get(ReviewFacade);
    facade.queue.set('TEMPORAL_RECONCILIATION');
    const loading = facade.load();
    http
      .expectOne((request) => request.params.get('queue') === 'TEMPORAL_RECONCILIATION')
      .flush({
        content: [
          {
            id: 'temporal',
            version: 2,
            equipmentName: 'Equipo de prueba',
            ordinal: 1,
            observations: ['DURATION_INVALID'],
            temporalPrecision: 'REQUIRES_RECONCILIATION',
          },
        ],
        totalPages: 1,
      });
    await loading;
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Conciliación temporal');
    expect(fixture.nativeElement.textContent).toContain('Comprobar evidencia');
    expect(fixture.nativeElement.textContent).not.toContain('Validar selección');
    expect(facade.selectable()).toHaveLength(1);
    http.verify();
  });
});
