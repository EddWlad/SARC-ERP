package com.tidsec.sarc_bakend.shared.catalog;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

import com.tidsec.sarc_bakend.shared.domain.ExternalPlatform;

/**
 * Puerto publico del inventario (TRD 03.2): los demas modulos resuelven equipos a traves de el, sin
 * acceder a sus entidades ni repositorios. Lo implementa el modulo de inventario. Los resultados se
 * devuelven indexados por la misma clave que envio quien consulta; lo que no se encuentra no aparece.
 */
public interface EquipmentDirectory {

	/** Equipos por serie fisica, incluidos inactivos y eliminados (el historico les pertenece). */
	Map<String, EquipmentReference> findBySerials(Collection<String> serials);

	/** Equipos por identidad externa VERIFICADA (RF-002.10): solo esas son confiables para conciliar. */
	Map<ExternalKey, EquipmentReference> findByVerifiedIdentities(ExternalPlatform platform,
			Collection<ExternalKey> keys);

	/**
	 * Busca pares completos por su forma normalizada e informa si cada uno es confiable, ambiguo, sin
	 * verificar o desconocido. Devuelve una entrada por cada clave recibida.
	 */
	Map<ExternalKey, IdentityMatch> matchIdentities(ExternalPlatform platform, Collection<ExternalKey> keys);

	/** Candidatos activos del portal, incluida la ambiguedad aunque uno este verificado. */
	Map<ExternalKey, EnerlinkIdentityMatch> matchEnerlinkIdentities(EnerlinkPortal portal, Collection<ExternalKey> keys);

	/**
	 * Igual, cuando la fuente solo trae el identificador (informe semanal de uptime sin Activo): coincide
	 * por su forma normalizada en cualquier ambito; varios equipos con ese nombre son ambiguos.
	 */
	Map<String, IdentityMatch> matchExternalIds(ExternalPlatform platform, Collection<String> externalIds);

	Map<UUID, EquipmentReference> findByIds(Collection<UUID> ids);
}
