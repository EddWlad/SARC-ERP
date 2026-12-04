import { Component, computed, inject, signal } from '@angular/core';
import { form, FormField, maxLength, required, submit } from '@angular/forms/signals';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { LucideTriangleAlert } from '@lucide/angular';

import { OpenMatchResponse } from '../../../../core/api/generated';
import { toProblem } from '../../../../core/http/problem';
import { guardUnsavedChanges } from '../../../../shared/ui/unsaved-changes';
import { OpenTicketInput } from '../../application/ticketless-detail-facade';
import { PRIORITY_LABELS, Priority } from '../../domain/incident-labels';
import { formatInstant, localInput, operatingInstant } from '../../domain/incident-time';

export interface OpenTicketData {
  /** Resumen de solo lectura de la incidencia que se abre como ticket. */
  readonly summary: {
    readonly elementLabel: string;
    readonly incidentTypeLabel: string;
    readonly description: string;
    readonly reportedAt: string;
    readonly stateLabel: string;
  };
  /** Abre el ticket y devuelve su id; lo que falle vuelve al diálogo para que conserve lo digitado. */
  readonly open: (input: OpenTicketInput) => Promise<string>;
}

interface OpenValue {
  t0: string;
  t0Reason: string;
  priority: '' | Priority;
  priorityReason: string;
  overrideReason: string;
}

/** Código del 409 cuando otra solicitud ya abrió el ticket de esta incidencia (FR-113). */
const ALREADY_CONVERTED = 'TICKETLESS_ALREADY_CONVERTED';
const OPEN_DUPLICATE = 'TICKET_OPEN_DUPLICATE';

/**
 * «Abrir ticket» desde una incidencia sin ticket (FR-111): resumen de solo lectura, T0 propuesto (la hora del aviso)
 * editable con motivo si cambia, prioridad propuesta con motivo si cambia y, si el elemento ya tiene un ticket
 * abierto, el aviso con su motivo. El `clientRequestId` se genera al abrir el diálogo y se repite en los reintentos,
 * así un doble clic o un corte de red no consumen otro número.
 */
@Component({
  selector: 'sarc-open-ticket-dialog',
  imports: [
    FormField,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    RouterLink,
    LucideTriangleAlert,
  ],
  template: `
    <h2 mat-dialog-title>Abrir ticket</h2>
    <form novalidate (submit)="onSubmit($event)">
      <mat-dialog-content class="fields">
        @if (converted(); as ticket) {
          <div class="form-alert" role="alert">
            <svg lucideTriangleAlert [size]="20" aria-hidden="true"></svg>
            <p>
              Esta incidencia ya tiene el ticket
              <a [routerLink]="['/incidencias/tickets', ticket.id]" mat-dialog-close>{{
                ticket.code
              }}</a
              >.
            </p>
          </div>
        } @else if (errorMessage(); as message) {
          <div class="form-alert" role="alert">
            <svg lucideTriangleAlert [size]="20" aria-hidden="true"></svg>
            <p>{{ message }}</p>
          </div>
        }

        <dl class="summary">
          <div>
            <dt>Elemento</dt>
            <dd>{{ data.summary.elementLabel }}</dd>
          </div>
          <div>
            <dt>Tipo</dt>
            <dd>{{ data.summary.incidentTypeLabel }}</dd>
          </div>
          <div>
            <dt>Descripción</dt>
            <dd>{{ data.summary.description }}</dd>
          </div>
          <div>
            <dt>Registro</dt>
            <dd>{{ data.summary.stateLabel }}</dd>
          </div>
        </dl>
        <p class="note">
          La gestión previa, el autor y las evidencias pasan al ticket y quedan en su cronología.
        </p>

        @if (matches().length > 0) {
          <section class="duplicate" aria-labelledby="open-duplicate-title">
            <h3 id="open-duplicate-title">Ya hay tickets abiertos para este elemento</h3>
            <ul>
              @for (match of matches(); track match.id) {
                <li>
                  <a [routerLink]="['/incidencias/tickets', match.id]" mat-dialog-close>{{
                    match.code
                  }}</a>
                  · {{ match.incidentTypeLabel }}
                </li>
              }
            </ul>
            <p>Si es otra falla, indique por qué abre uno nuevo.</p>
          </section>
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Motivo para abrir otro ticket</mat-label>
            <textarea matInput rows="2" [formField]="openForm.overrideReason"></textarea>
            @for (error of openForm.overrideReason().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        }

        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>T0</mat-label>
          <input matInput type="datetime-local" [formField]="openForm.t0" />
          <mat-hint>Propuesto: la hora del aviso ({{ reportedText }}). Hora de Ecuador.</mat-hint>
          @for (error of openForm.t0().errors(); track error.kind) {
            <mat-error>{{ error.message }}</mat-error>
          }
        </mat-form-field>
        @if (t0Changed()) {
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Motivo del cambio de T0</mat-label>
            <input matInput autocomplete="off" [formField]="openForm.t0Reason" />
            @for (error of openForm.t0Reason().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        }

        <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
          <mat-label>Prioridad</mat-label>
          <mat-select [formField]="openForm.priority">
            <mat-option value="">La propuesta por el tipo</mat-option>
            @for (priority of priorities; track priority) {
              <mat-option [value]="priority">{{ priorityLabels[priority] }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
        @if (model().priority !== '') {
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label>Motivo de la prioridad</mat-label>
            <input matInput autocomplete="off" [formField]="openForm.priorityReason" />
            <mat-hint>Solo si es distinta de la propuesta.</mat-hint>
            @for (error of openForm.priorityReason().errors(); track error.kind) {
              <mat-error>{{ error.message }}</mat-error>
            }
          </mat-form-field>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button matButton type="button" [disabled]="busy()" (click)="unsaved.cancel()">
          Cancelar
        </button>
        <button matButton="filled" type="submit" [disabled]="busy() || converted() !== undefined">
          {{ busy() ? 'Abriendo…' : 'Abrir ticket' }}
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    @use '../../../../shared/ui/dialog-form';

    .fields {
      display: flex;
      flex-direction: column;
      gap: var(--sarc-space-3);
      min-width: min(520px, 80vw);
    }

    .summary {
      display: grid;
      gap: var(--sarc-space-2);
      margin: 0;

      div {
        display: grid;
        gap: var(--sarc-space-1);
      }

      dt {
        color: var(--mat-sys-on-surface-variant);
        font: var(--mat-sys-label-medium);
      }

      dd {
        margin: 0;
        overflow-wrap: anywhere;
      }
    }

    .duplicate {
      padding: var(--sarc-space-3);
      border-radius: var(--sarc-radius-md);
      background: var(--mat-sys-secondary-container);
      color: var(--mat-sys-on-secondary-container);

      h3,
      p {
        margin: 0 0 var(--sarc-space-2);
      }

      ul {
        margin: 0 0 var(--sarc-space-2);
        padding-inline-start: var(--sarc-space-4);
      }

      a {
        color: inherit;
      }
    }
  `,
})
export class OpenTicketDialog {
  protected readonly data = inject<OpenTicketData>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<OpenTicketDialog, string>>(MatDialogRef);
  protected readonly unsaved = guardUnsavedChanges(() => this.openForm().dirty());

  /** Se repite en los reintentos: un envío repetido devuelve el mismo ticket y no consume otro número. */
  private readonly clientRequestId = crypto.randomUUID();
  private readonly proposedT0 = localInput(this.data.summary.reportedAt);

  protected readonly reportedText = formatInstant(this.data.summary.reportedAt);
  protected readonly priorities = Object.keys(PRIORITY_LABELS) as Priority[];
  protected readonly priorityLabels = PRIORITY_LABELS;

  protected readonly model = signal<OpenValue>({
    t0: this.proposedT0,
    t0Reason: '',
    priority: '',
    priorityReason: '',
    overrideReason: '',
  });
  protected readonly errorMessage = signal<string | undefined>(undefined);
  protected readonly busy = signal(false);
  /** Tickets abiertos del mismo elemento: piden un motivo para abrir otro (010 FR-016). */
  protected readonly matches = signal<readonly OpenMatchResponse[]>([]);
  /** Otra solicitud ya abrió el ticket: se muestra cuál es. */
  protected readonly converted = signal<{ id: string; code: string } | undefined>(undefined);

  protected readonly t0Changed = computed(() => this.model().t0 !== this.proposedT0);

  protected readonly openForm = form(this.model, (path) => {
    required(path.t0, { message: 'Indique T0' });
    required(path.t0Reason, {
      when: ({ valueOf }) => valueOf(path.t0) !== this.proposedT0,
      message: 'Indique el motivo del cambio de T0',
    });
    maxLength(path.t0Reason, 300, { message: 'Máximo 300 caracteres' });
    required(path.priorityReason, {
      when: ({ valueOf }) => valueOf(path.priority) !== '',
      message: 'Indique el motivo de la prioridad',
    });
    maxLength(path.priorityReason, 500, { message: 'Máximo 500 caracteres' });
    required(path.overrideReason, {
      when: () => this.matches().length > 0,
      message: 'Indique por qué abre otro ticket',
    });
    maxLength(path.overrideReason, 300, { message: 'Máximo 300 caracteres' });
  });

  /** Solo lo que el analista cambió; sin cambios, el servidor usa la hora del aviso y la prioridad propuesta. */
  private input(): OpenTicketInput {
    const value = this.model();
    const t0 = this.t0Changed() ? operatingInstant(value.t0) : null;
    return {
      clientRequestId: this.clientRequestId,
      t0: t0 ?? undefined,
      t0Reason: t0 === null ? undefined : value.t0Reason.trim(),
      priority: value.priority === '' ? undefined : value.priority,
      priorityReason: value.priority === '' ? undefined : value.priorityReason.trim(),
      duplicateOverrideReason: this.matches().length > 0 ? value.overrideReason.trim() : undefined,
    };
  }

  protected onSubmit(event: Event): void {
    event.preventDefault();
    void submit(this.openForm, async () => {
      this.busy.set(true);
      this.errorMessage.set(undefined);
      try {
        this.dialogRef.close(await this.data.open(this.input()));
      } catch (error) {
        this.explain(error);
      } finally {
        this.busy.set(false);
      }
    });
  }

  private explain(error: unknown): void {
    const problem = toProblem(error);
    if (problem.code === ALREADY_CONVERTED) {
      const id = problem.properties['ticketId'];
      const code = problem.properties['ticketCode'];
      if (typeof id === 'string' && typeof code === 'string') {
        this.converted.set({ id, code });
        return;
      }
    }
    if (problem.code === OPEN_DUPLICATE) {
      const open = problem.properties['openTickets'];
      if (Array.isArray(open)) this.matches.set(open as OpenMatchResponse[]);
    }
    this.errorMessage.set(problem.detail);
  }
}
