import { inject, Service, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import {
  CorrectTicketlessRequest,
  OpenTicketFromTicketlessRequest,
  TicketlessDetailResponse,
} from '../../../core/api/generated';
import { toProblem } from '../../../core/http/problem';
import { IncidentsApi } from '../data-access/incidents-api';

/** Cambios de una corrección: el elemento afectado no se corrige (FR-114). */
export type TicketlessChanges = CorrectTicketlessRequest['changes'];

/** Lo que el analista decide al abrir el ticket; sin T0 ni prioridad, el servidor usa la hora del aviso y la propuesta. */
export interface OpenTicketInput {
  readonly clientRequestId: string;
  readonly priority?: OpenTicketFromTicketlessRequest['priority'];
  readonly priorityReason?: string;
  readonly t0?: string;
  readonly t0Reason?: string;
  readonly duplicateOverrideReason?: string;
}

/** Código del 409 cuando otra persona guardó la incidencia después de que se cargó el detalle. */
const VERSION_CONFLICT = 'TICKETLESS_VERSION_CONFLICT';

/**
 * Detalle de una incidencia sin ticket y sus acciones: corregir con justificación, anular con motivo y agregar
 * evidencias. Cada escritura envía la versión que leyó el cliente y reemplaza el detalle con la respuesta; si otra
 * persona guardó antes, ofrece recargar en vez de sobrescribir.
 */
@Service({ autoProvided: false })
export class TicketlessDetailFacade {
  private readonly api = inject(IncidentsApi);
  private request = 0;
  private id = '';

  readonly detail = signal<TicketlessDetailResponse | undefined>(undefined);
  readonly loading = signal(false);
  /** No hay detalle que mostrar: no cargó nunca, o la incidencia no existe. */
  readonly failed = signal(false);
  readonly notFound = signal(false);
  readonly errorMessage = signal('');
  /** Otra persona modificó la incidencia: la pantalla ofrece recargar antes de seguir. */
  readonly conflict = signal(false);

  /** Muestra otra incidencia y la carga. */
  async open(id: string): Promise<void> {
    this.id = id;
    this.detail.set(undefined);
    this.failed.set(false);
    this.notFound.set(false);
    this.conflict.set(false);
    await this.reload();
  }

  async reload(): Promise<void> {
    if (this.id === '') return;
    const current = ++this.request;
    this.loading.set(true);
    try {
      const detail = await firstValueFrom(this.api.ticketlessDetail(this.id));
      if (current !== this.request) return;
      this.detail.set(detail);
      this.failed.set(false);
      this.conflict.set(false);
      this.errorMessage.set('');
    } catch (error) {
      if (current !== this.request) return;
      const problem = toProblem(error);
      if (this.detail() === undefined) {
        this.failed.set(true);
        this.notFound.set(problem.status === 404);
      }
      this.errorMessage.set(problem.detail);
    } finally {
      if (current === this.request) this.loading.set(false);
    }
  }

  /** Corrige datos con justificación; lo que falle vuelve al diálogo para que conserve lo digitado. */
  async correct(justification: string, changes: TicketlessChanges): Promise<void> {
    const detail = this.requireDetail();
    await this.write(() =>
      firstValueFrom(
        this.api.correctTicketless(detail.id, { version: detail.version, justification, changes }),
      ),
    );
  }

  async annul(reason: string): Promise<void> {
    const detail = this.requireDetail();
    await this.write(() =>
      firstValueFrom(this.api.annulTicketless(detail.id, { version: detail.version, reason })),
    );
  }

  async addEvidence(file: File, description?: string): Promise<void> {
    const detail = this.requireDetail();
    await this.write(() =>
      firstValueFrom(this.api.uploadTicketlessEvidence(detail.id, file, description)),
    );
  }

  /**
   * Abre el ticket de esta incidencia con la versión que se leyó y devuelve el id del ticket. Si otra persona guardó
   * antes se ofrece recargar; los demás errores vuelven al diálogo, que conserva lo digitado.
   */
  async openTicket(input: OpenTicketInput): Promise<string> {
    const detail = this.requireDetail();
    try {
      const ticket = await firstValueFrom(
        this.api.openTicketFromTicketless(detail.id, { ...input, version: detail.version }),
      );
      return ticket.summary.id;
    } catch (error) {
      if (toProblem(error).code === VERSION_CONFLICT) this.conflict.set(true);
      throw error;
    }
  }

  private requireDetail(): TicketlessDetailResponse {
    const detail = this.detail();
    if (detail === undefined) throw new Error('La incidencia no está cargada');
    return detail;
  }

  private async write(call: () => Promise<TicketlessDetailResponse>): Promise<void> {
    try {
      this.detail.set(await call());
      this.conflict.set(false);
    } catch (error) {
      if (toProblem(error).code === VERSION_CONFLICT) this.conflict.set(true);
      throw error;
    }
  }
}
