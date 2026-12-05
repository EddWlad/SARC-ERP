import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';

import { RecognitionPreview, RecognitionRun } from '../../../../core/api/generated';
import { provideUptimeApiStub } from '../../testing/uptime-api-stub';
import { RecognitionPanel } from './recognition-panel';
import { axeViolations } from '../../../../shared/testing/axe';

const run = (overrides: Partial<RecognitionRun> = {}): RecognitionRun => ({
  runId: 'run-1',
  status: 'COMPLETED',
  attempt: 1,
  processed: 12,
  beforeChecksum: 'aa',
  afterChecksum: 'aa',
  finishedAt: '2026-12-01T20:00:00Z',
  ...overrides,
});

const PREVIEW: RecognitionPreview = {
  policyVersion: '012-WEEKLY-1',
  evaluatedMeasurements: 12,
  byWeek: [
    {
      weekStart: '2026-11-16',
      official: 10,
      inReview: { DUPLICATE: 2 },
      notApplicable: {},
    },
  ],
  byReason: { OFFICIAL: 10, DUPLICATE: 2 },
  marginHistogram: { '0-1': 4, '1-3': 8 },
  marginSensitivity: { '3': 9, '7': 12, '10': 12 },
  measurementsChecksum: 'aa',
};

describe('RecognitionPanel', () => {
  const api = {
    currentRecognition: vi.fn(),
    recognitionPreview: vi.fn(),
    recognitionRun: vi.fn(),
    applyRecognition: vi.fn(),
    retryRecognition: vi.fn(),
    revokeRecognition: vi.fn(),
  };
  const dialog = { open: vi.fn() };

  async function render(current: RecognitionRun | null) {
    vi.resetAllMocks();
    api.currentRecognition.mockReturnValue(of(current));
    api.recognitionPreview.mockReturnValue(of(PREVIEW));
    TestBed.configureTestingModule({
      providers: [provideUptimeApiStub(api), { provide: MatDialog, useValue: dialog }],
    });
    const fixture = TestBed.createComponent(RecognitionPanel);
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  const button = (root: HTMLElement, label: string) =>
    Array.from(root.querySelectorAll('button')).find((candidate) =>
      candidate.textContent?.includes(label),
    ) as HTMLButtonElement | undefined;

  it('sin ejecución muestra «Sin aplicar», el aviso de horario y «Aplicar» deshabilitado', async () => {
    const root = (await render(null)).nativeElement as HTMLElement;
    expect(root.textContent).toContain('Sin aplicar');
    expect(root.textContent).toContain('fuera del horario de captura');
    expect(button(root, 'Aplicar reconocimiento')?.disabled).toBe(true);
    expect(button(root, 'Revertir')).toBeUndefined();
  });

  it('«Ver resumen» muestra las tablas y habilita «Aplicar»', async () => {
    const fixture = await render(null);
    const root = fixture.nativeElement as HTMLElement;
    button(root, 'Ver resumen')!.click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(root.querySelector('table[aria-label="Resumen por semana"]')).not.toBeNull();
    expect(root.textContent).toContain('Reconocidas como oficiales');
    expect(root.textContent).toContain('Duplicado en revisión');
    expect(root.querySelector('caption')?.textContent).toContain('Margen');
    expect(button(root, 'Aplicar reconocimiento')?.disabled).toBe(false);
  });

  it('aplicar abre la confirmación con el foco en «Cancelar» y solo aplica si se confirma', async () => {
    const fixture = await render(null);
    const root = fixture.nativeElement as HTMLElement;
    button(root, 'Ver resumen')!.click();
    await fixture.whenStable();
    fixture.detectChanges();
    dialog.open.mockReturnValue({ afterClosed: () => of(false) });
    button(root, 'Aplicar reconocimiento')!.click();
    await fixture.whenStable();
    expect(dialog.open.mock.calls[0][1].data).toEqual(
      expect.objectContaining({ confirmLabel: 'Aplicar', focusCancel: true }),
    );
    expect(dialog.open.mock.calls[0][1].data.message).toContain('10 de 12');
    expect(api.applyRecognition).not.toHaveBeenCalled();
    dialog.open.mockReturnValue({ afterClosed: () => of(true) });
    api.applyRecognition.mockReturnValue(of(run()));
    button(root, 'Aplicar reconocimiento')!.click();
    await vi.waitFor(() => expect(api.applyRecognition).toHaveBeenCalledOnce());
  });

  it('con una ejecución interrumpida ofrece Continuar y Revertir', async () => {
    const root = (await render(run({ status: 'INTERRUPTED' }))).nativeElement as HTMLElement;
    expect(root.textContent).toContain('Interrumpido');
    expect(button(root, 'Continuar')).toBeDefined();
    expect(button(root, 'Revertir')).toBeDefined();
    expect(button(root, 'Aplicar reconocimiento')).toBeUndefined();
  });

  it('con huella cambiada solo ofrece Revertir y explica por qué', async () => {
    const root = (await render(run({ status: 'FAILED', failureReason: 'CHECKSUM_CHANGED' })))
      .nativeElement as HTMLElement;
    expect(root.textContent).toContain('Las mediciones cambiaron durante la ejecución');
    expect(button(root, 'Continuar')).toBeUndefined();
    expect(button(root, 'Revertir')).toBeDefined();
  });

  it('en curso no ofrece acciones y muestra el avance accesible', async () => {
    const root = (await render(run({ status: 'RUNNING', processed: 4 })))
      .nativeElement as HTMLElement;
    expect(root.textContent).toContain('En curso');
    expect(root.textContent).toContain('Procesadas 4 lecturas');
    expect(root.querySelector('mat-progress-bar')).not.toBeNull();
    expect(root.querySelectorAll('.actions button')).toHaveLength(0);
  });

  it('aplicado muestra que las lecturas coinciden y permite revertir con motivo', async () => {
    const fixture = await render(run());
    const root = fixture.nativeElement as HTMLElement;
    expect(root.textContent).toContain('Aplicado');
    expect(root.textContent).toContain('Las lecturas coinciden antes y después.');
    dialog.open.mockReturnValue({
      afterClosed: () => of({ text: 'Se importó durante la ejecución' }),
    });
    api.revokeRecognition.mockReturnValue(of(run({ status: 'REVOKED', revokeReason: 'Motivo' })));
    button(root, 'Revertir')!.click();
    await vi.waitFor(() => expect(api.revokeRecognition).toHaveBeenCalledOnce());
    expect(api.revokeRecognition).toHaveBeenCalledWith('run-1', 'Se importó durante la ejecución');
    expect(dialog.open.mock.calls[0][1].data.message).toBe(
      'La vista volverá a la presentación anterior; ninguna lectura cambia.',
    );
  });

  it('sin violaciones de axe sin ejecución y con el resumen abierto (FR-163)', async () => {
    const fixture = await render(null);
    const root = fixture.nativeElement as HTMLElement;
    expect(await axeViolations(root)).toEqual([]);

    button(root, 'Ver resumen')?.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(await axeViolations(root)).toEqual([]);
  }, 30_000);
});
