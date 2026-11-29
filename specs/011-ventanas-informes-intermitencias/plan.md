# Implementation Plan: Ventanas e informes de intermitencias KIA

**Branch**: `main` local (Spec Kit reporta `011-ventanas-informes-intermitencias` por `.specify/feature.json`; este comando no crea ramas) | **Date**: 2026-11-29 | **Spec**: [spec.md](spec.md)

**Input**: `specs/011-ventanas-informes-intermitencias/spec.md`, con las aclaraciones del 2026-11-29 y su checklist de calidad (16 de 16). Fuentes contrastadas con el código: `modules/intermittency`, `shared/report`, `modules/reporting`, `features/intermittency` y `shared/ui` del frontend, y las secciones aplicables de las features 007 y 008.

## Summary

La vista Ventanas pasa de una lista de eventos a una tabla de una fila por fecha operativa y cargador con pares «Inicio n / Fin n», como el Excel operativo. Cada ventana se reparte en tramos diarios en `America/Guayaquil`. Los mismos tramos alimentan la vista, el informe PDF y el Excel, que se emiten por el flujo de archivo de SARC con un tipo propio, `INTERMITTENCY_WINDOWS`. El Tablero retira «Días-equipo» del contrato, la pantalla y las emisiones nuevas, y sus cinco indicadores restantes se redistribuyen con una cuadrícula legible.

**Enfoque técnico** (detalle en [research.md](research.md)):

- Un solo servicio de lectura, `WindowDayGridService`, filtra por intersección con `WindowRepository.findInRange`, reparte con `PeriodSlicer` (ampliado para devolver inicio y fin de cada tramo), agrupa por (día, punto), ordena con un comparador total y pagina **grupos**. La vista toma una página y los informes toman el conjunto completo.
- **Sin migración ni tablas nuevas.** Los tramos son una proyección en memoria; los índices de `itm_window` bastan para los volúmenes declarados.
- Contratos aditivos: `GET /windows/daily`, `GET /windows/daily/report` y `dailySlices` en el detalle. Se conserva `GET /windows`. Se retira `official.pointDays` de `GET /summary`.
- Se amplían `CorporateWorkbook` (columnas fijas, formatos de fecha y hora) y `CorporatePdf` (tabla con tamaño de letra y medida de texto) sin cambiar sus usos actuales.
- Tipo de informe nuevo, restringible por perfil de contenido, con el control de acceso ya vigente en `IssuedReportService.download`.

## Technical Context

**Language/Version**: Java 25 (backend) y TypeScript con Angular 22 (frontend).

**Primary Dependencies**: Spring Boot 4, Spring Data JPA, Apache POI (`CorporateWorkbook`), OpenPDF (`CorporatePdf`), Angular Material (`mat-table`, `MatPaginator`, `MatDialog`), Signals. No se agrega ninguna dependencia.

**Storage**: PostgreSQL 18, solo lectura de `itm_window`. El archivo de informes usa `report_issued` y Cloudinary, sin cambios de esquema.

**Testing**: JUnit 5, Testcontainers, ArchUnit, `OpenApiContractTest`; en el frontend `npm test`, lint y `format:check`; revisión en navegador con el sandbox del proyecto.

**Target Platform**: VPS Contabo con Docker Compose, publicado por la Feature 007.

**Project Type**: aplicación web, backend en monolito modular y SPA Angular.

**Performance Goals**:
- La vista con un año de datos (unas 6.000 ventanas) responde en menos de 1 s en el servidor.
- La generación de un informe de hasta 50.000 ventanas termina en menos de 30 s y sin agotar memoria.
- Cambiar de página no recalcula en el navegador.

**Constraints**:
- Minutos enteros, zona `America/Guayaquil`, `to` exclusivo.
- Un grupo nunca se parte entre páginas; tope de 50.000 ventanas distintas por informe.
- PDF apaisado con letra de al menos 6 pt; el Excel guarda fechas, horas y duraciones como valores.
- Autorización en el servidor; ningún motivo, justificación ni revisión en la proyección agrupada.
- Repositorio público: fixtures con identificadores ficticios.
- Migraciones inmutables (no hay migración nueva).

**Scale/Scope**: unos 80 puntos KIA; hasta 29.000 grupos por año; informes hasta 50.000 ventanas; 7 historias, 42 FR, 10 SC.

## Constitution Check

*GATE: debe pasar antes de la investigación y se repite tras el diseño.*

| Regla | Evaluación previa | Evaluación tras el diseño | Evidencia |
|-------|-------------------|---------------------------|-----------|
| I. Especificación antes de cambios | PASA | PASA | La spec `011` existe, está aclarada y validada; este plan solo la implementa |
| II. Reglas de negocio explícitas | PASA | PASA | Cada regla del plan cita su FR. El reparto por día vive en `PeriodSlicer` y la spec, no en SQL; el tope, el perfil de acceso, el orden y el comentario por rol están en la spec y en [contracts/](contracts/) |
| III. Migraciones inmutables | PASA | PASA | No se agrega ni se modifica ninguna migración. V001 a V022 quedan intactas |
| D12. Nombres actuales en informes nuevos | PASA | PASA | La fila y los informes usan el nombre actual del punto; la etiqueta del hecho sigue en el detalle |
| D09. Primera hoja del Excel | No aplica | No aplica | La feature no importa archivos |
| D13. Mes corriente como período inicial | No aplica | No aplica | Rige para Consumo; Ventanas conserva sus filtros opcionales actuales |
| D14. Empates del ranking | No aplica | No aplica | No hay ranking nuevo; el Top 10 del Tablero no cambia |
| D01 a D08, D10, D11 | No aplican | No aplican | No hay cuentas, UID/PUK, conectores, horarios ni energía |
| Jerarquía PRD, constitución, specs, TRD | PASA | PASA | La retirada de «Días-equipo» y la nueva lectura de Ventanas se registran en `documents/control-cambios-prd.md` (CC-PRD-011-20261129) |
| Flujo: diferencias y trabajo pendiente | PASA | PASA | Las diferencias con la 008 (indicador retirado, lista de indicadores y escenarios afectados) se declaran en la spec 011 y en CC-PRD-011 |

**Reevaluación posterior al diseño**: sin contradicciones. No queda ninguna decisión pendiente. El responsable del producto ratificó el 2026-11-29 las cuatro decisiones de criterio del diseño: el retiro de `pointDays` del contrato, el rechazo sin archivo (422 `REPORT_NO_DATA`) de un informe sin filas, 7 pt en los bloques de continuación con piso de 6 pt, y el orden por fecha ascendente. Quedaron incorporadas a la spec (Clarifications, US3-10 y FR-026) y a CC-PRD-011.

## Project Structure

### Documentation (this feature)

```text
specs/011-ventanas-informes-intermitencias/
├── spec.md
├── plan.md                 # este archivo
├── research.md             # decisiones R1 a R15
├── data-model.md           # persistido, proyecciones y metadatos de informe
├── quickstart.md           # escenarios de validación Q1 a Q17
├── contracts/
│   ├── windows-day-api.md  # lectura agrupada y detalle con tramos
│   ├── reports.md          # informe PDF y Excel de Ventanas
│   └── dashboard.md        # retiro de «Días-equipo» y tarjetas legibles
├── checklists/requirements.md
└── tasks.md                # lo genera /speckit-tasks (no este comando)
```

### Source Code (repository root)

Aplicación web con backend y frontend. Rutas reales a tocar:

```text
sarc-bakend/src/main/java/com/tidsec/sarc_bakend/
├── modules/intermittency/
│   ├── domain/policy/
│   │   ├── PeriodSlicer.java                 # + tramos con inicio y fin
│   │   ├── WindowDayGridBuilder.java         # nuevo: eventos a filas, puro y sin repositorio
│   │   └── IntermittencyCalculator.java      # - pointDays de Official
│   ├── domain/repository/WindowRepository.java    # + countInRange
│   ├── application/
│   │   ├── result/WindowDayGrid.java               # nuevo: fila, tramo, cuadrícula
│   │   ├── port/WindowDaysReportRenderer.java      # nuevo
│   │   └── service/
│   │       ├── WindowDayGridService.java           # nuevo: lectura única
│   │       ├── WindowDaysReportService.java        # nuevo: conteo, instantánea, render, archivo
│   │       └── WindowReadService.java              # + tramos en el detalle
│   ├── api/
│   │   ├── controller/IntermittencyWindowController.java  # + GET /windows/daily y /daily/report
│   │   └── response/                               # + WindowDayPageResponse y relacionados; - pointDays
│   └── infrastructure/
│       ├── persistence/WindowJpaRepository.java, WindowRepositoryAdapter.java  # + countInRange
│       └── report/
│           ├── WindowDaysPdfRenderer.java          # nuevo
│           ├── WindowDaysExcelRenderer.java        # nuevo
│           ├── IntermittencyPdfRenderer.java       # - Días-equipo, resumen reescrito
│           └── IntermittencyExcelRenderer.java     # - Días-equipo
├── modules/reporting/domain/model/IssuedReportKinds.java   # + INTERMITTENCY_WINDOWS restringible
└── shared/report/
    ├── CorporatePdf.java          # + gridTable(tamaño) y medida de texto
    ├── CorporateWorkbook.java     # + opciones: columnas fijas y formatos por columna
    └── ReportPublication.java     # + clave windowStates

sarc-bakend/docs/api/openapi.json  # regenerado
sarc-bakend/src/test/java/…/modules/intermittency/…   # pruebas nuevas y ajustadas

sarc-frontend/src/app/
├── core/api/generated/            # regenerado con npm run api:types
├── features/intermittency/
│   ├── data-access/intermittency-api.ts            # + listWindowDays, downloadWindowsReport
│   ├── application/windows-facade.ts               # carga por grupos, corte, descarga
│   ├── domain/window-days.ts                        # nuevo: rótulos de límites y estados
│   ├── presentation/windows-page/windows-page.ts    # filtros, acciones de informe, vista
│   ├── presentation/window-day-table/               # nuevo: tabla con columnas fijas
│   ├── presentation/window-day-cards/               # nuevo: tarjetas en pantalla estrecha
│   ├── presentation/dashboard-page/                 # - tarjeta Días-equipo; kpi-grid--readable
│   └── testing/summary-fixtures.ts                  # - pointDays
└── features/reports/domain/issued-report.ts         # + INTERMITTENCY_WINDOWS en tipos y rótulos

documents/control-cambios-prd.md   # + CC-PRD-011-20261129
```

**Structure Decision**: se mantiene el monolito modular y la arquitectura por capas del módulo `intermittency` (`domain`, `application`, `api`, `infrastructure`), con ArchUnit como guardián. La lógica de reparto y agrupación es pura y vive en `domain/policy`, sin dependencias de Spring ni de persistencia, para probarla con datos sintéticos. El frontend sigue el patrón `data-access`, `application` (fachada con señales), `domain` y `presentation`. No se crean módulos ni dependencias nuevos.

## Fases de diseño

### Fase 0: Investigación

[research.md](research.md) resuelve la ubicación del filtro, reparto y agrupación (R1), la semántica de rango y corte (R2), la paginación por grupos con su costo (R3), la representación (R4), la paridad entre canales (R5), los contratos (R6), el archivo y los permisos (R7), el Excel con la representación numérica de `24:00` verificada con POI (R8), el PDF con bloques (R9), el tope de 50.000 (R10), el rastro de «Días-equipo» (R11), el frontend de Ventanas y del Tablero (R12 y R13), el control de cambios (R14) y la validación previa a la publicación (R15).

### Fase 1: Diseño y contratos

- [data-model.md](data-model.md): sin cambios de esquema; tramo, fila y cuadrícula como proyecciones; metadatos del informe.
- [contracts/windows-day-api.md](contracts/windows-day-api.md), [contracts/reports.md](contracts/reports.md) y [contracts/dashboard.md](contracts/dashboard.md).
- [quickstart.md](quickstart.md): 17 escenarios enlazados a los FR y SC.

## Riesgos y puntos a vigilar en las tareas

| Riesgo | Mitigación |
|--------|------------|
| Divergencia de reparto entre canales | Una sola función de proyección; prueba de paridad Q9 y Q10 |
| Cambio de `CorporateWorkbook` o `CorporatePdf` rompe informes existentes | Sobrecargas compatibles; las pruebas de renderers de Consumo, Uptime, Inventario, Incidencias e Intermitencias deben seguir verdes |
| Retiro de `pointDays` rompe pruebas y pestañas abiertas | Actualización de pruebas y fixtures listadas en research R11; el contrato versionado cambia en el mismo commit |
| El PDF queda ilegible con nombres y comentarios largos | Nombre y comentario completos con salto de línea en la celda de identificación (sin recorte, FR-021 y FR-023), filas que pasan enteras a la página siguiente (solo se parte la que supera una página, con las horas juntas arriba), piso de 6 pt y bloques |
| Excel con muchas columnas pesa o se desborda | El máximo real del conjunto define las columnas; el límite de Excel (16.384) se cubre hasta unos 4.000 pares |
| Ventanas abiertas antiguas generan muchos tramos | Recorte por rango pedido; costo acotado por días transcurridos (R3) |
| Estilos compartidos de los tableros | No se toca `_dashboard.scss`; modificador local y revisión visual (Q15) |

## Complexity Tracking

Sin violaciones de la constitución que justificar.
