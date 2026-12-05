import { axeViolations } from './axe';

describe('axeViolations', () => {
  it('informa un botón sin nombre y un campo sin etiqueta', async () => {
    const root = document.createElement('div');
    root.innerHTML = '<button type="button"></button><input type="text" />';
    document.body.appendChild(root);

    const violations = await axeViolations(root);

    expect(violations.some((line) => line.startsWith('button-name'))).toBe(true);
    expect(violations.some((line) => line.startsWith('label'))).toBe(true);
    root.remove();
  });
});
