package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ChatbotScope;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.SiteElementKind;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.ConnectorRef;
import com.tidsec.sarc_bakend.shared.persistence.BaseAuditableEntity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/**
 * Incidencia que se guarda sin abrir ticket (feature 012). Es un agregado propio y no consume numeración. «Resuelta»
 * exige la acción, cómo se confirmó la solución y la hora de la solución; «Sin acción requerida» exige el motivo. Una
 * incidencia registrada se puede corregir con justificación, recibir evidencias, anularse con motivo o abrirse como
 * ticket una sola vez; las dos últimas son finales. El elemento afectado no se corrige.
 */
@Entity
@Table(name = "inc_ticketless_incident")
public class TicketlessIncident extends BaseAuditableEntity {

	private static final int MAX_DESCRIPTION = 500;
	private static final int MAX_ACTION = 500;
	private static final int MAX_CONFIRMATION = 300;
	private static final int MAX_REASON = 500;
	private static final int MAX_ORIGIN_DETAIL = 200;
	private static final int MAX_OVERRIDE = 300;

	@Column(nullable = false, updatable = false)
	private UUID clientRequestId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TicketlessStatus status;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TicketlessOutcome outcome;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private ElementClass elementClass;

	@Column(updatable = false)
	private UUID equipmentId;

	@Column(updatable = false)
	private String equipmentLabelAtReport;

	@Column(updatable = false)
	private String networkAtReport;

	@Column(updatable = false)
	private String infrastructureTypeAtReport;

	@Enumerated(EnumType.STRING)
	@Column(updatable = false)
	private ChatbotScope chatbotScope;

	@Enumerated(EnumType.STRING)
	@Column(updatable = false)
	private SiteElementKind siteElementKind;

	@Column(updatable = false)
	private String elementName;

	@Column(updatable = false)
	private UUID referenceEquipmentId;

	@Column(updatable = false)
	private String manualSiteName;

	@Column(updatable = false)
	private String manualLocation;

	@Column(updatable = false)
	private String manualMapsUrl;

	@Column(updatable = false)
	private String siteLabelAtReport;

	@Column(updatable = false)
	private String locationAtReport;

	@Column(updatable = false)
	private String mapsUrlAtReport;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private IncidentType incidentType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ReportOrigin reportOrigin;

	private String reportOriginDetail;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false)
	private Instant reportedAt;

	private String actionTaken;

	private String resolutionConfirmation;

	private Instant resolvedAt;

	private String noActionReason;

	@Column(nullable = false, updatable = false)
	private String duplicateKey;

	@Column(updatable = false)
	private String openTicketOverrideReason;

	private UUID convertedTicketId;

	private Instant convertedAt;

	private UUID convertedBy;

	private Instant annulledAt;

	private UUID annulledBy;

	private String annulReason;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "inc_ticketless_connector", joinColumns = @JoinColumn(name = "incident_id"))
	private List<TicketlessConnector> connectors = new ArrayList<>();

	protected TicketlessIncident() {
	}

	private TicketlessIncident(NewTicketless in) {
		super(UUID.randomUUID());
		this.clientRequestId = Objects.requireNonNull(in.clientRequestId());
		AffectedElement element = Objects.requireNonNull(in.element());
		this.elementClass = element.elementClass();
		this.equipmentId = element.equipmentId();
		this.equipmentLabelAtReport = element.equipmentLabelAtT0();
		this.networkAtReport = element.networkAtT0();
		this.infrastructureTypeAtReport = element.infrastructureTypeAtT0();
		this.chatbotScope = element.chatbotScope();
		this.siteElementKind = element.siteElementKind();
		this.elementName = element.elementName();
		this.referenceEquipmentId = element.referenceEquipmentId();
		this.manualSiteName = element.manualSiteName();
		this.manualLocation = element.manualLocation();
		this.manualMapsUrl = element.manualMapsUrl();
		this.siteLabelAtReport = element.siteLabelAtT0();
		this.locationAtReport = element.locationAtT0();
		this.mapsUrlAtReport = element.mapsUrlAtT0();
		element.connectors().forEach(
				ref -> this.connectors.add(new TicketlessConnector(ref.connectorId(), ref.positionAtT0())));
		this.incidentType = in.incidentType();
		this.reportOrigin = in.reportOrigin();
		this.reportOriginDetail = blankToNull(in.reportOriginDetail());
		this.description = blankToNull(in.description());
		this.reportedAt = in.reportedAt();
		this.outcome = in.outcome();
		this.actionTaken = blankToNull(in.actionTaken());
		this.resolutionConfirmation = blankToNull(in.resolutionConfirmation());
		this.resolvedAt = in.resolvedAt();
		this.noActionReason = blankToNull(in.noActionReason());
		this.duplicateKey = Objects.requireNonNull(in.duplicateKey());
		this.openTicketOverrideReason = blankToNull(in.openTicketOverrideReason());
		this.status = TicketlessStatus.RECORDED;
	}

	/** Registra una incidencia sin ticket; valida el tipo, el origen, las horas y el resultado (FR-103 a FR-105). */
	public static TicketlessIncident register(NewTicketless in, Instant now) {
		TicketlessIncident incident = new TicketlessIncident(in);
		if (in.incidentType() == null || !in.incidentType().allowedFor(incident.elementClass)) {
			throw IncidentErrors.elementInvalid("El tipo de incidencia no corresponde a este elemento");
		}
		if (in.reportOrigin() == null) {
			throw IncidentErrors.elementInvalid("Indique quién avisó");
		}
		if (incident.openTicketOverrideReason != null && incident.openTicketOverrideReason.length() > MAX_OVERRIDE) {
			throw IncidentErrors.elementInvalid(
					"El motivo para registrar con un ticket abierto admite hasta " + MAX_OVERRIDE + " caracteres");
		}
		incident.validate(now);
		return incident;
	}

	/**
	 * Corrige datos con justificación (FR-114). Cambiar el resultado reinicia los campos de la otra rama; luego se
	 * revalidan todas las reglas. Devuelve lo que cambió, con el valor anterior y el nuevo, para la historia.
	 */
	public Map<String, Object> correct(TicketlessCorrection changes, String justification, Instant now) {
		requireEditable();
		if (justification == null || justification.isBlank()) {
			throw IncidentErrors.ticketlessJustificationRequired();
		}
		Map<String, Object> diff = new LinkedHashMap<>();
		if (changes.outcome() != null && changes.outcome() != outcome) {
			change(diff, "outcome", outcome, changes.outcome());
			outcome = changes.outcome();
			if (outcome == TicketlessOutcome.RESOLVED) {
				change(diff, "noActionReason", noActionReason, null);
				noActionReason = null;
			}
			else {
				change(diff, "actionTaken", actionTaken, null);
				change(diff, "resolutionConfirmation", resolutionConfirmation, null);
				change(diff, "resolvedAt", resolvedAt, null);
				actionTaken = null;
				resolutionConfirmation = null;
				resolvedAt = null;
			}
		}
		if (changes.incidentType() != null && changes.incidentType() != incidentType) {
			change(diff, "incidentType", incidentType, changes.incidentType());
			incidentType = changes.incidentType();
		}
		if (changes.reportOrigin() != null && changes.reportOrigin() != reportOrigin) {
			change(diff, "reportOrigin", reportOrigin, changes.reportOrigin());
			reportOrigin = changes.reportOrigin();
		}
		String detail = blankToNull(changes.reportOriginDetail());
		if (detail != null && !detail.equals(reportOriginDetail)) {
			change(diff, "reportOriginDetail", reportOriginDetail, detail);
			reportOriginDetail = detail;
		}
		String newDescription = blankToNull(changes.description());
		if (newDescription != null && !newDescription.equals(description)) {
			change(diff, "description", description, newDescription);
			description = newDescription;
		}
		if (changes.reportedAt() != null && !changes.reportedAt().equals(reportedAt)) {
			change(diff, "reportedAt", reportedAt, changes.reportedAt());
			reportedAt = changes.reportedAt();
		}
		String action = blankToNull(changes.actionTaken());
		if (action != null && !action.equals(actionTaken)) {
			change(diff, "actionTaken", actionTaken, action);
			actionTaken = action;
		}
		String confirmation = blankToNull(changes.resolutionConfirmation());
		if (confirmation != null && !confirmation.equals(resolutionConfirmation)) {
			change(diff, "resolutionConfirmation", resolutionConfirmation, confirmation);
			resolutionConfirmation = confirmation;
		}
		if (changes.resolvedAt() != null && !changes.resolvedAt().equals(resolvedAt)) {
			change(diff, "resolvedAt", resolvedAt, changes.resolvedAt());
			resolvedAt = changes.resolvedAt();
		}
		String reason = blankToNull(changes.noActionReason());
		if (reason != null && !reason.equals(noActionReason)) {
			change(diff, "noActionReason", noActionReason, reason);
			noActionReason = reason;
		}
		if (!incidentType.allowedFor(elementClass)) {
			throw IncidentErrors.elementInvalid("El tipo de incidencia no corresponde a este elemento");
		}
		validate(now);
		return diff;
	}

	/** {@code RECORDED -> ANNULLED}, con motivo. */
	public void annul(String reason, UUID by, Instant now) {
		requireEditable();
		if (reason == null || reason.isBlank()) {
			throw IncidentErrors.ticketlessJustificationRequired();
		}
		this.annulReason = reason.strip();
		this.annulledAt = now;
		this.annulledBy = by;
		this.status = TicketlessStatus.ANNULLED;
	}

	/** {@code RECORDED -> CONVERTED}: se abrió el ticket de esta incidencia. */
	public void markConverted(UUID ticketId, UUID by, Instant now) {
		requireEditable();
		this.convertedTicketId = Objects.requireNonNull(ticketId);
		this.convertedAt = now;
		this.convertedBy = by;
		this.status = TicketlessStatus.CONVERTED;
	}

	/** Falla con 409 si la incidencia está anulada o convertida. */
	public void requireEditable() {
		if (!status.editable()) {
			throw IncidentErrors.ticketlessNotEditable();
		}
	}

	/** El elemento afectado tal como se guardó al registrar; no se vuelve a validar contra el inventario. */
	public AffectedElement toAffectedElement() {
		List<ConnectorRef> refs = connectors.stream()
				.map(connector -> new ConnectorRef(connector.getConnectorId(), connector.getPositionAtReport()))
				.toList();
		return new AffectedElement(elementClass, equipmentId, equipmentLabelAtReport, networkAtReport,
				infrastructureTypeAtReport, refs, chatbotScope, siteElementKind, elementName, referenceEquipmentId,
				manualSiteName, manualLocation, manualMapsUrl, siteLabelAtReport, locationAtReport, mapsUrlAtReport);
	}

	private void validate(Instant now) {
		if (reportedAt == null) {
			throw IncidentErrors.ticketlessOutcomeFields("Indique la hora del aviso", List.of("reportedAt"));
		}
		if (reportedAt.isAfter(now)) {
			throw IncidentErrors.ticketlessFutureTime("reportedAt");
		}
		if (reportOrigin == ReportOrigin.OTHER && reportOriginDetail == null) {
			throw IncidentErrors.elementInvalid("«Otro» como origen del aviso exige un detalle");
		}
		requireLength(reportOriginDetail, MAX_ORIGIN_DETAIL, "El detalle del origen");
		if (description == null) {
			throw IncidentErrors.ticketlessOutcomeFields("Describa la incidencia", List.of("description"));
		}
		requireLength(description, MAX_DESCRIPTION, "La descripción");
		if (outcome == null) {
			throw IncidentErrors.ticketlessOutcomeFields("Elija el resultado de la incidencia", List.of("outcome"));
		}
		List<String> missing = new ArrayList<>();
		List<String> extra = new ArrayList<>();
		if (outcome == TicketlessOutcome.RESOLVED) {
			if (actionTaken == null) {
				missing.add("actionTaken");
			}
			if (resolutionConfirmation == null) {
				missing.add("resolutionConfirmation");
			}
			if (resolvedAt == null) {
				missing.add("resolvedAt");
			}
			if (noActionReason != null) {
				extra.add("noActionReason");
			}
		}
		else {
			if (noActionReason == null) {
				missing.add("noActionReason");
			}
			if (actionTaken != null) {
				extra.add("actionTaken");
			}
			if (resolutionConfirmation != null) {
				extra.add("resolutionConfirmation");
			}
			if (resolvedAt != null) {
				extra.add("resolvedAt");
			}
		}
		if (!missing.isEmpty() || !extra.isEmpty()) {
			List<String> fields = new ArrayList<>(missing);
			fields.addAll(extra);
			String message = outcome == TicketlessOutcome.RESOLVED
					? "«Resuelta» exige la acción realizada, cómo se confirmó la solución y la hora de la solución"
					: "«Sin acción requerida» exige el motivo y no lleva acción, confirmación ni hora de solución";
			throw IncidentErrors.ticketlessOutcomeFields(message, fields);
		}
		requireLength(actionTaken, MAX_ACTION, "La acción realizada");
		requireLength(resolutionConfirmation, MAX_CONFIRMATION, "La confirmación de la solución");
		requireLength(noActionReason, MAX_REASON, "El motivo");
		if (resolvedAt != null) {
			if (resolvedAt.isAfter(now)) {
				throw IncidentErrors.ticketlessFutureTime("resolvedAt");
			}
			if (resolvedAt.isBefore(reportedAt)) {
				throw IncidentErrors.ticketlessResolvedBeforeReport();
			}
		}
	}

	private static void requireLength(String text, int max, String name) {
		if (text != null && text.length() > max) {
			throw IncidentErrors.elementInvalid(name + " admite hasta " + max + " caracteres");
		}
	}

	private static void change(Map<String, Object> diff, String field, Object before, Object after) {
		Map<String, Object> pair = new LinkedHashMap<>();
		pair.put("from", before == null ? null : before.toString());
		pair.put("to", after == null ? null : after.toString());
		diff.put(field, pair);
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.strip();
	}

	public UUID getClientRequestId() {
		return clientRequestId;
	}

	public TicketlessStatus getStatus() {
		return status;
	}

	public TicketlessOutcome getOutcome() {
		return outcome;
	}

	public ElementClass getElementClass() {
		return elementClass;
	}

	public UUID getEquipmentId() {
		return equipmentId;
	}

	public IncidentType getIncidentType() {
		return incidentType;
	}

	public ReportOrigin getReportOrigin() {
		return reportOrigin;
	}

	public String getReportOriginDetail() {
		return reportOriginDetail;
	}

	public String getDescription() {
		return description;
	}

	public Instant getReportedAt() {
		return reportedAt;
	}

	public String getActionTaken() {
		return actionTaken;
	}

	public String getResolutionConfirmation() {
		return resolutionConfirmation;
	}

	public Instant getResolvedAt() {
		return resolvedAt;
	}

	public String getNoActionReason() {
		return noActionReason;
	}

	public String getDuplicateKey() {
		return duplicateKey;
	}

	public String getOpenTicketOverrideReason() {
		return openTicketOverrideReason;
	}

	public UUID getConvertedTicketId() {
		return convertedTicketId;
	}

	public Instant getConvertedAt() {
		return convertedAt;
	}

	public UUID getConvertedBy() {
		return convertedBy;
	}

	public Instant getAnnulledAt() {
		return annulledAt;
	}

	public UUID getAnnulledBy() {
		return annulledBy;
	}

	public String getAnnulReason() {
		return annulReason;
	}

	public List<TicketlessConnector> getConnectors() {
		return List.copyOf(connectors);
	}
}
