import { signal, WritableSignal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Notifier } from '../../../../core/notifications/notifier';
import { PhysicalReviewsFacade } from '../../application/physical-reviews-facade';
import { PhysicalReview } from '../../domain/physical-review';
import { PhysicalReviewsPage } from './physical-reviews-page';

const review: PhysicalReview = {
  id: 'r1',
  version: 0,
  status: 'PENDING',
  batchId: 'b1',
  scope: 'AUTOEASTERN',
  externalSessionId: '8362',
  equipmentId: 'e1',
  equipmentName: 'Cargador A',
  connector: 'CCS',
  startedAt: '2027-06-15T15:00:00Z',
  endedAt: null,
  energyKwh: 0,
  operation: 'INSERT',
  candidates: [
    {
      sessionId: 's1',
      version: 0,
      scope: '',
      externalSessionId: 'antigua',
      state: 'TEST',
      deleted: false,
      connector: 'CCS',
      endedAt: null,
      energyKwh: null,
      eligible: false,
    },
  ],
};

describe('PhysicalReviewsPage', () => {
  it('distingue cero y ausencia y exige candidato y justificación para duplicado', async () => {
    const facade = {
      reviews: signal([review]),
      selected: signal<PhysicalReview | undefined>(review),
      loading: signal(false),
      failed: signal(false),
      saving: signal(false),
      page: signal(0),
      totalPages: signal(1),
      status: signal('PENDING'),
      load: vi.fn().mockResolvedValue(undefined),
      select: vi.fn().mockResolvedValue(undefined),
      refresh: vi.fn().mockResolvedValue(undefined),
      decide: vi.fn().mockResolvedValue(undefined),
    };
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: Notifier, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    });
    TestBed.overrideComponent(PhysicalReviewsPage, {
      set: { providers: [{ provide: PhysicalReviewsFacade, useValue: facade }] },
    });
    const fixture = TestBed.createComponent(PhysicalReviewsPage);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Sin dato');
    expect(element.textContent).toMatch(/0[,.]00 kWh/);
    expect(element.textContent).toContain('Sin instancia (histórico)');
    const refresh = Array.from(element.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Actualizar comparación'),
    )!;
    refresh.click();
    await vi.waitFor(() => expect(facade.refresh).toHaveBeenCalledOnce());
    const duplicate = Array.from(element.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Confirmar duplicado'),
    )!;
    expect(duplicate.disabled).toBe(true);
    const instance = fixture.componentInstance as unknown as {
      reason: WritableSignal<string>;
      selectedCandidate: WritableSignal<string>;
    };
    instance.reason.set('Cotejada');
    instance.selectedCandidate.set('s1');
    fixture.detectChanges();
    expect(duplicate.disabled).toBe(false);
    duplicate.click();
    await vi.waitFor(() =>
      expect(facade.decide).toHaveBeenCalledWith('DUPLICATE', 'Cotejada', 's1'),
    );
    facade.selected.set({ ...review, candidates: [] });
    fixture.detectChanges();
    expect(element.textContent).toContain('No hay candidatas vigentes');
    const distinct = Array.from(element.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Son cargas distintas'),
    )!;
    expect(distinct.disabled).toBe(true);
  });
});
