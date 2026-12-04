package com.tidsec.sarc_bakend.modules.uptime.application.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.uptime.application.command.UptimeFilter;
import com.tidsec.sarc_bakend.modules.uptime.application.port.WeeklyRecognitionGate;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.OfficialStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeekOption;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.UptimeScope;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository.WeekPresence;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorDirectory;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorQuery;
import com.tidsec.sarc_bakend.shared.catalog.MeasurableConnector;
import com.tidsec.sarc_bakend.shared.domain.AdministrativeStatus;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Lista de semanas del selector compacto de Tablero y Captura (FR-151). La leen los cinco roles.
 *
 * <ul>
 * <li>{@code DASHBOARD}: semanas lunes-domingo con lecturas segun los filtros activos, de la mas reciente a la mas
 * antigua.</li>
 * <li>{@code CAPTURE}: las 12 ultimas semanas cerradas, con o sin lecturas, para poder registrar la primera.</li>
 * </ul>
 *
 * {@code defaultWeek} es siempre la primera semana de la lista.
 */
@Service
public class UptimeWeeksQuery {

	/** Cuantas semanas cerradas ofrece Captura antes de «Otra semana…». */
	public static final int CAPTURE_WEEKS = 12;

	private static final String[] MONTHS = { "ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct",
			"nov", "dic" };

	public enum Purpose {
		DASHBOARD, CAPTURE
	}

	public record WeeksResult(List<WeekOption> weeks, LocalDate defaultWeek) {
	}

	private final MeasurementRepository measurements;
	private final ConnectorDirectory connectors;
	private final OperatingZone zone;
	private final Clock clock;
	private final WeeklyRecognitionGate gate;

	UptimeWeeksQuery(MeasurementRepository measurements, ConnectorDirectory connectors, OperatingZone zone,
			Clock clock, WeeklyRecognitionGate gate) {
		this.measurements = measurements;
		this.connectors = connectors;
		this.zone = zone;
		this.clock = clock;
		this.gate = gate;
	}

	@Transactional(readOnly = true)
	public WeeksResult weeks(Purpose purpose, UptimeFilter filter) {
		Set<UUID> scope = scope(filter);
		Map<LocalDate, WeekPresence> present = measurements.findWeeksWithReadings(scope, zone.zone()).stream()
				.collect(Collectors.toMap(WeekPresence::weekStart, Function.identity(), (first, second) -> first));
		boolean official = gate.isEnabled();
		List<WeekOption> weeks = purpose == Purpose.DASHBOARD ? dashboard(present, official)
				: capture(present, official);
		return new WeeksResult(weeks, weeks.isEmpty() ? null : weeks.get(0).weekStart());
	}

	private List<WeekOption> dashboard(Map<LocalDate, WeekPresence> present, boolean official) {
		return present.values().stream().sorted((a, b) -> b.weekStart().compareTo(a.weekStart()))
				.map(week -> option(week.weekStart(), week, official)).toList();
	}

	private List<WeekOption> capture(Map<LocalDate, WeekPresence> present, boolean official) {
		LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
		// Una semana esta cerrada cuando su domingo ya termino: el lunes siguiente es hoy o paso.
		LocalDate lastClosed = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
		List<WeekOption> weeks = new ArrayList<>();
		for (int i = 0; i < CAPTURE_WEEKS; i++) {
			LocalDate monday = lastClosed.minusWeeks(i);
			weeks.add(option(monday, present.get(monday), official));
		}
		return weeks;
	}

	/**
	 * Estado del informe semanal de esa semana: {@code IN_REVIEW} si un conector tiene mas de una lectura (duplicado);
	 * {@code OFFICIAL} solo con el reconocimiento habilitado y todas las lecturas del informe validadas; en otro caso
	 * {@code NONE}. La politica completa (casos sin semana, horario incoherente y decisiones) la aplica el informe
	 * semanal oficial; aqui nunca se afirma «oficial» sin ella.
	 */
	private static WeekOption option(LocalDate monday, WeekPresence presence, boolean recognitionEnabled) {
		OfficialStatus status = OfficialStatus.NONE;
		if (presence != null && presence.reportReadings() > 0) {
			if (presence.hasDuplicates()) {
				status = OfficialStatus.IN_REVIEW;
			}
			else if (recognitionEnabled && presence.allReportsValidated()) {
				status = OfficialStatus.OFFICIAL;
			}
		}
		return new WeekOption(monday, monday.plusDays(6), label(monday), presence != null, status);
	}

	/** «23 nov – 29 nov 2026»; si la semana cruza de ano, cada extremo lleva el suyo. */
	public static String label(LocalDate monday) {
		LocalDate sunday = monday.plusDays(6);
		if (monday.getYear() == sunday.getYear()) {
			return monday.getDayOfMonth() + " " + MONTHS[monday.getMonthValue() - 1] + " – " + sunday.getDayOfMonth()
					+ " " + MONTHS[sunday.getMonthValue() - 1] + " " + sunday.getYear();
		}
		return monday.getDayOfMonth() + " " + MONTHS[monday.getMonthValue() - 1] + " " + monday.getYear() + " – "
				+ sunday.getDayOfMonth() + " " + MONTHS[sunday.getMonthValue() - 1] + " " + sunday.getYear();
	}

	private Set<UUID> scope(UptimeFilter filter) {
		return connectors.search(new ConnectorQuery(null, filter.network(), filter.type(), filter.brand(),
				filter.equipmentId())).stream().filter(UptimeWeeksQuery::evaluable)
				.filter(item -> filter.connectorId() == null || item.connectorId().equals(filter.connectorId()))
				.map(MeasurableConnector::connectorId).collect(Collectors.toSet());
	}

	private static boolean evaluable(MeasurableConnector connector) {
		return UptimeScope.includes(connector.network(), connector.type())
				&& connector.equipmentStatus() != AdministrativeStatus.DELETED;
	}
}
