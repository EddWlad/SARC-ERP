import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { ImportBatchFacade } from '../../application/import-batch-facade';
import { ImportBatchPage } from './import-batch-page';

describe('ImportBatchPage', () => {
  it('lleva el foco a la nueva vista previa después de cambiar el portal', async () => {
    const batch = signal<{ id: string } | undefined>({ id: 'original' });
    const facade = { batch, changePortal: vi.fn().mockResolvedValue({ id: 'sucesor' }) };
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    TestBed.overrideComponent(ImportBatchPage, {
      set: {
        template: '<div #reviewHeader tabindex="-1">Vista previa</div>',
        providers: [{ provide: ImportBatchFacade, useValue: facade }],
      },
    });
    const fixture = TestBed.createComponent(ImportBatchPage);
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockImplementation(async () => {
      batch.set({ id: 'sucesor' });
      return true;
    });
    const page = fixture.componentInstance as unknown as {
      changePortal(id: string, version: number, scope: string): Promise<void>;
    };
    await page.changePortal('original', 1, 'JAC_ECUADOR');
    fixture.detectChanges();
    await fixture.whenStable();
    expect(navigate).toHaveBeenCalledWith(['/consumo/importaciones', 'sucesor']);
    expect(document.activeElement).toBe(fixture.nativeElement.querySelector('[tabindex="-1"]'));
    fixture.nativeElement.remove();
  });
});
