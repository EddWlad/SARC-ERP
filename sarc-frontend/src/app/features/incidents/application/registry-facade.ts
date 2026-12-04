import { computed, inject, Service, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { MessageResponse, RegistryItem } from '../../../core/api/generated';
import { refreshWhileVisible, RefreshStatus } from '../../../core/http/auto-refresh';
import { toProblem } from '../../../core/http/problem';
import { IncidentsApi, RegistryQuery } from '../data-access/incidents-api';
import { MessageOptions } from '../domain/incident-message';

/** Campos por los que se ordena el Registro. El elemento afectado no se ordena. */
export type RegistrySortField =
  | 'REPORTED_AT'
  | 'CODE'
  | 'STATE'
  | 'TYPE'
  | 'NETWORK'
  | 'PRIORITY'
  | 'RESPONSIBLE'
  | 'LAST_ACTIVITY';

/** Que casos lista el Registro: todos, solo con ticket o solo sin ticket (FR-108). */
export type RegistryRecord = 'ALL' | 'TICKET' | 'TICKETLESS';

export const REGISTRY_PAGE_SIZE = 20;

type FilterName = 'state' | 'elementClass' | 'incidentType' | 'priority' | 'network' | 'condition';
const FILTERS: readonly FilterName[] = [
  'state',
  'elementClass',
  'incidentType',
  'priority',
  'network',
  'condition',
];

/**
 * El «Registro» unificado de tickets e incidencias sin ticket: filtro «Todas / Con ticket / Sin ticket», busqueda,
 * filtros, orden y pagina (FR-108 a FR-110). Se actualiza solo mientras la pantalla esta a la vista y, si una
 * actualizacion falla, conserva lo que ya mostraba y avisa.
 */
@Service({ autoProvided: false })
export class RegistryFacade {
  private readonly api = inject(IncidentsApi);
  private request = 0;

  readonly record = signal<RegistryRecord>('ALL');
  readonly search = signal('');
  readonly state = signal('');
  readonly elementClass = signal('');
  readonly incidentType = signal('');
  readonly priority = signal('');
  readonly network = signal('');
  readonly condition = signal('');
  readonly sortField = signal<RegistrySortField>('REPORTED_AT');
  readonly sortDescending = signal(true);
  readonly page = signal(0);

  readonly items = signal<readonly RegistryItem[]>([]);
  readonly total = signal(0);
  /** Aviso del servidor: `TICKET_BEFORE_START` o que un filtro deja fuera las incidencias sin ticket. */
  readonly notice = signal<string | null>(null);
  readonly loading = signal(false);
  /** La primera carga fallo: no hay nada que mostrar. */
  readonly failed = signal(false);
  /** Una actualizacion fallo, pero se sigue mostrando la anterior. */
  readonly refreshFailed = signal(false);
  readonly errorMessage = signal('');
  readonly refresh = new RefreshStatus();

  private loaded = false;

  readonly hasFilters = computed(
    () =>
      this.search() !== '' ||
      this.state() !== '' ||
      this.elementClass() !== '' ||
      this.incidentType() !== '' ||
      this.priority() !== '' ||
      this.network() !== '' ||
      this.condition() !== '',
  );

  constructor() {
    refreshWhileVisible(() => void this.load());
  }

  /** El mensaje para WhatsApp de un ticket de la lista; solo lectura (FR-059). */
  message(id: string, options: MessageOptions): Promise<MessageResponse> {
    return firstValueFrom(this.api.ticketMessage(id, options));
  }

  async load(): Promise<void> {
    const request = ++this.request;
    this.loading.set(true);
    try {
      const page = await firstValueFrom(this.api.registry(this.query()));
      // Una respuesta tardia de una consulta anterior no pisa la actual.
      if (request !== this.request) return;
      this.items.set(page.items);
      this.total.set(page.totalElements);
      this.notice.set(page.notice ?? null);
      this.failed.set(false);
      this.refreshFailed.set(false);
      this.errorMessage.set('');
      this.loaded = true;
      this.refresh.markSuccess();
    } catch (error) {
      if (request !== this.request) return;
      this.errorMessage.set(toProblem(error).detail);
      this.refresh.markFailure(error);
      if (this.loaded) {
        this.refreshFailed.set(true);
      } else {
        this.failed.set(true);
      }
    } finally {
      if (request === this.request) this.loading.set(false);
    }
  }

  private query(): RegistryQuery {
    return {
      record: this.record(),
      search: this.search().trim(),
      state: this.state(),
      elementClass: this.elementClass(),
      incidentType: this.incidentType(),
      priority: this.priority(),
      network: this.network(),
      condition: this.condition(),
      sort: this.sortField(),
      direction: this.sortDescending() ? 'DESC' : 'ASC',
      page: this.page(),
      size: REGISTRY_PAGE_SIZE,
    };
  }

  /** Cambia entre todas, con ticket y sin ticket; vuelve a la primera pagina. */
  showRecord(record: RegistryRecord): void {
    if (this.record() === record) return;
    this.record.set(record);
    // Un filtro que la nueva vista no ofrece no se puede ver ni cambiar: se quita para no dejar la lista vacia.
    const ticketStates = ['OPEN', 'CLOSED'];
    if (
      this.state() !== '' &&
      record !== 'ALL' &&
      ticketStates.includes(this.state()) !== (record === 'TICKET')
    ) {
      this.state.set('');
    }
    if (record === 'TICKETLESS') {
      this.priority.set('');
      this.condition.set('');
    }
    this.page.set(0);
    void this.load();
  }

  /** Cambia un filtro, vuelve a la primera pagina y consulta. */
  filter(name: FilterName, value: string): void {
    this[name].set(value);
    this.page.set(0);
    void this.load();
  }

  searchFor(text: string): void {
    this.search.set(text);
    this.page.set(0);
    void this.load();
  }

  /** Quita busqueda y filtros; «Todas / Con ticket / Sin ticket» es una vista y se queda. */
  clearFilters(): void {
    for (const name of FILTERS) {
      this[name].set('');
    }
    this.search.set('');
    this.page.set(0);
    void this.load();
  }

  /** Ordena por un campo: el mismo campo invierte la direccion; otro empieza ascendente (las fechas, descendente). */
  sortBy(field: RegistrySortField): void {
    if (this.sortField() === field) {
      this.sortDescending.update((value) => !value);
    } else {
      this.sortField.set(field);
      this.sortDescending.set(field === 'REPORTED_AT' || field === 'LAST_ACTIVITY');
    }
    this.page.set(0);
    void this.load();
  }

  goToPage(page: number): void {
    this.page.set(page);
    void this.load();
  }
}
