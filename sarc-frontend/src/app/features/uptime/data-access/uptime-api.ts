import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';

import {
  BatchValidationRequest,
  BatchValidationResult,
  ClassificationResponse,
  ClassifyRequest,
  CorrectMeasurementRequest,
  GridRowResponse,
  JustifiedVersionRequest,
  MeasurementDetailResponse,
  MeasurementHistoryResponse,
  MeasurementResponse,
  PageResultConnectorResultResponse,
  PageResultEquipmentResultResponse,
  PageResultExclusionResponse,
  PageResultMeasurementDetailResponse,
  ParsedBlockResponse,
  RecognitionPreview,
  RecognitionRun,
  RegisterMeasurementRequest,
  ScopeConnectorResponse,
  UptimeSummaryResponse,
  WeeklyBatchDecision,
  WeeklyBatchResponse,
  WeeklyCasesResponse,
  WeeklySingleDecision,
  WeeksResponse,
  ValidateMeasurementRequest,
} from '../../../core/api/generated';
import { API_BASE } from '../../../core/http/api';
import { ReportFormat } from '../../../shared/reports/report-format';
import { MeasurementQueue, PeriodType } from '../domain/uptime-labels';

/** Filtros de la lista de casos semanales (FR-123); los vacios no se envian. */
export interface WeeklyCasesQuery {
  readonly reason?: string;
  readonly samePercent?: boolean;
  readonly page?: number;
  readonly size?: number;
}

export interface GridQuery {
  readonly periodStart?: string;
  readonly periodEnd?: string;
  readonly referenceWeek?: string;
  readonly network?: string;
  readonly type?: string;
  readonly equipmentId?: string;
  readonly showInactive?: boolean;
}

export interface MeasurementQuery {
  readonly queue?: MeasurementQueue;
  readonly connectorId?: string;
  readonly equipmentId?: string;
  readonly page?: number;
  readonly size?: number;
}

/** Filtros comunes de indicadores. `to` es exclusivo; sin `periodKind` aplica la apertura. */
export interface UptimeFilters {
  readonly periodKind?: 'OFFICIAL' | 'PROVISIONAL';
  readonly referenceWeek?: string;
  readonly temporalSection?: 'KNOWN_RANGE' | 'REFERENCE_WEEK';
  readonly periodType?: PeriodType;
  readonly from?: string;
  readonly to?: string;
  readonly network?: string;
  readonly type?: string;
  readonly brand?: string;
  readonly equipmentId?: string;
  readonly connectorId?: string;
}

/** Acceso HTTP a `/api/v1/uptime`. */
@Service()
export class UptimeApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${API_BASE}/uptime`;

  transition(items: readonly { id: string; version: number }[], key: string) {
    return this.http.post<import('../../../core/api/generated').TemporalTransitionWorkResponse>(
      this.baseUrl + '/measurements/temporal-transition',
      { items },
      { headers: { 'Idempotency-Key': key } },
    );
  }
  transitionWork(id: string, page = 0) {
    return this.http.get<import('../../../core/api/generated').TemporalTransitionWorkResponse>(
      this.baseUrl + '/measurements/temporal-transition/' + id,
      { params: { page, size: 20 } },
    );
  }
  retryTransition(id: string, version: number) {
    return this.http.post<import('../../../core/api/generated').TemporalTransitionWorkResponse>(
      this.baseUrl + '/measurements/temporal-transition/' + id + '/retry',
      { version },
    );
  }
  classifyTemporal(
    id: string,
    request: import('../../../core/api/generated').TemporalClassificationRequest,
  ) {
    return this.http.post<MeasurementDetailResponse>(
      this.baseUrl + '/measurements/' + id + '/temporal-classification',
      request,
    );
  }

  grid(query: GridQuery) {
    return this.http.get<GridRowResponse[]>(`${this.baseUrl}/grid`, { params: { ...query } });
  }

  register(request: RegisterMeasurementRequest) {
    return this.http.post<MeasurementResponse>(`${this.baseUrl}/measurements`, request);
  }

  /** Reporte corporativo con el mismo filtro del tablero; la respuesta completa trae el nombre. */
  downloadReport(format: ReportFormat, filters: UptimeFilters) {
    return this.http.get(`${this.baseUrl}/report`, {
      params: { ...filterParams(filters), format },
      observe: 'response',
      responseType: 'blob',
    });
  }

  parseBlock(text: string) {
    return this.http.post<ParsedBlockResponse>(`${this.baseUrl}/measurements/parse`, { text });
  }

  correct(id: string, request: CorrectMeasurementRequest) {
    return this.http.post<MeasurementResponse>(
      `${this.baseUrl}/measurements/${id}/corrections`,
      request,
    );
  }

  classify(request: ClassifyRequest) {
    return this.http.post<ClassificationResponse[]>(
      `${this.baseUrl}/measurements/classifications`,
      request,
    );
  }

  validate(id: string, request: ValidateMeasurementRequest) {
    return this.http.post<MeasurementResponse>(
      `${this.baseUrl}/measurements/${id}/validate`,
      request,
    );
  }

  validateBatch(request: BatchValidationRequest) {
    return this.http.post<BatchValidationResult>(
      `${this.baseUrl}/measurements/validation`,
      request,
    );
  }

  exclude(id: string, request: JustifiedVersionRequest) {
    return this.http.post<MeasurementResponse>(
      `${this.baseUrl}/measurements/${id}/exclude`,
      request,
    );
  }

  restore(id: string, request: JustifiedVersionRequest) {
    return this.http.post<MeasurementResponse>(
      `${this.baseUrl}/measurements/${id}/restore`,
      request,
    );
  }

  search(query: MeasurementQuery) {
    return this.http.get<PageResultMeasurementDetailResponse>(`${this.baseUrl}/measurements`, {
      params: { ...query },
    });
  }

  detail(id: string) {
    return this.http.get<MeasurementDetailResponse>(`${this.baseUrl}/measurements/${id}`);
  }

  /** Semanas del selector compacto: con datos para los filtros (tablero) o las últimas cerradas (captura). */
  weeks(purpose: 'DASHBOARD' | 'CAPTURE', filters: UptimeFilters = {}) {
    return this.http.get<WeeksResponse>(`${this.baseUrl}/weeks`, {
      params: { ...filterParams(filters), purpose },
    });
  }

  /** Casos semanales por revisar, antes y despues de aplicar el reconocimiento (Administrador y Analista). */
  weeklyCases(query: WeeklyCasesQuery) {
    return this.http.get<WeeklyCasesResponse>(`${this.baseUrl}/weekly-cases`, {
      params: Object.fromEntries(
        Object.entries(query).filter(([, value]) => value !== undefined && value !== ''),
      ) as Record<string, string | number | boolean>,
    });
  }

  decideWeekly(body: WeeklySingleDecision) {
    return this.http.post<void>(`${this.baseUrl}/weekly-cases/decisions`, body);
  }

  decideWeeklyBatch(body: WeeklyBatchDecision) {
    return this.http.post<WeeklyBatchResponse>(
      `${this.baseUrl}/weekly-cases/decisions/batch`,
      body,
    );
  }

  /** Simulacion del reconocimiento: no escribe nada (solo Administrador). */
  recognitionPreview() {
    return this.http.get<RecognitionPreview>(`${this.baseUrl}/weekly-official/recognition/preview`);
  }

  /** La ejecucion que gobierna el panel; `null` si nunca hubo una (204). */
  currentRecognition() {
    return this.http.get<RecognitionRun | null>(
      `${this.baseUrl}/weekly-official/recognition/current`,
    );
  }

  recognitionRun(runId: string) {
    return this.http.get<RecognitionRun>(`${this.baseUrl}/weekly-official/recognition/${runId}`);
  }

  /** Aplica el reconocimiento; la misma clave devuelve la misma ejecucion. */
  applyRecognition(key: string) {
    return this.http.post<RecognitionRun>(`${this.baseUrl}/weekly-official/recognition`, null, {
      headers: { 'Idempotency-Key': key },
    });
  }

  retryRecognition(runId: string) {
    return this.http.post<RecognitionRun>(
      `${this.baseUrl}/weekly-official/recognition/${runId}/retry`,
      null,
    );
  }

  revokeRecognition(runId: string, reason: string) {
    return this.http.post<RecognitionRun>(
      `${this.baseUrl}/weekly-official/recognition/${runId}/revoke`,
      { reason },
    );
  }

  summary(filters: UptimeFilters) {
    return this.http.get<UptimeSummaryResponse>(`${this.baseUrl}/summary`, {
      params: { ...filterParams(filters) },
    });
  }

  connectorResults(filters: UptimeFilters, page: number, size: number) {
    return this.http.get<PageResultConnectorResultResponse>(`${this.baseUrl}/results/connectors`, {
      params: { ...filterParams(filters), page, size },
    });
  }

  equipmentResults(filters: UptimeFilters, page: number, size: number) {
    return this.http.get<PageResultEquipmentResultResponse>(`${this.baseUrl}/results/equipment`, {
      params: { ...filterParams(filters), page, size },
    });
  }

  exclusionResults(filters: UptimeFilters, page: number, size: number) {
    return this.http.get<PageResultExclusionResponse>(`${this.baseUrl}/results/exclusions`, {
      params: { ...filterParams(filters), page, size },
    });
  }

  scope(q: string) {
    return this.http.get<ScopeConnectorResponse[]>(`${this.baseUrl}/scope/connectors`, {
      params: q ? { q } : {},
    });
  }

  revisions(id: string) {
    return this.http.get<MeasurementHistoryResponse>(
      `${this.baseUrl}/measurements/${id}/revisions`,
    );
  }
}

function filterParams(filters: UptimeFilters): Record<string, string> {
  return Object.fromEntries(
    Object.entries(filters).filter((entry): entry is [string, string] => entry[1] != null),
  );
}
