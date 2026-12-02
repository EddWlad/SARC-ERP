# Ensayo aislado de pausa y recuperación

**Estado: parcial.** La pausa de escrituras se ensayó en PostgreSQL desechable y en un contenedor Nginx local; el ensayo completo de cambio de versión y comparación posterior sigue pendiente.

- `EnerlinkWritePauseTest` comprobó que se rechazan escrituras mientras las lecturas siguen disponibles, que una pausa durante un tramo revierte ese tramo y que al retirar la pausa el reintento conserva lo ya confirmado.
- `deploy/tests/nginx-energy-pause.ps1` comprobó respuestas 503 para confirmación, reintento, vínculo y decisión, respuestas 200 para lecturas y otras rutas, y persistencia de la pausa tras reiniciar el contenedor.
- La comparación sintética de actualización de datos se registra en [paridad aislada](paridad-aislada.md). Falta ensayar la recuperación de la versión anterior con el manifiesto de publicación y comparar de nuevo dashboard e informes con los mismos permisos, filtros y corte, preservando todas las cargas válidas.

En una reversión real, mantener la pausa mientras la versión anterior carezca de las protecciones de la Feature 014; preservar la base y las cargas válidas, y seguir [recuperar.md](../../../docs/operacion/recuperar.md). No se ejecutó ninguna reversión de producción.
