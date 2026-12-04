import { DatePipe } from '@angular/common';
import { Component, inject, input, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';

import { toProblem } from '../../../../core/http/problem';
import { Notifier } from '../../../../core/notifications/notifier';
import { EnerlinkPortalIdentitiesFacade } from '../../application/enerlink-portal-identities-facade';
import { EnerlinkPortal, EnerlinkPortalIdentity } from '../../domain/enerlink-portal-identity';
import { ExternalIdentity } from '../../domain/external-identity';

@Component({
  selector: 'sarc-enerlink-portal-identities',
  imports: [
    DatePipe,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatSelectModule,
  ],
  providers: [EnerlinkPortalIdentitiesFacade],
  templateUrl: './enerlink-portal-identities.html',
  styleUrl: './enerlink-portal-identities.scss',
})
export class EnerlinkPortalIdentities implements OnInit {
  readonly equipmentId = input.required<string>();
  readonly editable = input(false);
  readonly legacy = input<readonly ExternalIdentity[]>([]);
  protected readonly facade = inject(EnerlinkPortalIdentitiesFacade);
  private readonly notifier = inject(Notifier);
  protected readonly portal = signal<EnerlinkPortal | ''>('');
  protected readonly asset = signal('');
  protected readonly charger = signal('');
  protected readonly legacyId = signal('');
  protected readonly action = signal<
    { item: EnerlinkPortalIdentity; type: 'verify' | 'retire' } | undefined
  >(undefined);
  protected readonly reason = signal('');
  protected readonly labels: Record<EnerlinkPortal, string> = {
    AUTOEASTERN: 'Autoeastern',
    JAC_ECUADOR: 'JAC Ecuador',
    KIA_ECUADOR: 'KIA Ecuador',
  };
  protected readonly states = {
    PROPOSED: 'Por verificar',
    VERIFIED: 'Verificada',
    RETIRED: 'Retirada',
  };

  ngOnInit(): void {
    void this.load();
  }
  protected async load(): Promise<void> {
    try {
      await this.facade.load(this.equipmentId());
    } catch (error) {
      this.notifier.error(toProblem(error).detail);
    }
  }
  protected selectLegacy(id: string): void {
    this.legacyId.set(id);
    const legacy = this.legacy().find((identity) => identity.id === id);
    if (legacy) {
      this.asset.set(legacy.scope ?? '');
      this.charger.set(legacy.externalId);
    }
  }
  protected async propose(): Promise<void> {
    const portal = this.portal();
    if (!portal || !this.asset().trim() || !this.charger().trim()) return;
    try {
      await this.facade.propose(this.equipmentId(), {
        portal,
        assetName: this.asset().trim(),
        chargerName: this.charger().trim(),
        ...(this.legacyId() ? { legacyIdentityId: this.legacyId() } : {}),
      });
      this.portal.set('');
      this.asset.set('');
      this.charger.set('');
      this.legacyId.set('');
      this.notifier.success('Asociación propuesta; aún requiere verificación.');
    } catch (error) {
      this.notifier.error(toProblem(error).detail);
    }
  }
  protected startAction(item: EnerlinkPortalIdentity, type: 'verify' | 'retire'): void {
    this.action.set({ item, type });
    this.reason.set('');
  }
  protected async decide(): Promise<void> {
    const action = this.action();
    if (!action || !this.reason().trim()) return;
    try {
      await this.facade.decide(this.equipmentId(), action.item, action.type, this.reason());
      this.action.set(undefined);
      this.notifier.success(
        action.type === 'verify' ? 'Asociación verificada.' : 'Asociación retirada.',
      );
    } catch (error) {
      this.notifier.error(toProblem(error).detail);
      await this.load();
    }
  }
}
