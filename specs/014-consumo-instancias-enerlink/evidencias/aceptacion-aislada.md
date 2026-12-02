# Aceptación aislada de la candidata (Feature 014)

**Estado: candidata aislada acreditada con los límites de la última sección (2026-12-02).** Todo con datos sintéticos, PostgreSQL 18 desechable (Testcontainers), documentos en memoria y sin producción, VPS ni Cloudinary. La preparación manual (asociaciones reales, primer lote de cada portal, aprobación de `production`) sigue pendiente por diseño.

## Compuertas generales

| Comprobación | Comando o medio | Resultado |
| --- | --- | --- |
| Backend completo | `cd sarc-bakend && .\mvnw.cmd -B verify` | **1.436 pruebas, 0 fallos, 2 omitidas** (el benchmark opcional). Después se añadió y pasó `onlyTheFirstSheetOfAWorkbookIsReadAndItReceivesTheChosenPortal` |
| Frontend completo | `npm test -- --watch=false` | **833 pruebas en 132 archivos, 0 fallos** |
| Interfaz | `npm run lint`, `prettier --check`, `npm run build` | Limpios; bundle inicial 348,30 kB |
| Contrato OpenAPI y tipos | `OpenApiContractTest` (dentro de `verify`) | Contrato y tipos generados al día |
| Arquitectura | `ArchitectureTest` (dentro de `verify`) | 13 pruebas en verde |
| Migraciones | `EnerlinkMigrationTest` y `bats check-migrations.bats` | V023 aditiva sobre 33.324 sesiones en 288 ms con huellas iguales; una migración nueva con número no mayor que el último falla, y renombrar una aplicada falla |
| Nginx | `nginx-energy-pause.ps1` y `bats nginx-config.bats` | 503 en escrituras y 200 en lecturas, pausa conservada tras reiniciar; 12 de 12 |
| Pausa y recuperación | `EnerlinkRecoveryRehearsalTest`, `EnerlinkWritePauseTest` | Ver [ensayo de recuperación](ensayo-recuperacion.md) |
| Paridad de lectura | `EnerlinkHistoricalParityTest` | 16 comparaciones con diferencia cero; ver [paridad aislada](paridad-aislada.md) |
| Rendimiento | `EnerlinkPerformanceBenchmarkTest` en base y candidata | Ver [rendimiento aislado](rendimiento-aislado.md) |
| Concurrencia | `EnerlinkPhysicalConcurrencyTest`, `AdvisoryLocksTest`, `concurrentConfirmationsAllowAtMostOneAutomaticPhysicalSession` | Una sola sesión oficial por lectura física; el bloqueo de cada tramo se libera antes de acabar la operación |
| Permisos | `EnerlinkHistoricalParityTest`, `EnerlinkPhysicalReviewContractTest` | Los cinco roles consultan; solo administradores y analistas importan, vinculan y deciden (403 para los demás); ninguna respuesta expone la referencia privada al original |
| Navegador | `Feature014BrowserSandbox` + Angular en `127.0.0.1:4201` | Ver «Verificación en navegador» |

## Matriz de los 18 escenarios

Pruebas de `sarc-bakend/src/test/java/com/tidsec/sarc_bakend/modules/consumption/` (`api/` salvo indicación). `Import` = `EnerlinkImportContractTest`, `Prot` = `EnerlinkProtectionContractTest`, `Us3` = `EnerlinkUs3ScenariosTest`, `Rev` = `EnerlinkPhysicalReviewContractTest`, `Conc` = `infrastructure/persistence/EnerlinkPhysicalConcurrencyTest`.

| Escenario | Estado | Prueba que lo acredita |
| --- | --- | --- |
| US1.1 | Cubierto | `Import`: `portalIsRequiredAndExactForBothEntryMethods`, `acceptedPortalIsPreservedInFilePasteAndHistory`, `eachPortalWorksWithBothInputModes` (las seis combinaciones), `changingPortalCreatesOneRecoverableSuccessor…`, `concurrentRetriesOfFailedSuccessorReuseOnePreparation`; Angular: diálogo, fachada y página del lote; navegador (selector vacío) |
| US1.2 | Cubierto | `Import`: `sameExternalIdResolvesToDifferentVerifiedEquipmentAcrossPortalsAndReimportsAreIdempotent` (8362 en 2026 y 2027, archivo y pegado, tablero y informes: A 1 y 20 kWh, B 1 y 30 kWh, global 2 y 50 kWh; reimportar deja delta cero) |
| US1.3 | Cubierto | `Prot`: `onlyTheFirstSheetOfAWorkbookIsReadAndItReceivesTheChosenPortal` (la segunda hoja con fecha protegida no se lee); `TabularReaderTest.readsOnlyTheFirstSheetOfTheWorkbook` |
| US2.1 | Cubierto | `Import`: `protectedDayBlocksWholeMixedBatchEvenForInvalidRow` (1-jul y 1-dic) y `daysOutsideProtectedIntervalRemainAllowed` (30-jun y 2-dic); `SessionParsersTest` (día declarado frente a UTC y Ecuador) |
| US2.2 | Cubierto | `Import`: lote mixto con fila inválida; `Prot`: `protectedRowsAreCountedFilteredAndPagedWithTheirDate`; navegador: aviso con el rango y la acción para el lote corregido |
| US2.3 | Cubierto | `Prot`: `aPendingBatchWithoutPortalAndAProtectedDateIsBlockedByTheProtectionFirst`, `…OnlyAllowedDatesAsksForThePortalAndANewPreview`; `Import`: `alteredOriginalBlocksConfirmationAndRecordsIncompleteEvaluation` |
| US2.4 | Cubierto | `Import`: `legacyPartialContinuationProcessesOnlyMissingRowsAndPreservesTerminalOutcomes`, `legacyContinuationDetectsDuplicateIdAgainstAlreadyTerminalRows`, `protectedLegacyPartialRejectsRetryAndContinuationWithoutAdditionalWrites`; `Prot`: `retryingAFailedBatchWithProtectedDatesAppliesNothingMore` |
| US3.1 | Cubierto | `ConsumptionApiTest.reimportingTheSameFileAddsNeitherSessionsNorEnergy`; `Us3`: `reimportingALogicallyDeletedSessionKeepsItsStateAndAddsZero` |
| US3.2 | Cubierto | `ConsumptionApiTest`: `changedSessionIsOnlyCorrectedWithApprovalAndKeepsTheOldVersion`, `aSessionThatChangesChargerIsOnlyMovedByAnExplicitReassignment`, `aNewPairOnALinkedSessionStillRequiresReassignment`; `Rev`: versión obsoleta |
| US3.3 | Cubierto | `ConsumptionApiTest`: `unknownChargerStaysPendingUntilItsIdentityIsVerified`, `linkPendingLinksUniqueMatchesLeavesAmbiguousOnes…`; `Us3`: `aPairVerifiedOnlyInAnotherPortalStaysPending…`; `EnerlinkPortalIdentityContractTest` (alta, verificación y retiro) |
| US3.4 | Cubierto | `Import`: `samePhysicalSessionAcrossPortalsIsQuarantinedForReview` (original validada, de prueba o dada de baja), `reviewKeepsZeroDistinctFromMissingEnergyAndShowsAvailableEnd`, `staleCandidateRequiresNewReviewBeforeDecision`, `distinctDecisionAppliesTheRetainedReadingOnce`; `Rev` (cola, decisión, justificación, versión, original requerido, reintento idéntico, sin evidencia vigente) |
| US3.5 | Cubierto | `Us3`: `aHistoricalSessionWithoutInstanceKeepsItAndANewRowWithTheSameIdButAnotherChargeContinues`; `Import`: `legacyLinkAndPortalImportDetectEachOtherInEitherOrder` |
| US3.6 | Cubierto | `Import`: `legacyLinkAndPortalImportDetectEachOtherInEitherOrder` (ambos órdenes), `concurrentConfirmationsAllowAtMostOneAutomaticPhysicalSession`; `Conc` (2); `AdvisoryLocksTest` (3) |
| US3.7 | Cubierto, con una salvedad | `Import`: el mismo par en dos portales vincula dos equipos distintos; la normalización de mayúsculas, tildes y espacios es la de `ExternalKey` y la ejercen las pruebas de `ConsumptionApiTest` sobre variantes de escritura del par. No hay una prueba propia que combine las tres diferencias entre portales |
| US3.8 | Cubierto | `Import`: `samePhysicalSessionAcrossPortals…` (con la original dada de baja); `Us3`: `aSessionAwaitingApprovalConfirmedAsDuplicateKeepsItsIdentifierAndState`; `Rev`: permisos, versión y reintento idéntico |
| US4.1 | Cubierto | `EnerlinkMigrationTest` (V022 a V023 con históricos, vacíos, bajas y revisiones) y `EnerlinkHistoricalParityTest` |
| US4.2 | Cubierto | `EnerlinkHistoricalParityTest` (solo las validadas suman, las pendientes aportan cero) y las pruebas de D10 y D11 de `ConsumptionApiTest` |
| US4.3 | Cubierto | `Import`: `wallboxRemainsAvailableWithinEnerlinkProtectedPeriod` (1-jul y 1-dic, archivo y pegado, con reimportación) |

## Criterios de éxito

- **SC-001**: las seis combinaciones y los intentos sin selección que aplican cero filas (US1.1). Navegador: selector vacío y obligatorio.
- **SC-002**: 8362 con A 1 sesión y 20 kWh, B 1 sesión y 30 kWh, global 2 y 50 kWh, y reimportación en cero (US1.2).
- **SC-003**: bordes 30-jun y 2-dic permitidos; 1-jul y 1-dic bloqueados; lote mixto, confirmación, reintento y lotes previos con cero filas (US2.1 a US2.4).
- **SC-004**: cero sesiones y kWh oficiales sin asociación verificada, con equipo ambiguo o con coincidencia física pendiente; el mismo par en dos portales vincula a dos equipos (US3.3 a US3.7).
- **SC-005**: diferencia de cero en tablero e informes por equipo y global con filtros, permisos y corte iguales (US4.1, US4.2); Wallbox sin cambios (US4.3).

## Conformidad constitucional

V023 es aditiva y no edita ninguna migración aplicada (la compuerta de migraciones lo verifica); las reglas de negocio están en el PRD (RF-003, CC-PRD-014-20261201) y en la especificación; los límites de capas los comprueba ArchUnit; toda decisión y vínculo se audita; ninguna referencia privada a originales sale por la API; sin secretos en el repositorio. Sin desviaciones nuevas respecto de la revisión de `plan.md`.

## Verificación en navegador (2026-12-02)

Cuenta sintética de Analista en el sandbox local (base desechable, documentos en memoria):

- Diálogo de importación: «Portal de Enerlink» **vacío** y obligatorio, con Autoeastern, JAC Ecuador y KIA Ecuador; modos «Archivo» y «Pegar filas».
- Pegado de dos filas (una del 15-06-2027 y otra del 01-07-2026) con Autoeastern: la vista previa muestra «Enerlink · Autoeastern · Pegado», «Confirmar importación» deshabilitado con «El lote contiene fechas del período protegido», el aviso con el rango del 01/07/2026 al 01/12/2026 (ambos incluidos), la explicación y el enlace para volver a importar, la insignia «Período protegido · 01/07/2026» en la fila afectada y ambas filas como «Pendientes de vincular» (el equipo no tiene asociación verificada).
- Filtro «Período protegido»: «Solo protegidas» deja únicamente la fila 3 (1 de 1).
- Móvil (375 px): el aviso ocupa 343 px, las filas pasan a tarjetas y no hay desplazamiento horizontal.
- Se alineó el aviso a la izquierda y con el contenedor de error (antes heredaba el estilo centrado de los estados vacíos).
- Entorno cerrado después: servidor de Angular y backend detenidos, puertos libres.

## Límites y pendientes

- **Edición individual con coincidencia física (decidido el 2026-12-02):** corregir o reasignar una sesión a un equipo e instante que ya tiene esa lectura en otro portal se rechaza (409 `ENERGY_PHYSICAL_EDIT_REQUIRES_REVIEW`), no cambia nada y aporta cero. El mensaje nombra la sesión y el portal con los que coincide y las salidas: dar de baja la sesión si es la misma carga, corregir el equipo o las fechas, o importar la corrección desde el portal de origen para que otra persona la revise en «Coincidencias». No se enruta la edición a la cola; si hiciera falta, requeriría guardar la propuesta (cambio de modelo posterior). Prueba: `editCannotMoveASessionOntoAConflictingPhysicalReading`.
- **Navegador:** no se recorrió la pantalla de revisión física ni la ficha de asociaciones por portal (cubiertas por 14 pruebas de Angular y por las pruebas de contrato). El aviso del período protegido sí.
- **`bats build-manifest.bats`** no se pudo ejecutar en este equipo Windows (herramientas ausentes); el archivo no cambió y lo ejecuta el CI de Linux.
- **Con datos reales** (pendiente de la publicación): captura de solo lectura antes y después con el mismo corte, verificación de asociaciones por portal y primer lote de cada portal en serie ([primeros lotes](primeros-lotes.md)).
