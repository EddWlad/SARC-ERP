package com.tidsec.sarc_bakend.modules.uptime.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.UptimeScope;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialPolicy;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository.WeekPresence;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyReviewDecisionRepository;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorDirectory;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorQuery;
import com.tidsec.sarc_bakend.shared.catalog.MeasurableConnector;
import com.tidsec.sarc_bakend.shared.domain.AdministrativeStatus;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Todas las lecturas semanales del inventario evaluable con las decisiones vigentes: la base comun de la revision de
 * casos y del reconocimiento del historico. Incluye las capturas de siete dias que no tienen semana de referencia.
 */
@Component
class WeeklyFactsLoader {

	/** {@code today} es el dia de operacion: una semana esta cerrada cuando su domingo ya termino. */
	record Weekly(List<MeasurableConnector> scope, Set<UUID> ids, List<WeeklyReviewDecision> decisions,
			List<MeasurementFact> facts, LocalDate today) {
	}

	private final MeasurementRepository measurements;
	private final ConnectorDirectory connectors;
	private final WeeklyReviewDecisionRepository decisions;
	private final OperatingZone zone;
	private final Clock clock;

	WeeklyFactsLoader(MeasurementRepository measurements, ConnectorDirectory connectors,
			WeeklyReviewDecisionRepository decisions, OperatingZone zone, Clock clock) {
		this.measurements = measurements;
		this.connectors = connectors;
		this.decisions = decisions;
		this.zone = zone;
		this.clock = clock;
	}

	Weekly load() {
		LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
		List<MeasurableConnector> scope = connectors.search(new ConnectorQuery(null, null, null, null, null)).stream()
				.filter(c -> UptimeScope.includes(c.network(), c.type())
						&& c.equipmentStatus() != AdministrativeStatus.DELETED)
				.toList();
		Set<UUID> ids = scope.stream().map(MeasurableConnector::connectorId).collect(Collectors.toSet());
		List<WeeklyReviewDecision> current = decisions.findCurrent(ids);
		List<MeasurementFact> facts = new ArrayList<>();
		for (LocalDate week : measurements.findWeeksWithReadings(ids, zone.zone()).stream()
				.map(WeekPresence::weekStart).sorted().toList()) {
			facts.addAll(measurements.findReferenceFacts(week, ids));
		}
		Instant now = clock.instant();
		measurements.findFacts(Instant.EPOCH, now).stream().filter(f -> ids.contains(f.connectorId())
				&& f.referenceWeek() == null && WeeklyOfficialPolicy.isWeekly(f)).forEach(facts::add);
		return new Weekly(scope, ids, current, facts, today);
	}
}
