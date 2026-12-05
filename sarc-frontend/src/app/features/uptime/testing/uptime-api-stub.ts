import { Provider } from '@angular/core';

import { UptimeApi } from '../data-access/uptime-api';

/** Sustituye el acceso a datos de Uptime en las pruebas de vista, que no pueden importarlo (capas). */
export function provideUptimeApiStub(stub: object): Provider {
  return { provide: UptimeApi, useValue: stub };
}
