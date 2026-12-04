package com.tidsec.sarc_bakend.modules.incident.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ChatbotScope;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.ConnectorRef;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.NewTicketless;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessCorrection;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessIncident;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessStatus;
import com.tidsec.sarc_bakend.shared.error.SarcException;

/** Reglas del agregado de una incidencia sin ticket (FR-103 a FR-105, FR-114, data-model §1.6). */
class TicketlessIncidentTest {

	private static final Instant NOW = Instant.parse("2026-11-30T15:00:00Z");
	private static final Instant REPORTED = NOW.minusSeconds(3000);
	private static final Instant RESOLVED = NOW.minusSeconds(2000);
	private static final UUID AUTHOR = UUID.randomUUID();

	private static AffectedElement station() {
		return AffectedElement.equipment(UUID.randomUUID(), "ESTACION SINTETICA 1", "KIA", "CHARGING_STATION",
				List.of(new ConnectorRef(UUID.randomUUID(), 2)));
	}

	private static NewTicketless resolved() {
		return new NewTicketless(UUID.randomUUID(), station(), IncidentType.CONNECTOR_STUCK, ReportOrigin.CHATBOT,
				null, "Conector no se liberaba", REPORTED, TicketlessOutcome.RESOLVED, "Liberacion remota",
				"El usuario confirmo", RESOLVED, null, "EQ:x", null, AUTHOR);
	}

	private static NewTicketless noAction() {
		return new NewTicketless(UUID.randomUUID(), station(), IncidentType.CONNECTOR_STUCK, ReportOrigin.PLATFORM,
				null, "Consulta", REPORTED, TicketlessOutcome.NO_ACTION_REQUIRED, null, null, null,
				"El equipo operaba con normalidad", "EQ:x", null, AUTHOR);
	}

	private static NewTicketless with(NewTicketless in, TicketlessOutcome outcome, String action,
			String confirmation, Instant resolvedAt, String reason) {
		return new NewTicketless(in.clientRequestId(), in.element(), in.incidentType(), in.reportOrigin(),
				in.reportOriginDetail(), in.description(), in.reportedAt(), outcome, action, confirmation, resolvedAt,
				reason, in.duplicateKey(), in.openTicketOverrideReason(), in.author());
	}

	private static String code(Runnable call) {
		return ((SarcException) catchThrowable(call)).code();
	}

	private static Throwable catchThrowable(Runnable call) {
		try {
			call.run();
		}
		catch (RuntimeException ex) {
			return ex;
		}
		throw new AssertionError("Se esperaba una excepcion");
	}

	@Test
	void resolvedKeepsTheOutcomeAndStartsRecorded() {
		TicketlessIncident incident = TicketlessIncident.register(resolved(), NOW);

		assertThat(incident.getStatus()).isEqualTo(TicketlessStatus.RECORDED);
		assertThat(incident.getOutcome()).isEqualTo(TicketlessOutcome.RESOLVED);
		assertThat(incident.getConnectors()).hasSize(1);
		assertThat(incident.toAffectedElement().elementClass()).isEqualTo(ElementClass.EQUIPMENT);
	}

	@Test
	void resolvedNeedsActionConfirmationAndResolutionTime() {
		assertThat(code(() -> TicketlessIncident.register(
				with(resolved(), TicketlessOutcome.RESOLVED, null, "ok", RESOLVED, null), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);
		assertThat(code(() -> TicketlessIncident.register(
				with(resolved(), TicketlessOutcome.RESOLVED, "accion", " ", RESOLVED, null), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);
		assertThat(code(() -> TicketlessIncident.register(
				with(resolved(), TicketlessOutcome.RESOLVED, "accion", "ok", null, null), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);
		assertThat(code(() -> TicketlessIncident.register(
				with(resolved(), TicketlessOutcome.RESOLVED, "accion", "ok", RESOLVED, "sobrante"), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);
	}

	@Test
	void noActionRequiredNeedsOnlyAReason() {
		assertThat(TicketlessIncident.register(noAction(), NOW).getNoActionReason()).isNotBlank();

		assertThat(code(() -> TicketlessIncident.register(
				with(noAction(), TicketlessOutcome.NO_ACTION_REQUIRED, null, null, null, null), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);
		assertThat(code(() -> TicketlessIncident.register(
				with(noAction(), TicketlessOutcome.NO_ACTION_REQUIRED, "accion", null, null, "motivo"), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);
		assertThat(code(() -> TicketlessIncident.register(
				with(noAction(), TicketlessOutcome.NO_ACTION_REQUIRED, null, null, RESOLVED, "motivo"), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);
	}

	@Test
	void theErrorNamesTheFieldsThatFail() {
		SarcException error = (SarcException) catchThrowable(() -> TicketlessIncident
				.register(with(resolved(), TicketlessOutcome.RESOLVED, null, null, RESOLVED, null), NOW));

		assertThat(error.properties().get("fields")).isEqualTo(List.of("actionTaken", "resolutionConfirmation"));
	}

	@Test
	void futureAndInvertedTimesAreRejected() {
		NewTicketless future = new NewTicketless(UUID.randomUUID(), station(), IncidentType.CONNECTOR_STUCK,
				ReportOrigin.PLATFORM, null, "x", NOW.plusSeconds(60), TicketlessOutcome.RESOLVED, "a", "c", NOW.plusSeconds(120),
				null, "EQ:x", null, AUTHOR);
		assertThat(code(() -> TicketlessIncident.register(future, NOW))).isEqualTo(IncidentErrors.TICKETLESS_FUTURE_TIME);
		assertThat(code(() -> TicketlessIncident
				.register(with(resolved(), TicketlessOutcome.RESOLVED, "a", "c", NOW.plusSeconds(1), null), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_FUTURE_TIME);
		assertThat(code(() -> TicketlessIncident
				.register(with(resolved(), TicketlessOutcome.RESOLVED, "a", "c", REPORTED.minusSeconds(1), null), NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_RESOLVED_BEFORE_REPORT);
		// Registrar con hora pasada no exige justificacion de retroactividad.
		assertThat(TicketlessIncident.register(resolved(), NOW).getReportedAt()).isEqualTo(REPORTED);
	}

	@Test
	void aTypeThatDoesNotFitTheClassIsRejectedAndEveryClassIsAccepted() {
		NewTicketless badType = new NewTicketless(UUID.randomUUID(), station(), IncidentType.CHATBOT_SERVICE_FAILURE,
				ReportOrigin.PLATFORM, null, "x", REPORTED, TicketlessOutcome.RESOLVED, "a", "c", RESOLVED, null,
				"EQ:x", null, AUTHOR);
		assertThat(code(() -> TicketlessIncident.register(badType, NOW))).isEqualTo(IncidentErrors.ELEMENT_INVALID);

		NewTicketless chatbot = new NewTicketless(UUID.randomUUID(), AffectedElement.chatbot(ChatbotScope.TOTAL),
				IncidentType.CHATBOT_SERVICE_FAILURE, ReportOrigin.PLATFORM, null, "x", REPORTED,
				TicketlessOutcome.RESOLVED, "a", "c", RESOLVED, null, "CHATBOT", null, AUTHOR);
		assertThat(TicketlessIncident.register(chatbot, NOW).getElementClass()).isEqualTo(ElementClass.CHATBOT_SERVICE);
	}

	@Test
	void originOtherNeedsADetail() {
		NewTicketless other = new NewTicketless(UUID.randomUUID(), station(), IncidentType.CONNECTOR_STUCK,
				ReportOrigin.OTHER, null, "x", REPORTED, TicketlessOutcome.RESOLVED, "a", "c", RESOLVED, null, "EQ:x",
				null, AUTHOR);
		assertThat(code(() -> TicketlessIncident.register(other, NOW))).isEqualTo(IncidentErrors.ELEMENT_INVALID);
	}

	@Test
	void aCorrectionNeedsAJustificationAndReturnsWhatChanged() {
		TicketlessIncident incident = TicketlessIncident.register(resolved(), NOW);
		TicketlessCorrection hour = new TicketlessCorrection(null, null, null, null, REPORTED.minusSeconds(120), null,
				null, null, null, null);

		assertThat(code(() -> incident.correct(hour, " ", NOW))).isEqualTo(IncidentErrors.TICKETLESS_JUSTIFICATION_REQUIRED);
		var diff = incident.correct(hour, "Hora mal digitada", NOW);

		assertThat(diff).containsOnlyKeys("reportedAt");
		assertThat(incident.getReportedAt()).isEqualTo(REPORTED.minusSeconds(120));
	}

	@Test
	void changingTheOutcomeResetsTheOtherBranchAndRevalidates() {
		TicketlessIncident incident = TicketlessIncident.register(resolved(), NOW);
		// A «Sin accion requerida» sin motivo falla y deja la incidencia como estaba.
		TicketlessCorrection withoutReason = new TicketlessCorrection(null, null, null, null, null,
				TicketlessOutcome.NO_ACTION_REQUIRED, null, null, null, null);
		assertThat(code(() -> incident.correct(withoutReason, "Era una consulta", NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_OUTCOME_FIELDS);

		TicketlessIncident fresh = TicketlessIncident.register(resolved(), NOW);
		TicketlessCorrection withReason = new TicketlessCorrection(null, null, null, null, null,
				TicketlessOutcome.NO_ACTION_REQUIRED, null, null, null, "Consulta sin falla");
		fresh.correct(withReason, "Era una consulta", NOW);

		assertThat(fresh.getOutcome()).isEqualTo(TicketlessOutcome.NO_ACTION_REQUIRED);
		assertThat(fresh.getActionTaken()).isNull();
		assertThat(fresh.getResolutionConfirmation()).isNull();
		assertThat(fresh.getResolvedAt()).isNull();
		assertThat(fresh.getNoActionReason()).isEqualTo("Consulta sin falla");
	}

	@Test
	void annulledAndConvertedAreFinal() {
		TicketlessIncident annulled = TicketlessIncident.register(resolved(), NOW);
		assertThat(code(() -> annulled.annul(" ", AUTHOR, NOW))).isEqualTo(IncidentErrors.TICKETLESS_JUSTIFICATION_REQUIRED);
		annulled.annul("Registro duplicado", AUTHOR, NOW);
		assertThat(annulled.getStatus()).isEqualTo(TicketlessStatus.ANNULLED);
		assertThat(annulled.getAnnulReason()).isEqualTo("Registro duplicado");
		TicketlessCorrection any = new TicketlessCorrection("otra", null, null, null, null, null, null, null, null, null);
		assertThat(code(() -> annulled.correct(any, "x", NOW))).isEqualTo(IncidentErrors.TICKETLESS_NOT_EDITABLE);
		assertThat(code(() -> annulled.annul("otra vez", AUTHOR, NOW))).isEqualTo(IncidentErrors.TICKETLESS_NOT_EDITABLE);
		assertThat(code(() -> annulled.markConverted(UUID.randomUUID(), AUTHOR, NOW)))
				.isEqualTo(IncidentErrors.TICKETLESS_NOT_EDITABLE);

		TicketlessIncident converted = TicketlessIncident.register(noAction(), NOW);
		UUID ticket = UUID.randomUUID();
		converted.markConverted(ticket, AUTHOR, NOW);
		assertThat(converted.getStatus()).isEqualTo(TicketlessStatus.CONVERTED);
		assertThat(converted.getConvertedTicketId()).isEqualTo(ticket);
		assertThatThrownBy(() -> converted.markConverted(UUID.randomUUID(), AUTHOR, NOW)).isInstanceOf(SarcException.class);
		assertThat(code(() -> converted.annul("x", AUTHOR, NOW))).isEqualTo(IncidentErrors.TICKETLESS_NOT_EDITABLE);
	}
}
