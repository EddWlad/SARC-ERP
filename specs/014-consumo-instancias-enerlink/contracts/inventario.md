# Contrato de Inventario — Asociaciones Enerlink por portal

Aplica FR-006 y la primera aclaración. Integrar en «Identidades externas». Usar los permisos vigentes de edición de Inventario (Administrador y Analista). Restringir la evidencia a usuarios con alcance autorizado. Mantener el contrato de identidades externas existente.

| Operación propuesta | Contrato |
| --- | --- |
| `GET /api/v1/equipment/{id}/enerlink-portal-identities` | Listar asociaciones del equipo con portal, nombres originales, estado, versión, procedencia y metadatos de verificación accesibles. |
| `POST /api/v1/equipment/{id}/enerlink-portal-identities` | Propuesta con `portal`, `assetName`, `chargerName`, `legacyIdentityId?`. Nombres obligatorios, máximo 100 y 150 caracteres. Repetir una propuesta idéntica devuelve la vigente. |
| `POST /api/v1/equipment/{id}/enerlink-portal-identities/{associationId}/verify` | `{ version, reason }`. Verificación explícita con evidencia del portal y asociación del equipo. Motivo de 1 a 500 caracteres. Registrar actor y fecha. Dos equipos candidatos activos para el par del portal producen 409 con motivo de revisión. |
| `POST /api/v1/equipment/{id}/enerlink-portal-identities/{associationId}/retire` | `{ version, reason }`. Retiro explícito y auditable, motivo de 1 a 500 caracteres. La asociación deja de usarse para nuevas vinculaciones y conserva historia. |
| `EquipmentDirectory.matchEnerlinkIdentities(portal, pairs)` | Frontera interna para consulta por portal y pares completos. Respuesta por par `UNIQUE`, `AMBIGUOUS`, `NOT_VERIFIED`, `NOT_REGISTERED` o dato incompleto. Una coincidencia única devuelve equipo y referencia de asociación para revalidar al aplicar. |

La interfaz conserva valores originales y separa portal del par ACTIVO–CARGADOR. La comparación por componente sigue D05. Una identidad sin portal solo aporta evidencia. Un editor autorizado resuelve candidatos de equipos distintos en el mismo portal antes de verificar. En portales distintos, el mismo par puede identificar equipos distintos. La selección del lote no verifica identidades del inventario.

Para el primer lote real de cada portal, cotejar los pares con la fuente autorizada y el equipo físico. Confirmar estado de verificación y revisar la vista previa; una fila sin asociación inequívoca y verificada sigue pendiente y aporta cero a los indicadores oficiales. [Guía operativa](../quickstart.md#publicación-manual-y-primer-lote-real)
