import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { RecognitionPreview, RecognitionRun } from '../../../core/api/generated';
import { toProblem } from '../../../core/http/problem';
import { UptimeApi } from '../data-access/uptime-api';

/** Cada cuanto se consulta el avance de una ejecucion en curso (ui-controls §8.1). */
export const PROGRESS_POLL_MS = 5000;

/** El estado del panel en texto: la ejecucion vigente o «Sin aplicar». */
export type PanelState =
  'NONE' | 'RUNNING' | 'INTERRUPTED' | 'FAILED_ERROR' | 'FAILED_CHECKSUM' | 'COMPLETED' | 'REVOKED';

/**
 * «Reconocimiento del historico» (solo Administrador, FR-126): simulacion, aplicacion con `Idempotency-Key` estable en
 * reintentos de red, avance, continuar y revertir. El estado inicial sale de `GET …/recognition/current`.
 */
@Injectable()
export class RecognitionFacade {
  private readonly api = inject(UptimeApi);
  private timer?: ReturnType<typeof setTimeout>;
  private destroyed = false;
  /** Se genera al pedir aplicar y se conserva hasta que la peticion termina: un reintento no crea otra ejecucion. */
  private applyKey?: string;

  readonly run = signal<RecognitionRun | null>(null);
  readonly preview = signal<RecognitionPreview | null>(null);
  readonly previewAt = signal<Date | null>(null);
  readonly previewing = signal(false);
  readonly previewFailed = signal(false);
  /** «Aplicar» solo se habilita despues de ver el resumen en esta sesion. */
  readonly previewSeen = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly loaded = signal(false);

  readonly state = computed<PanelState>(() => {
    const run = this.run();
    if (!run) return 'NONE';
    switch (run.status) {
      case 'QUEUED':
      case 'RUNNING':
        return 'RUNNING';
      case 'FAILED':
        return run.failureReason === 'CHECKSUM_CHANGED' ? 'FAILED_CHECKSUM' : 'FAILED_ERROR';
      default:
        return run.status;
    }
  });
  readonly inProgress = computed(() => this.state() === 'RUNNING');
  readonly canApply = computed(
    () =>
      (this.state() === 'NONE' || this.state() === 'REVOKED') &&
      this.previewSeen() &&
      !this.previewing() &&
      !this.busy(),
  );

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.destroyed = true;
      clearTimeout(this.timer);
    });
  }

  /** Al abrir la pantalla: la ejecucion que gobierna el panel (204 = «Sin aplicar»). */
  async loadCurrent(): Promise<void> {
    try {
      this.run.set((await firstValueFrom(this.api.currentRecognition())) ?? null);
      this.loaded.set(true);
      this.schedulePoll();
    } catch (error) {
      this.error.set(toProblem(error).detail);
    }
  }

  /** La simulacion puede tardar; mientras calcula, el resumen anterior sigue a la vista. */
  async viewSummary(): Promise<void> {
    if (this.previewing()) return;
    this.previewing.set(true);
    this.previewFailed.set(false);
    try {
      this.preview.set(await firstValueFrom(this.api.recognitionPreview()));
      this.previewAt.set(new Date());
      this.previewSeen.set(true);
    } catch {
      this.previewFailed.set(true);
    } finally {
      this.previewing.set(false);
    }
  }

  /** Devuelve si la ejecucion quedo aplicada. */
  async apply(): Promise<boolean> {
    if (!this.canApply()) return false;
    this.applyKey ??= crypto.randomUUID();
    return this.act(() => firstValueFrom(this.api.applyRecognition(this.applyKey as string)), true);
  }

  async retry(): Promise<boolean> {
    const run = this.run();
    if (!run) return false;
    return this.act(() => firstValueFrom(this.api.retryRecognition(run.runId)), false);
  }

  async revoke(reason: string): Promise<boolean> {
    const run = this.run();
    if (!run) return false;
    return this.act(() => firstValueFrom(this.api.revokeRecognition(run.runId, reason)), false);
  }

  private async act(call: () => Promise<RecognitionRun>, applying: boolean): Promise<boolean> {
    this.busy.set(true);
    this.error.set('');
    try {
      this.run.set(await call());
      if (applying) this.applyKey = undefined;
      this.schedulePoll();
      return true;
    } catch (error) {
      const problem = toProblem(error);
      this.error.set(problem.detail);
      // Un 409 trae el estado vigente: se recarga para que las acciones sean las correctas.
      if (problem.status === 409) {
        if (applying) this.applyKey = undefined;
        await this.loadCurrent();
      }
      return false;
    } finally {
      this.busy.set(false);
    }
  }

  /** Mientras corre, consulta el avance cada 5 s. */
  private schedulePoll(): void {
    clearTimeout(this.timer);
    if (this.destroyed || !this.inProgress()) return;
    this.timer = setTimeout(async () => {
      const run = this.run();
      if (!run || this.destroyed) return;
      try {
        this.run.set(await firstValueFrom(this.api.recognitionRun(run.runId)));
      } catch {
        /* El proximo ciclo lo reintenta; un fallo no borra el avance mostrado. */
      }
      this.schedulePoll();
    }, PROGRESS_POLL_MS);
  }
}
