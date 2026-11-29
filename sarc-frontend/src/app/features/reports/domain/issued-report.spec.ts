import { KIND_LABELS, kindLabel, REPORT_KINDS } from './issued-report';

describe('issued-report', () => {
  it('nombra el informe de Ventanas de intermitencia y lo ofrece entre los tipos', () => {
    expect(kindLabel('INTERMITTENCY_WINDOWS')).toBe('Ventanas de intermitencia');
    expect(REPORT_KINDS).toContain('INTERMITTENCY_WINDOWS');
    expect(KIND_LABELS.INTERMITTENCY).toBe('Intermitencias');
  });

  it('muestra tal cual un tipo desconocido', () => {
    expect(kindLabel('FUTURE_KIND')).toBe('FUTURE_KIND');
  });
});
