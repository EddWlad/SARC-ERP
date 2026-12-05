package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.incident.application.command.CreateTicketCommand.SiteElementInput;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ChatbotScope;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;
import com.tidsec.sarc_bakend.shared.catalog.IncidentAsset;
import com.tidsec.sarc_bakend.shared.catalog.IncidentAssetDirectory;

/**
 * Arma y valida el elemento afectado de un ticket o de una incidencia sin ticket contra el inventario (FR-001 a
 * FR-007): una sola regla para las dos entradas, así una incidencia sin ticket admite exactamente las mismas clases
 * de elemento que un ticket (FR-103a).
 */
@Component
class AffectedElementResolver {

	private final IncidentAssetDirectory assets;

	AffectedElementResolver(IncidentAssetDirectory assets) {
		this.assets = assets;
	}

	AffectedElement resolve(ElementClass elementClass, UUID equipmentId, List<UUID> connectorIds,
			ChatbotScope chatbotScope, SiteElementInput siteElement) {
		return switch (elementClass) {
			case EQUIPMENT -> {
				if (equipmentId == null) {
					throw IncidentErrors.elementInvalid("Elija el equipo afectado");
				}
				yield AffectedElement.forEquipment(assets.findByIds(Set.of(equipmentId)).get(equipmentId),
						connectorIds);
			}
			case CHATBOT_SERVICE -> {
				if (equipmentId != null || siteElement != null || (connectorIds != null && !connectorIds.isEmpty())) {
					throw IncidentErrors.elementInvalid(
							"Una falla del servicio de chatbot no lleva equipo, conectores ni elemento del sitio");
				}
				yield AffectedElement.chatbot(chatbotScope);
			}
			case SITE_ELEMENT -> {
				if (siteElement == null || equipmentId != null
						|| (connectorIds != null && !connectorIds.isEmpty())) {
					throw IncidentErrors.elementInvalid(
							"Un elemento del sitio se describe con su clase y su ubicación, sin equipo ni conectores");
				}
				IncidentAsset reference = siteElement.referenceEquipmentId() == null ? null
						: assets.findByIds(Set.of(siteElement.referenceEquipmentId()))
								.get(siteElement.referenceEquipmentId());
				if (siteElement.referenceEquipmentId() != null && reference == null) {
					throw IncidentErrors.elementInvalid("El equipo de referencia no existe");
				}
				yield AffectedElement.forSiteElement(siteElement.kind(), siteElement.elementName(), reference,
						siteElement.manualSiteName(), siteElement.manualLocation(), siteElement.manualMapsUrl());
			}
		};
	}
}
