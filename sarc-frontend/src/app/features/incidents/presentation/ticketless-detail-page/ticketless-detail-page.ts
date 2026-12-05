import { Component, effect, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { Router, RouterLink } from '@angular/router';
import { LucideArrowLeft, LucideFileText, LucideImage, LucideTriangleAlert } from '@lucide/angular';
import { firstValueFrom } from 'rxjs';

import { TicketlessDetailResponse } from '../../../../core/api/generated';
import { toProblem } from '../../../../core/http/problem';
import { Notifier } from '../../../../core/notifications/notifier';
import { WIDE_DIALOG } from '../../../../shared/ui/dialog-sizes';
import {
  OpenTicketInput,
  TicketlessDetailFacade,
} from '../../application/ticketless-detail-facade';
import {
  ELEMENT_CLASS_LABELS,
  EVIDENCE_ACCEPT,
  EVIDENCE_MAX_BYTES,
  EVIDENCE_PRIVACY_REMINDER,
  fileSizeText,
  networkLabel,
  REPORT_ORIGIN_LABELS,
  TICKETLESS_EVENT_LABELS,
  TICKETLESS_FIELD_LABELS,
  TICKETLESS_OUTCOME_LABELS,
} from '../../domain/incident-labels';
import { formatInstant } from '../../domain/incident-time';
import { AnnulDialog } from '../annul-dialog/annul-dialog';
import { OpenTicketDialog } from '../open-ticket-dialog/open-ticket-dialog';
import { TicketlessCorrectionDialog } from '../ticketless-correction-dialog/ticketless-correction-dialog';

/**
 * Detalle de una incidencia que se guardó sin ticket (FR-101 a FR-107): el estado visible, el elemento, el aviso, el
 * resultado con su acción y confirmación o su motivo, las evidencias y la historia de solo anexión. Quien puede editar
 * corrige con justificación, anula con motivo o agrega evidencias; los demás roles solo consultan (FR-119).
 */
@Component({
  selector: 'sarc-ticketless-detail-page',
  imports: [
    MatButtonModule,
    MatProgressBarModule,
    RouterLink,
    LucideArrowLeft,
    LucideFileText,
    LucideImage,
    LucideTriangleAlert,
  ],
  providers: [TicketlessDetailFacade],
  template: `
    @if (facade.loading() && !facade.detail()) {
      <mat-progress-bar mode="indeterminate" aria-label="Cargando la incidencia" />
    }

    @if (facade.failed()) {
      <div class="state" role="alert">
        <p>{{ facade.notFound() ? 'La incidencia no existe.' : facade.errorMessage() }}</p>
        <a matButton="tonal" routerLink="../../../registro">Volver al registro</a>
      </div>
    }

    @if (facade.detail(); as detail) {
      <header class="page-header">
        <div>
          <a class="back" routerLink="../../../registro">
            <svg lucideArrowLeft [size]="16" aria-hidden="true"></svg>
            Registro
          </a>
          <h1>
            {{ detail.element.label }}
            <span class="state-badge" [class.annulled]="detail.status === 'ANNULLED'">
              {{ detail.stateLabel }}
            </span>
          </h1>
          <p>{{ detail.incidentTypeLabel }} · Aviso {{ instant(detail.reportedAt) }}</p>
        </div>
        @if (detail.permissions.canEdit) {
          <div class="header-actions">
            @if (detail.permissions.canOpenTicket) {
              <button matButton="filled" type="button" (click)="openTicket(detail)">
                Abrir ticket
              </button>
            }
            <button matButton="tonal" type="button" (click)="pickFile.click()">
              Agregar evidencia
            </button>
            <button matButton="outlined" type="button" (click)="correct(detail)">Corregir</button>
            <button matButton type="button" (click)="annul()">Anular</button>
            <input
              #pickFile
              class="sarc-visually-hidden"
              type="file"
              tabindex="-1"
              aria-hidden="true"
              [accept]="evidenceAccept"
              (change)="onFile(pickFile)"
            />
          </div>
        }
      </header>

      @if (facade.conflict()) {
        <div class="refresh-alert" role="alert">
          <p>Otra persona modificó esta incidencia. Recargue para ver los cambios y continuar.</p>
          <button matButton type="button" (click)="facade.reload()">Recargar</button>
        </div>
      }

      @if (evidenceError(); as message) {
        <div class="form-alert" role="alert">
          <svg lucideTriangleAlert [size]="20" aria-hidden="true"></svg>
          <p>{{ message }}</p>
        </div>
      }

      <div class="grid">
        <section class="panel" aria-labelledby="result-title">
          <h2 id="result-title">Resultado</h2>
          <dl>
            <div>
              <dt>Resultado</dt>
              <dd>{{ outcomes[detail.outcome] }}</dd>
            </div>
            @if (detail.outcome === 'RESOLVED') {
              <div>
                <dt>Acción realizada</dt>
                <dd>{{ detail.actionTaken }}</dd>
              </div>
              <div>
                <dt>Cómo se confirmó la solución</dt>
                <dd>{{ detail.resolutionConfirmation }}</dd>
              </div>
              <div>
                <dt>Hora de la solución</dt>
                <dd>{{ instant(detail.resolvedAt) }}</dd>
              </div>
            } @else {
              <div>
                <dt>Motivo</dt>
                <dd>{{ detail.noActionReason }}</dd>
              </div>
            }
            @if (detail.annulment; as annulment) {
              <div>
                <dt>Anulada</dt>
                <dd>
                  {{ instant(annulment.annulledAt) }} · {{ annulment.annulledBy }} —
                  {{ annulment.reason }}
                </dd>
              </div>
            }
            @if (detail.convertedTicket; as converted) {
              <div>
                <dt>Ticket abierto</dt>
                <dd>
                  <a [routerLink]="['../../../tickets', converted.id]">{{ converted.code }}</a>
                </dd>
              </div>
            }
          </dl>
        </section>

        <section class="panel" aria-labelledby="element-title">
          <h2 id="element-title">Elemento afectado</h2>
          <dl>
            <div>
              <dt>Clase</dt>
              <dd>{{ classes[detail.element.elementClass] }}</dd>
            </div>
            <div>
              <dt>Elemento</dt>
              <dd>{{ detail.element.label }}</dd>
            </div>
            <div>
              <dt>Red</dt>
              <dd>{{ network(detail.element.network) }}</dd>
            </div>
            <div>
              <dt>Origen del aviso</dt>
              <dd>
                {{ origins[detail.reportOrigin] }}
                @if (detail.reportOriginDetail) {
                  · {{ detail.reportOriginDetail }}
                }
              </dd>
            </div>
            <div>
              <dt>Descripción</dt>
              <dd>{{ detail.description }}</dd>
            </div>
            @if (detail.openTicketOverrideReason) {
              <div>
                <dt>Registrada con un ticket abierto</dt>
                <dd>{{ detail.openTicketOverrideReason }}</dd>
              </div>
            }
          </dl>
        </section>
      </div>

      <section class="panel" aria-labelledby="evidence-title">
        <h2 id="evidence-title">Evidencias</h2>
        @if (detail.evidence.length === 0) {
          <p class="muted">Esta incidencia no tiene evidencias.</p>
        } @else {
          <ul class="evidence">
            @for (item of detail.evidence; track item.id) {
              <li>
                @if (item.format === 'PDF') {
                  <svg lucideFileText [size]="20" aria-hidden="true"></svg>
                } @else {
                  <svg lucideImage [size]="20" aria-hidden="true"></svg>
                }
                <span class="name">{{ item.originalName }}</span>
                <span class="muted">
                  {{ item.format }} · {{ instant(item.uploadedAt) }} · {{ item.uploadedBy }}
                </span>
                @if (item.description) {
                  <span class="muted">{{ item.description }}</span>
                }
              </li>
            }
          </ul>
        }
        @if (detail.permissions.canEdit) {
          <p class="note">{{ privacyReminder }}</p>
        }
      </section>

      <section class="panel" aria-labelledby="history-title">
        <h2 id="history-title">Historia</h2>
        <ol class="history">
          @for (entry of detail.history; track $index) {
            <li>
              <strong>{{ eventLabels[entry.type] }}</strong>
              <span class="muted">{{ instant(entry.recordedAt) }} · {{ entry.recordedBy }}</span>
              @if (entry.justification) {
                <span>{{ entry.justification }}</span>
              }
              @for (change of changes(entry.details); track change.field) {
                <span class="muted"> {{ change.field }}: {{ change.from }} → {{ change.to }} </span>
              }
            </li>
          }
        </ol>
      </section>
    }
  `,
  styles: `
    @use '../../../../shared/ui/page-chrome';
    @use '../detail-panel';

    :host {
      display: block;
    }

    .back {
      display: inline-flex;
      align-items: center;
      gap: var(--sarc-space-1);
      /* Objetivo táctil de al menos 24 px (FR-165). */
      min-height: 24px;
      margin-bottom: var(--sarc-space-2);
      color: var(--mat-sys-primary);
    }

    .state-badge {
      display: inline-block;
      padding: var(--sarc-space-1) var(--sarc-space-3);
      border-radius: var(--mat-sys-corner-full);
      background: var(--mat-sys-secondary-container);
      color: var(--mat-sys-on-secondary-container);
      font: var(--mat-sys-label-large);
    }

    .state-badge.annulled {
      background: var(--mat-sys-surface-container-high);
      color: var(--mat-sys-on-surface-variant);
    }

    .grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(20rem, 1fr));
      gap: var(--sarc-space-4);
    }

    .grid .panel {
      margin-bottom: 0;
    }

    dl {
      display: grid;
      grid-template-columns: 1fr;
      gap: var(--sarc-space-3);
      margin: 0;

      dt {
        color: var(--mat-sys-on-surface-variant);
        font: var(--mat-sys-label-medium);
      }

      dd {
        margin: 0;
        overflow-wrap: anywhere;
      }
    }

    .evidence,
    .history {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-3);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .evidence li {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: var(--sarc-space-2) var(--sarc-space-3);
    }

    .history li {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-1);
      padding-inline-start: var(--sarc-space-3);
      border-inline-start: 2px solid var(--mat-sys-outline-variant);
    }

    .name {
      overflow-wrap: anywhere;
    }

    .state {
      display: flex;
      flex-direction: column;
      align-items: flex-start;
      gap: var(--sarc-space-3);
    }
  `,
})
export class TicketlessDetailPage {
  protected readonly facade = inject(TicketlessDetailFacade);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);
  private readonly router = inject(Router);

  readonly id = input.required<string>();

  protected readonly classes = ELEMENT_CLASS_LABELS;
  protected readonly origins = REPORT_ORIGIN_LABELS;
  protected readonly outcomes = TICKETLESS_OUTCOME_LABELS;
  protected readonly eventLabels = TICKETLESS_EVENT_LABELS;
  protected readonly privacyReminder = EVIDENCE_PRIVACY_REMINDER;
  protected readonly evidenceAccept = EVIDENCE_ACCEPT;
  protected readonly evidenceError = signal('');

  constructor() {
    effect(() => void this.facade.open(this.id()));
    // Una incidencia ya convertida se consulta en su ticket, que guarda su gestión previa.
    effect(() => {
      const ticket = this.facade.detail()?.convertedTicket;
      if (ticket)
        void this.router.navigate(['/incidencias/tickets', ticket.id], { replaceUrl: true });
    });
  }

  /** Abre el ticket de esta incidencia y lleva a él; la incidencia deja de aparecer sola en el registro (FR-113). */
  protected async openTicket(detail: TicketlessDetailResponse): Promise<void> {
    const ticketId = await firstValueFrom(
      this.dialog
        .open<OpenTicketDialog, unknown, string>(OpenTicketDialog, {
          ...WIDE_DIALOG,
          data: {
            summary: {
              elementLabel: detail.element.label,
              incidentTypeLabel: detail.incidentTypeLabel,
              description: detail.description,
              reportedAt: detail.reportedAt,
              stateLabel: detail.stateLabel,
            },
            open: (input: OpenTicketInput) => this.facade.openTicket(input),
          },
        })
        .afterClosed(),
    );
    if (ticketId) {
      this.notifier.success('Ticket abierto');
      await this.router.navigate(['/incidencias/tickets', ticketId]);
    }
  }

  protected instant(value: string | null | undefined): string {
    return formatInstant(value);
  }

  protected network(value: string | null | undefined): string {
    return networkLabel(value);
  }

  /** Los cambios de una corrección con el nombre del campo y sus valores anterior y nuevo. */
  protected changes(
    details: Record<string, unknown> | null | undefined,
  ): { field: string; from: string; to: string }[] {
    if (!details) return [];
    return Object.entries(details).flatMap(([field, value]) => {
      const pair = value as { from?: string | null; to?: string | null } | null;
      if (pair === null || typeof pair !== 'object' || !('to' in pair)) return [];
      return [
        {
          field: TICKETLESS_FIELD_LABELS[field] ?? field,
          from: pair.from ?? '—',
          to: pair.to ?? '—',
        },
      ];
    });
  }

  protected async correct(detail: TicketlessDetailResponse): Promise<void> {
    const saved = await firstValueFrom(
      this.dialog
        .open(TicketlessCorrectionDialog, {
          ...WIDE_DIALOG,
          data: {
            description: detail.description,
            reportedAt: detail.reportedAt,
            outcome: detail.outcome,
            actionTaken: detail.actionTaken,
            resolutionConfirmation: detail.resolutionConfirmation,
            resolvedAt: detail.resolvedAt,
            noActionReason: detail.noActionReason,
            save: (
              justification: string,
              changes: Parameters<TicketlessDetailFacade['correct']>[1],
            ) => this.facade.correct(justification, changes),
          },
        })
        .afterClosed(),
    );
    if (saved === true) this.notifier.success('Corrección guardada');
  }

  protected async annul(): Promise<void> {
    const saved = await firstValueFrom(
      this.dialog
        .open(AnnulDialog, {
          data: {
            title: 'Anular incidencia',
            message:
              'La incidencia anulada no se borra: queda en la historia con su motivo y ya no admite cambios.',
            save: (reason: string) => this.facade.annul(reason),
          },
        })
        .afterClosed(),
    );
    if (saved === true) this.notifier.success('Incidencia anulada');
  }

  protected async onFile(input: HTMLInputElement): Promise<void> {
    const file = input.files?.item(0);
    input.value = '';
    if (!file) return;
    if (file.size === 0) {
      this.evidenceError.set('El archivo está vacío.');
      return;
    }
    if (file.size > EVIDENCE_MAX_BYTES) {
      this.evidenceError.set(`El archivo supera el límite de ${fileSizeText(EVIDENCE_MAX_BYTES)}.`);
      return;
    }
    this.evidenceError.set('');
    try {
      await this.facade.addEvidence(file);
      this.notifier.success('Evidencia agregada');
    } catch (error) {
      this.evidenceError.set(toProblem(error).detail);
    }
  }
}
