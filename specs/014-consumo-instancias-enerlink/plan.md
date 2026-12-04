# Implementation Plan: Feature 014 — Importación de Consumo por instancia de Enerlink

**Branch**: `codex/014-consumo-instancias-enerlink` | **Date**: 2026-12-01 | **Spec**: [spec.md](spec.md)

**Input**: `specs/014-consumo-instancias-enerlink/spec.md`, con dos aclaraciones y 18 escenarios de aceptación. Base `b1400a2`, con el mismo código de producto que la versión publicada `2026.11.29-53-8deb205`. Entrega independiente de Feature 013.

## Summary

Consumo requiere una instancia explícita por lote Enerlink y reutiliza su clave por fuente, ámbito e ID. Inventario verifica el par activo–cargador por portal. Un control de coincidencia física protege las cifras al importar y al vincular pendientes, incluidas las sesiones heredadas sin instancia que coinciden con una sesión de instancia informada. El período protegido se controla sobre el original completo antes de escribir. La continuación de un lote previo usa el mismo original en un lote sucesor con nueva vista previa y preserva los resultados anteriores.

## Technical Context

| Aspecto | Decisión |
| --- | --- |
| Lenguaje y plataforma | Java 25, Spring Boot 4.1.1, Spring MVC/JPA, Angular 22.2.5 y TypeScript 6, Node 24, servidor Linux. |
| Persistencia y dependencias | PostgreSQL 18, Flyway, repositorios JPA, parser tabular y `FileStorage` privado. Reutilizar auditoría, permisos y versionado vigentes. |
| Validación | Maven Wrapper, JUnit, Testcontainers, ArchUnit, contrato OpenAPI y tipos generados, Vitest, fixture de navegador y archivos sintéticos. |
| Desempeño | Mantener tramos y límites vigentes. Agrupar consultas de identidades e indexar candidatas por equipo e instante. Medir preparación, aplicación, contención y migración sobre datos aislados de escala equivalente a las 33.324 sesiones históricas. |
| Restricciones | Importaciones Enerlink nuevas o continuidad de lotes previos. Preservar identificadores, vínculos, fechas, estados, kWh e historial. Conciliación masiva diferida. Activación condicionada a candidata compatible, comparación histórica y preparación de asociaciones. |

## Constitution Check

| Regla | Antes de diseño | Comprobación posterior |
| --- | --- | --- |
| I. Especificación previa | Spec validada y dos aclaraciones aprobadas. | Cada escenario y FR tiene trazabilidad al diseño y a un ensayo en [quickstart.md](quickstart.md). |
| II. Reglas de negocio explícitas | La spec fija identidad, coincidencia y rango. | Modelo y contratos documentan decisiones, controles de datos y estados. Alcance inscrito bajo RF-003. |
| III. Migraciones inmutables | Base hasta V022. | DDL aditivo con nuevo número disponible y preservación de archivos, datos y claves anteriores. Ensayo de actualización pendiente. |
| D05 y Feature 002 | Identidad normalizada y resolución única verificada. | Verificación explícita por portal con D05. El inventario heredado y los consumidores globales conservan su alcance. |
| D09 | Primera hoja del libro. | Parser y protección trabajan sobre la misma entrada. |
| D10–D11 | Energía revisable y redondeo por lectura. | La decisión física conserva aprobaciones de fuente y de energía. Los kWh se redondean a tres decimales con `HALF_UP` por lectura antes de comparar o sumar. |
| D12–D14 y Feature 009 | Informes, calendario operativo y atribución temporal vigentes. | Conservar nombres actuales en informes nuevos, copias archivadas, mes inicial y empates. La fecha declarada protege y el instante real compara. |

Resultado de diseño **conforme**. La comprobación en ejecución corresponde a la aceptación. [Constitución](../../.specify/memory/constitution.md) · [Feature 002](../002-vinculacion-enerlink-sesiones/spec.md) · [Feature 009](../009-integridad-temporal-consumo/spec.md) · [Registro RF-003](../../documents/control-cambios-prd.md#cc-prd-014-20261201--consumo-enerlink-por-instancia-y-período-protegido)

## Project Structure

### Documentation (this feature)

```text
specs/014-consumo-instancias-enerlink/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── contracts/
│   ├── consumo.md
│   └── inventario.md
└── quickstart.md
```

### Source Code (repository root)

```text
sarc-bakend/
├── src/main/java/com/tidsec/sarc_bakend/
│   ├── modules/consumption/{api,application,domain,infrastructure}/
│   ├── modules/inventory/{api,application,domain,infrastructure}/
│   └── shared/persistence/AdvisoryLocks.java
├── src/main/resources/db/migration/
├── src/test/java/com/tidsec/sarc_bakend/modules/{consumption,inventory}/
└── docs/api/openapi.json
sarc-frontend/src/app/
├── features/{consumption,inventory}/
├── shared/imports/
└── core/api/generated/
deploy/{nginx,scripts,tests}/
docs/operacion/
documents/control-cambios-prd.md
```

**Structure Decision**. Consumo orquesta lotes y sesiones. Inventario administra las asociaciones y expone su consulta por portal. Extender el patrón compartido de persistencia para bloquear transacciones concurrentes. Regenerar contrato y tipos con el flujo vigente. Validar la pausa operativa junto al procedimiento de recuperación de SARC.

## Fase 0 — Investigación

[Hallazgos y alternativas](research.md). Se comprobó la disponibilidad del ámbito en sesión, la normalización D05, el procesamiento por tramos, las garantías transaccionales requeridas y la comprobación de esquema de SARC. El diseño cierra las decisiones técnicas. Medidas y resultados de pruebas se recogerán al implementar.

## Fase 1 — Diseño

1. **FR-001–005.** Validar portal en archivo, pegado y puestos de escritura. Mantener unicidad y tratamiento del ID dentro del portal. El sucesor es la unidad revisable al cambiar portal. Un fallo de preparación se recupera en el mismo sucesor mediante la petición aceptada de vista previa. [Contrato de Consumo](contracts/consumo.md)
2. **FR-006.** Asociaciones de inventario por portal con permisos vigentes, verificación auditada y revalidación al aplicar. Preparar las asociaciones del primer lote real de cada portal. [Contrato de Inventario](contracts/inventario.md)
3. **FR-007–008.** Comparar candidatas por equipo, conector e instante exacto, incluidos registros sin instancia o excluidos. Aplicar los bloqueos antes de releer y resolver, también al vincular pendientes con o sin instancia. Procesar la vinculación masiva en transacciones independientes por tramo y liberar sus bloqueos antes del siguiente. En la ruta heredada se conserva la resolución de equipo y se retiene el vínculo que coincide con una sesión de instancia informada. Un duplicado confirmado conserva la sesión de referencia y su estado. [Modelo](data-model.md)
4. **FR-009–011.** Evaluar el original completo por día declarado y bloquear confirmación, reintento y trabajador antes del primer tramo. Continuar lotes parciales permitidos a partir de resultados faltantes en el linaje. [Modelo](data-model.md)
5. **FR-012–013.** Migración aditiva, Wallbox e indicadores oficiales con su semántica actual. Comparar históricos en solo lectura, publicar manualmente, inspeccionar los primeros lotes reales y mantener una recuperación que preserve cargas aceptadas. [Validación y publicación](quickstart.md)

## Evidencia pendiente antes de publicar

Ejecutar los 18 escenarios y las comprobaciones técnicas de contrato, concurrencia, recuperación parcial, preservación histórica y restauración del servicio en aislado. Guardar resultados de actualización de esquema, matriz 8362 en 2026 y 2027, cuatro límites, Wallbox y pausa operativa. Registrar la comparación de preparación, relectura, aplicación, consulta y espera de bloqueo en la prueba de rendimiento aislada. Antes del primer lote real, comprobar la paridad de lectura y la verificación de asociaciones por portal. [Quickstart](quickstart.md)

La siguiente fase es `$speckit-tasks`, con entregables y pruebas organizados por US1–US4.
