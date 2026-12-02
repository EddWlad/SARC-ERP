# Revisión de código y de seguridad acotada (Feature 014)

**Fecha**: 2026-12-02 · **Alcance**: los servicios, controladores y adaptadores nuevos de Consumo e Inventario (protección del período, revisión física, linaje de lotes, pausa de escritura, asociaciones por portal), V023 y la interfaz de lotes. Revisión dirigida a los riesgos de la feature, no una auditoría exhaustiva de las 59 modificaciones y 44 archivos nuevos.

## Comprobado y conforme

- **Autorización**: la cola, el detalle, la actualización y la decisión de revisión física, la vinculación masiva y las importaciones exigen `ADMINISTRADOR` o `ANALISTA` en el caso de uso (`@PreAuthorize`); alta, verificación y retiro de asociaciones por portal exigen los editores de Inventario. Las pruebas de contrato y de paridad confirman 403 para Gerente, Supervisor y Asistente. Todo endpoint nuevo queda autenticado por defecto y con CSRF.
- **Inyección SQL**: todas las consultas nativas y de `JdbcTemplate` nuevas usan parámetros posicionales; ninguna concatena valores del usuario.
- **Integridad del original**: `EnerlinkBatchOriginal` recupera el archivo privado y compara su SHA-256 con el del lote; si no coincide o no está disponible, bloquea con `ENERLINK_ORIGINAL_UNVERIFIED` sin escribir filas.
- **Privacidad**: ninguna respuesta de lote, historial o revisión incluye la referencia privada al original (`EnerlinkHistoricalParityTest`); los informes se sirven con `Cache-Control: no-store, private`.
- **Concurrencia**: bloqueos consultivos de ámbito de transacción, ordenados por familia y clave, con pruebas de dos conexiones, de cola larga por tramos y de reintento acotado (`EnerlinkPhysicalConcurrencyTest`, `AdvisoryLocksTest`).
- **Pausa**: `EnergyWritePause` falla cerrada (si no puede acreditar que el indicador no existe, pausa) y se comprueba en el servidor y en Nginx.
- **Auditoría**: cada decisión, vínculo, cambio de portal, evaluación y fallo de importación registra su evento dentro de la misma transacción.
- **Datos**: V023 es aditiva (nueva columna nullable, tablas, índices y restricciones) y no edita migraciones aplicadas; las comprobaciones de migraciones inmutables pasan.

## Observaciones (ninguna bloquea)

1. **Edición individual con coincidencia física**: se mantiene el rechazo (aporta cero y no cambia nada). Decidido el 2026-12-02: el mensaje nombra la sesión y el portal con los que coincide y las salidas (baja, corregir equipo o fechas, o importar la corrección para revisarla). Enviarla a la cola exigiría guardar la propuesta y queda fuera de esta entrega.
2. **Período protegido fijo en código** (`EnerlinkPeriodProtection.FROM` y `TO_EXCLUSIVE`): corresponde a la especificación (`[2026-07-01, 2026-12-02)`); cambiarlo exige código y publicación. Tras el 2 de diciembre de 2026 deja de afectar a lotes nuevos con fechas posteriores, pero sigue bloqueando lotes con fechas del intervalo.
3. **Estilo**: varios constructores y servicios nuevos agrupan varias sentencias en una línea; no afecta al comportamiento.
4. **`applied_rows` en un lote fallido** no se recalcula (se fija al completar): comportamiento anterior a la feature, visible en la ficha de un lote parcial.
5. **Sin pruebas propias** de combinar diferencias de mayúsculas, tildes y espacios entre portales (US3.7): la normalización es la de `ExternalKey`, cubierta por las pruebas existentes.
