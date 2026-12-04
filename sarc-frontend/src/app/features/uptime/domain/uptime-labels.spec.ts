import { PERIOD_TYPE_LABELS, WEEKLY_LABELS } from './uptime-labels';

describe('uptime-labels', () => {
  it('ningún período ni rótulo dice «provisional» (CC-PRD-012)', () => {
    const texts = [...Object.values(PERIOD_TYPE_LABELS), ...Object.values(WEEKLY_LABELS)];

    expect(texts.filter((text) => /provisional/i.test(text))).toEqual([]);
    expect(PERIOD_TYPE_LABELS.ROLLING_7D).toBe('Últimos 7 días');
    expect(WEEKLY_LABELS.captureWindow).toBe('Ventana de captura');
  });
});
