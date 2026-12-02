import { signal, WritableSignal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { Notifier } from '../../../../core/notifications/notifier';
import { EnerlinkPortalIdentitiesFacade } from '../../application/enerlink-portal-identities-facade';
import { EnerlinkPortal, EnerlinkPortalIdentity } from '../../domain/enerlink-portal-identity';
import { EnerlinkPortalIdentities } from './enerlink-portal-identities';

describe('EnerlinkPortalIdentities', () => {
  it('exige portal y par completo y solicita motivo para verificar', async () => {
    const item: EnerlinkPortalIdentity = {
      id: 'i1',
      equipmentId: 'e1',
      portal: 'AUTOEASTERN',
      assetName: 'Plaza',
      chargerName: 'Carga',
      state: 'PROPOSED',
      version: 0,
    };
    const facade = {
      identities: signal([item]),
      loading: signal(false),
      failed: signal(false),
      busy: signal(false),
      load: vi.fn().mockResolvedValue(undefined),
      propose: vi.fn().mockResolvedValue(undefined),
      decide: vi.fn().mockResolvedValue(undefined),
    };
    TestBed.configureTestingModule({
      providers: [{ provide: Notifier, useValue: { success: vi.fn(), error: vi.fn() } }],
    });
    TestBed.overrideComponent(EnerlinkPortalIdentities, {
      set: { providers: [{ provide: EnerlinkPortalIdentitiesFacade, useValue: facade }] },
    });
    const fixture = TestBed.createComponent(EnerlinkPortalIdentities);
    fixture.componentRef.setInput('equipmentId', 'e1');
    fixture.componentRef.setInput('editable', true);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    const proposal = Array.from(element.querySelectorAll('button')).find(
      (button) => button.textContent?.trim() === 'Proponer',
    )!;
    expect(proposal.disabled).toBe(true);
    const instance = fixture.componentInstance as unknown as {
      portal: WritableSignal<EnerlinkPortal | ''>;
      asset: WritableSignal<string>;
      charger: WritableSignal<string>;
      reason: WritableSignal<string>;
    };
    instance.portal.set('AUTOEASTERN');
    instance.asset.set('Plaza');
    instance.charger.set('Carga');
    fixture.detectChanges();
    expect(proposal.disabled).toBe(false);
    proposal.click();
    await vi.waitFor(() =>
      expect(facade.propose).toHaveBeenCalledWith('e1', {
        portal: 'AUTOEASTERN',
        assetName: 'Plaza',
        chargerName: 'Carga',
      }),
    );
    Array.from(element.querySelectorAll('button'))
      .find((button) => button.textContent?.trim() === 'Verificar')!
      .click();
    fixture.detectChanges();
    const save = Array.from(element.querySelectorAll('button')).find(
      (button) => button.textContent?.trim() === 'Guardar decisión',
    )!;
    expect(save.disabled).toBe(true);
    instance.reason.set('Cotejada');
    fixture.detectChanges();
    save.click();
    await vi.waitFor(() =>
      expect(facade.decide).toHaveBeenCalledWith('e1', item, 'verify', 'Cotejada'),
    );
  });

  it('presenta las asociaciones sin acciones de edición a un usuario de consulta', () => {
    const item: EnerlinkPortalIdentity = {
      id: 'i1',
      equipmentId: 'e1',
      portal: 'JAC_ECUADOR',
      assetName: 'Plaza',
      chargerName: 'Carga',
      state: 'VERIFIED',
      version: 1,
    };
    const facade = {
      identities: signal([item]),
      loading: signal(false),
      failed: signal(false),
      busy: signal(false),
      load: vi.fn().mockResolvedValue(undefined),
    };
    TestBed.configureTestingModule({
      providers: [{ provide: Notifier, useValue: { success: vi.fn(), error: vi.fn() } }],
    });
    TestBed.overrideComponent(EnerlinkPortalIdentities, {
      set: { providers: [{ provide: EnerlinkPortalIdentitiesFacade, useValue: facade }] },
    });
    const fixture = TestBed.createComponent(EnerlinkPortalIdentities);
    fixture.componentRef.setInput('equipmentId', 'e1');
    fixture.componentRef.setInput('editable', false);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('JAC Ecuador');
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Proponer asociación');
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Retirar');
  });
});
