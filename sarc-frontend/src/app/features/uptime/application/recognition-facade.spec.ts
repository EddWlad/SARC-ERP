import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';

import { RecognitionPreview, RecognitionRun } from '../../../core/api/generated';
import { UptimeApi } from '../data-access/uptime-api';
import { PROGRESS_POLL_MS, RecognitionFacade } from './recognition-facade';

const run = (overrides: Partial<RecognitionRun> = {}): RecognitionRun => ({
  runId: 'run-1',
  status: 'COMPLETED',
  attempt: 1,
  processed: 12,
  ...overrides,
});

const PREVIEW: RecognitionPreview = {
  policyVersion: '012-WEEKLY-1',
  evaluatedMeasurements: 12,
  byWeek: [],
  byReason: { OFFICIAL: 10, DUPLICATE: 2 },
  marginHistogram: {},
  marginSensitivity: {},
  measurementsChecksum: 'abc',
};

describe('RecognitionFacade', () => {
  const api = {
    currentRecognition: vi.fn(),
    recognitionPreview: vi.fn(),
    recognitionRun: vi.fn(),
    applyRecognition: vi.fn(),
    retryRecognition: vi.fn(),
    revokeRecognition: vi.fn(),
  };

  function facade(): RecognitionFacade {
    vi.resetAllMocks();
    TestBed.configureTestingModule({
      providers: [RecognitionFacade, { provide: UptimeApi, useValue: api }],
    });
    return TestBed.inject(RecognitionFacade);
  }

  afterEach(() => vi.useRealTimers());

  it('sin ejecución previa (204) el estado es «Sin aplicar»', async () => {
    const f = facade();
    api.currentRecognition.mockReturnValue(of(null));
    await f.loadCurrent();
    expect(f.state()).toBe('NONE');
    expect(f.loaded()).toBe(true);
  });

  it('distingue el fallo por huella cambiada del fallo por error', async () => {
    const f = facade();
    api.currentRecognition.mockReturnValue(
      of(run({ status: 'FAILED', failureReason: 'CHECKSUM_CHANGED' })),
    );
    await f.loadCurrent();
    expect(f.state()).toBe('FAILED_CHECKSUM');
    api.currentRecognition.mockReturnValue(of(run({ status: 'FAILED', failureReason: 'ERROR' })));
    await f.loadCurrent();
    expect(f.state()).toBe('FAILED_ERROR');
  });

  it('aplicar solo se habilita después de ver el resumen', async () => {
    const f = facade();
    expect(f.canApply()).toBe(false);
    api.recognitionPreview.mockReturnValue(of(PREVIEW));
    await f.viewSummary();
    expect(f.previewAt()).not.toBeNull();
    expect(f.canApply()).toBe(true);
  });

  it('si el resumen falla conserva el anterior y no habilita aplicar', async () => {
    const f = facade();
    api.recognitionPreview.mockReturnValue(of(PREVIEW));
    await f.viewSummary();
    f.previewSeen.set(false);
    api.recognitionPreview.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500 })),
    );
    await f.viewSummary();
    expect(f.previewFailed()).toBe(true);
    expect(f.preview()).toEqual(PREVIEW);
    expect(f.canApply()).toBe(false);
  });

  it('un reintento de red conserva la misma Idempotency-Key', async () => {
    const f = facade();
    api.recognitionPreview.mockReturnValue(of(PREVIEW));
    await f.viewSummary();
    api.applyRecognition.mockReturnValueOnce(
      throwError(() => new HttpErrorResponse({ status: 0 })),
    );
    expect(await f.apply()).toBe(false);
    api.applyRecognition.mockReturnValueOnce(of(run()));
    expect(await f.apply()).toBe(true);
    const [first, second] = api.applyRecognition.mock.calls.map((call) => call[0]);
    expect(first).toBe(second);
    expect(f.state()).toBe('COMPLETED');
  });

  it('un 409 muestra el detalle y recarga la ejecución vigente', async () => {
    const f = facade();
    api.recognitionPreview.mockReturnValue(of(PREVIEW));
    await f.viewSummary();
    api.applyRecognition.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { code: 'UPTIME_RECOGNITION_ALREADY_ACTIVE', detail: 'Ya hay una ejecución.' },
          }),
      ),
    );
    api.currentRecognition.mockReturnValue(of(run({ status: 'INTERRUPTED' })));
    expect(await f.apply()).toBe(false);
    expect(f.error()).toBe('Ya hay una ejecución.');
    expect(f.state()).toBe('INTERRUPTED');
  });

  it('continúa y revierte la ejecución vigente', async () => {
    const f = facade();
    f.run.set(run({ status: 'INTERRUPTED' }));
    api.retryRecognition.mockReturnValue(of(run({ attempt: 2 })));
    expect(await f.retry()).toBe(true);
    expect(api.retryRecognition).toHaveBeenCalledWith('run-1');
    api.revokeRecognition.mockReturnValue(of(run({ status: 'REVOKED' })));
    expect(await f.revoke('Se cambiaron lecturas')).toBe(true);
    expect(api.revokeRecognition).toHaveBeenCalledWith('run-1', 'Se cambiaron lecturas');
    expect(f.state()).toBe('REVOKED');
  });

  it('mientras corre consulta el avance cada 5 s y se detiene al terminar', async () => {
    vi.useFakeTimers();
    const f = facade();
    api.currentRecognition.mockReturnValue(of(run({ status: 'RUNNING', processed: 3 })));
    await f.loadCurrent();
    expect(f.inProgress()).toBe(true);
    api.recognitionRun.mockReturnValueOnce(of(run({ status: 'RUNNING', processed: 8 })));
    await vi.advanceTimersByTimeAsync(PROGRESS_POLL_MS);
    expect(f.run()?.processed).toBe(8);
    api.recognitionRun.mockReturnValueOnce(of(run({ status: 'COMPLETED', processed: 12 })));
    await vi.advanceTimersByTimeAsync(PROGRESS_POLL_MS);
    expect(f.state()).toBe('COMPLETED');
    await vi.advanceTimersByTimeAsync(PROGRESS_POLL_MS * 2);
    expect(api.recognitionRun).toHaveBeenCalledTimes(2);
  });
});
