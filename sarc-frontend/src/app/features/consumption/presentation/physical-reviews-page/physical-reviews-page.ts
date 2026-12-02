import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatRadioModule } from '@angular/material/radio';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';

import { toProblem } from '../../../../core/http/problem';
import { Notifier } from '../../../../core/notifications/notifier';
import { QuantityFormat } from '../../../../shared/format/quantity-format';
import { PhysicalReviewsFacade } from '../../application/physical-reviews-facade';
import { enerlinkPortalLabel } from '../../domain/energy-import';

@Component({
  selector: 'sarc-physical-reviews-page',
  imports: [
    DatePipe,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatRadioModule,
    MatSelectModule,
  ],
  providers: [PhysicalReviewsFacade],
  templateUrl: './physical-reviews-page.html',
  styleUrl: './physical-reviews-page.scss',
})
export class PhysicalReviewsPage implements OnInit {
  protected readonly facade = inject(PhysicalReviewsFacade);
  protected readonly quantities = inject(QuantityFormat);
  protected readonly portalLabel = enerlinkPortalLabel;
  protected readonly reviewLabel: Record<string, string> = {
    PENDING: 'Pendiente',
    DUPLICATE: 'Duplicada',
    DISTINCT: 'Cargas distintas',
    SUPERSEDED: 'Sustituida',
  };
  protected readonly sessionLabel: Record<string, string> = {
    VALIDATED: 'Validada',
    PENDING_LINK: 'Pendiente de vinculación',
    AWAITING_APPROVAL: 'Pendiente de aprobación',
    TEST: 'De prueba',
    ENERGY_REVIEW: 'Energía en revisión',
    ENERGY_REJECTED: 'Energía rechazada',
  };
  protected readonly selectedCandidate = signal('');
  protected readonly reason = signal('');
  private readonly notifier = inject(Notifier);

  ngOnInit(): void {
    void this.load();
  }

  protected async load(page = this.facade.page()): Promise<void> {
    try {
      await this.facade.load(page);
    } catch (error) {
      this.notifier.error(toProblem(error).detail);
    }
  }

  protected async select(id: string): Promise<void> {
    try {
      await this.facade.select(id);
      this.reason.set('');
      this.selectedCandidate.set('');
    } catch (error) {
      this.notifier.error(toProblem(error).detail);
    }
  }

  protected async refresh(): Promise<void> {
    try {
      await this.facade.refresh();
      this.reason.set('');
      this.selectedCandidate.set('');
      this.notifier.success('Comparación actualizada. Revise la evidencia antes de decidir.');
    } catch (error) {
      this.notifier.error(toProblem(error).detail);
    }
  }

  protected async decide(decision: 'DUPLICATE' | 'DISTINCT'): Promise<void> {
    if (!this.reason().trim() || (decision === 'DUPLICATE' && !this.selectedCandidate())) return;
    try {
      await this.facade.decide(
        decision,
        this.reason(),
        decision === 'DUPLICATE' ? this.selectedCandidate() : undefined,
      );
      this.notifier.success('Decisión registrada.');
    } catch (error) {
      this.notifier.error(toProblem(error).detail);
      const current = this.facade.selected();
      if (current) await this.select(current.id);
    }
  }
}
