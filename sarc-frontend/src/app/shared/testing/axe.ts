import axe from 'axe-core';

/** Etiquetas WCAG que debe cumplir la interfaz (AA hasta 2.2). */
const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'];

/**
 * Violaciones de axe-core dentro de `root`, una línea por regla con sus nodos.
 * El contraste no se mide aquí: jsdom no calcula colores; se revisa en el navegador.
 */
export async function axeViolations(root: Element): Promise<string[]> {
  const result = await axe.run(root, {
    runOnly: { type: 'tag', values: WCAG_TAGS },
    rules: { 'color-contrast': { enabled: false } },
    resultTypes: ['violations'],
  });
  return result.violations.map(
    (violation) =>
      `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`,
  );
}
