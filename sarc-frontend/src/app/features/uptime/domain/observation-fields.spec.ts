import { ObservationDetailResponse } from '../../../core/api/generated';
import { blockingDetails, fieldError } from './observation-fields';

const zero: ObservationDetailResponse = {
  code: 'ZERO_PERCENT_WITH_UPTIME_STATES',
  validatable: false,
  field: 'availableMinutes',
  entered: '720',
  expected: '0',
  message: 'Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h',
};
const mismatch: ObservationDetailResponse = {
  code: 'PERCENT_MISMATCH',
  validatable: true,
  field: 'reportedPercent',
  entered: '50',
  expected: '99.21',
  message: 'El porcentaje no coincide con los tiempos',
};

describe('observation-fields', () => {
  it('solo bloquean las observaciones que impiden validar', () => {
    expect(blockingDetails([zero, mismatch])).toEqual([zero]);
    expect(blockingDetails(undefined)).toEqual([]);
  });

  it('muestra el error mientras el campo conserve el valor observado', () => {
    expect(fieldError([zero], 'availableMinutes', '720')).toBe(zero.message);
    expect(fieldError([zero], 'availableMinutes', '720,0')).toBe(zero.message);
  });

  it('el error desaparece al cambiar el valor o en otro campo', () => {
    expect(fieldError([zero], 'availableMinutes', '0')).toBeUndefined();
    expect(fieldError([zero], 'availableMinutes', '')).toBeUndefined();
    expect(fieldError([zero], 'offlineMinutes', '720')).toBeUndefined();
  });
});
