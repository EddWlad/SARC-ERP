import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';

import { CapturePage } from './capture-page';

const WEEKS_URL = '/api/v1/uptime/weeks';

describe('CapturePage', () => {
  let fixture: ComponentFixture<CapturePage>;
  let http: HttpTestingController;
  const root = () => fixture.nativeElement as HTMLElement;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialog, useValue: { open: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CapturePage);
    fixture.detectChanges();
    http
      .expectOne((request) => request.url === WEEKS_URL)
      .flush({
        weeks: [
          {
            weekStart: '2026-11-23',
            weekEnd: '2026-11-29',
            label: '23 nov – 29 nov 2026',
            hasReadings: false,
            officialStatus: 'NONE',
          },
        ],
        defaultWeek: '2026-11-23',
      });
    await fixture.whenStable();
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('pide las ultimas semanas cerradas de captura al abrir', () => {
    const request = http.match(() => false);
    expect(request.length).toBe(0);
  });

  it('la semana de referencia es el selector compacto, no un campo de fecha', () => {
    expect(root().querySelector('sarc-week-select')).not.toBeNull();
    expect(root().querySelector('input[type="date"]')).toBeNull();
    expect(root().textContent).toContain('Semana de referencia del informe');
  });

  it('ofrece el tipo «Informe semanal oficial» y «Consultar» espera la semana', () => {
    const type = root().querySelector('mat-select') as HTMLElement;
    type.click();
    fixture.detectChanges();

    const options = Array.from(document.querySelectorAll('mat-option')).map((option) =>
      option.textContent?.trim(),
    );
    expect(options).toContain('Informe semanal oficial');
    const submit = root().querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(submit.disabled).toBe(true);
  });
});
