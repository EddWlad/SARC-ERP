import { HttpErrorResponse } from '@angular/common/http';
import { describe, expect, it, vi } from 'vitest';

import {
  alertText,
  errors,
  hasField,
  openDialog,
  submitDialog,
  typeInto,
} from '../../testing/dialog-fixtures';
import { OpenTicketDialog } from './open-ticket-dialog';
import { axeViolations } from '../../../../shared/testing/axe';

const SUMMARY = {
  elementLabel: 'EST-SINT-01 / Conector 2',
  incidentTypeLabel: 'Conector retenido en el vehículo',
  description: 'Conector no se liberaba',
  reportedAt: '2026-11-30T14:12:00Z',
  stateLabel: 'Sin ticket · Resuelta',
};

function data(open = vi.fn().mockResolvedValue('t-9')) {
  return { summary: SUMMARY, open };
}

function problem(status: number, code: string, detail: string, extra: object = {}) {
  return new HttpErrorResponse({ status, error: { code, detail, ...extra } });
}

describe('OpenTicketDialog', () => {
  it('muestra el resumen de solo lectura y propone la hora del aviso como T0', async () => {
    const harness = await openDialog(OpenTicketDialog, data());

    const text = harness.element.textContent?.replace(/\s+/g, ' ') ?? '';
    expect(text).toContain('EST-SINT-01 / Conector 2');
    expect(text).toContain('Conector no se liberaba');
    expect(text).toContain('Sin ticket · Resuelta');
    expect(text).toContain('Propuesto: la hora del aviso');
    expect(hasField(harness.element, 'Motivo del cambio de T0')).toBe(false);
    expect(hasField(harness.element, 'Motivo de la prioridad')).toBe(false);
  });

  it('sin cambios abre el ticket con la hora del aviso y la prioridad propuesta', async () => {
    const open = vi.fn().mockResolvedValue('t-9');
    const harness = await openDialog(OpenTicketDialog, data(open));

    await submitDialog(harness);

    expect(open).toHaveBeenCalledTimes(1);
    const input = open.mock.calls[0][0];
    expect(input.clientRequestId).toMatch(/^[0-9a-f-]{36}$/);
    expect(input.t0).toBeUndefined();
    expect(input.priority).toBeUndefined();
    expect(input.duplicateOverrideReason).toBeUndefined();
    expect(harness.close).toHaveBeenCalledWith('t-9');
  });

  it('cambiar T0 exige su motivo y se envía con él', async () => {
    const open = vi.fn().mockResolvedValue('t-9');
    const harness = await openDialog(OpenTicketDialog, data(open));

    typeInto(harness.element, 'T0', '2026-11-30T09:05');
    harness.fixture.detectChanges();
    expect(hasField(harness.element, 'Motivo del cambio de T0')).toBe(true);
    await submitDialog(harness);
    expect(open).not.toHaveBeenCalled();
    expect(errors(harness.element)).toContain('Indique el motivo del cambio de T0');

    typeInto(harness.element, 'Motivo del cambio de T0', ' El chat se leyó después ');
    await submitDialog(harness);

    const input = open.mock.calls[0][0];
    expect(input.t0).toBe('2026-11-30T14:05:00.000Z');
    expect(input.t0Reason).toBe('El chat se leyó después');
  });

  it('un error del servidor se muestra, no cierra el diálogo y el reintento repite la misma clave', async () => {
    const open = vi
      .fn()
      .mockRejectedValueOnce(
        problem(409, 'TICKET_NUMBERING_NOT_CONFIGURED', 'Configure la numeración de tickets'),
      )
      .mockResolvedValueOnce('t-9');
    const harness = await openDialog(OpenTicketDialog, data(open));

    await submitDialog(harness);
    expect(alertText(harness.element)).toContain('Configure la numeración');
    expect(harness.close).not.toHaveBeenCalled();

    await submitDialog(harness);
    expect(open.mock.calls[1][0].clientRequestId).toBe(open.mock.calls[0][0].clientRequestId);
    expect(harness.close).toHaveBeenCalledWith('t-9');
  });

  it('un ticket abierto del mismo elemento muestra el aviso y pide el motivo para abrir otro', async () => {
    const open = vi
      .fn()
      .mockRejectedValueOnce(
        problem(409, 'TICKET_OPEN_DUPLICATE', 'Ya hay tickets abiertos', {
          openTickets: [
            { id: 'o-1', code: 'TICKET-9001', incidentTypeLabel: 'Desconexión', priority: 'HIGH' },
          ],
        }),
      )
      .mockResolvedValueOnce('t-9');
    const harness = await openDialog(OpenTicketDialog, data(open));

    await submitDialog(harness);
    harness.fixture.detectChanges();

    expect(harness.element.textContent).toContain('Ya hay tickets abiertos para este elemento');
    expect(harness.element.textContent).toContain('TICKET-9001');
    expect(hasField(harness.element, 'Motivo para abrir otro ticket')).toBe(true);

    await submitDialog(harness);
    expect(errors(harness.element)).toContain('Indique por qué abre otro ticket');

    typeInto(harness.element, 'Motivo para abrir otro ticket', 'Es otra falla');
    await submitDialog(harness);
    expect(open.mock.calls[1][0].duplicateOverrideReason).toBe('Es otra falla');
    expect(harness.close).toHaveBeenCalledWith('t-9');
  });

  it('si otra solicitud ya abrió el ticket, dice cuál es con un enlace y no deja reintentar', async () => {
    const open = vi.fn().mockRejectedValue(
      problem(
        409,
        'TICKETLESS_ALREADY_CONVERTED',
        'Esta incidencia ya tiene el ticket TICKET-9005',
        {
          ticketId: 'tk-5',
          ticketCode: 'TICKET-9005',
        },
      ),
    );
    const harness = await openDialog(OpenTicketDialog, data(open));

    await submitDialog(harness);
    harness.fixture.detectChanges();

    const alert = harness.element.querySelector('[role="alert"]');
    expect(alert?.textContent?.replace(/\s+/g, ' ')).toContain(
      'Esta incidencia ya tiene el ticket TICKET-9005',
    );
    expect(alert?.querySelector('a')?.getAttribute('href')).toBe('/incidencias/tickets/tk-5');
    const submit = harness.element.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(submit.disabled).toBe(true);
  });

  it('sin violaciones de axe al abrir y tras un envío vacío (FR-163)', async () => {
    const harness = await openDialog(OpenTicketDialog, data());
    expect(await axeViolations(harness.element)).toEqual([]);

    await submitDialog(harness);

    expect(await axeViolations(harness.element)).toEqual([]);
  }, 30_000);
});
