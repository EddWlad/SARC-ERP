package com.tidsec.sarc_bakend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;
import com.tidsec.sarc_bakend.support.Feature010Fixtures;
import com.tidsec.sarc_bakend.support.WebSessions;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;

import jakarta.servlet.http.Cookie;

/**
 * QA opt-in (T113): mide las metas de rendimiento de la Feature 012 («Performance Goals» del plan) con datos
 * sinteticos sobre una base desechable y escribe {@code target/performance012.txt}. Cada operacion se calienta una vez
 * y se mide el p95 de 20 repeticiones; la vista previa del historico, la peor de 3 ejecuciones.
 */
@SpringBootTest(properties = { "sarc.security.bcrypt-strength=4", "spring.docker.compose.enabled=false" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@EnabledIfSystemProperty(named = "sarc.qa.performance012", matches = "true")
class Feature012PerformanceBench {

	private static final int ROUNDS = 20;
	private static final int TICKETS = 5_000;
	private static final int TICKETLESS = 5_000;
	private static final int CONNECTORS = 300;
	private static final int WEEKS = 52;
	/** Capturas de «Ultimos 7 dias» que completan las 20.000 lecturas del historico (300 x 52 = 15.600 informes). */
	private static final int CAPTURE_CONNECTORS = 85;
	private static final String ANALYST = "analista-perf012@qa.example.test";
	private static final String ADMIN = "admin-perf012@qa.example.test";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	private final List<String> report = new ArrayList<>();
	private final List<String> failures = new ArrayList<>();
	private Cookie analyst;
	private Cookie admin;

	@Test
	void measure() throws Exception {
		Feature010Fixtures.clearIncidents(jdbc);
		WeeklyOfficialFixture.clean(jdbc);
		jdbc.execute("TRUNCATE upt_weekly_review_decision, upt_measurement_revision, upt_measurement, asset_equipment,"
				+ " auth_user, spring_session, audit_event CASCADE");
		Feature005Fixtures.seedInventory(jdbc);
		Feature010Fixtures.configureNumbering(jdbc);
		analyst = login(ANALYST, Set.of(Role.ANALISTA));
		admin = login(ADMIN, Set.of(Role.ADMINISTRADOR));

		measureRegistry();
		measureOpenTicket();
		measureWeeklyOfficial();

		Files.write(Path.of("target/performance012.txt"), report, StandardCharsets.UTF_8);
		assertThat(failures).as("metas de rendimiento incumplidas; ver target/performance012.txt").isEmpty();
	}

	// ---------------------------------------------------------------- Registro unificado

	private void measureRegistry() throws Exception {
		long started = System.nanoTime();
		seedTickets();
		String template = JsonPath.read(send(analyst, "/api/v1/incidents/ticketless",
				TicketlessFixtures.chatbotResolved(UUID.randomUUID()), 201), "$.id");
		cloneTicketless(template, TICKETLESS - 1, "perf-registro");
		analyze("inc_ticket", "inc_episode", "inc_milestone", "inc_ticketless_incident");
		report.add("## Registro unificado: %d tickets y %d sin ticket (siembra %d s)".formatted(
				count("inc_ticket"), count("inc_ticketless_incident"), seconds(started)));
		for (String query : List.of("", "&search=Chatbot", "&record=TICKETLESS", "&page=399")) {
			probe("Registro" + (query.isEmpty() ? ", apertura" : " " + query), 1_000,
					round -> get("/api/v1/incidents/registry?size=25" + query).cookie(analyst));
		}
	}

	/** Tickets cerrados de la 010 por SQL, cada uno con su episodio y sus hitos T0 a T4. */
	private void seedTickets() {
		jdbc.execute("DROP TABLE IF EXISTS qa_perf012");
		jdbc.execute("""
				CREATE TABLE qa_perf012 AS
				SELECT g AS n, gen_random_uuid() AS ticket_id, gen_random_uuid() AS episode_id,
				       timestamptz '2026-01-05 08:00:00-05' + g * interval '83 minutes' AS t0
				FROM generate_series(1, %d) g
				""".formatted(TICKETS));
		jdbc.update("""
				INSERT INTO inc_ticket (id, ticket_number, client_request_id, state, element_class, equipment_id,
				    equipment_label_at_t0, network_at_t0, infrastructure_type_at_t0, incident_type, report_origin,
				    description, priority, current_responsible_id, current_responsible_name, duplicate_key,
				    last_activity_at, created_at, updated_at, version)
				SELECT ticket_id, 100000 + n, gen_random_uuid(), 'CLOSED', 'EQUIPMENT', ?, 'Equipo de rendimiento', 'JAC',
				    'CHARGING_STATION', 'DISCONNECTION', 'PLATFORM', 'Ticket de rendimiento ' || n, 'MEDIUM',
				    gen_random_uuid(), 'Analista', 'PERF:' || n, t0, t0, t0, 0
				FROM qa_perf012
				""", Feature005Fixtures.JAC_STATION);
		UUID version = jdbc.queryForObject("SELECT id FROM inc_reference_version ORDER BY effective_from LIMIT 1",
				UUID.class);
		jdbc.update("""
				INSERT INTO inc_episode (id, ticket_id, ordinal, state, reference_version_id, closure_result, cause_kind,
				    created_at, updated_at, version)
				SELECT episode_id, ticket_id, 1, 'CLOSED', ?, 'RECOVERED', 'UNDETERMINED', t0, t0, 0 FROM qa_perf012
				""", version);
		jdbc.update("""
				INSERT INTO inc_milestone (episode_id, kind, status, occurred_at, retroactive, order_warning_ack, recorded_at)
				SELECT p.episode_id, k.kind, k.status, CASE WHEN k.status = 'RECORDED' THEN p.t0 + k.shift END, FALSE,
				    FALSE, p.t0
				FROM qa_perf012 p
				CROSS JOIN (VALUES ('T0', 'RECORDED', interval '0'), ('T1', 'PENDING', interval '0'),
				    ('T2', 'PENDING', interval '0'), ('T3', 'PENDING', interval '0'),
				    ('T4', 'RECORDED', interval '3 hours')) k(kind, status, shift)
				""");
		jdbc.execute("DROP TABLE qa_perf012");
	}

	/** Copias de una incidencia sin ticket registrada por la API, con identidad, solicitud y aviso propios. */
	private void cloneTicketless(String template, int copies, String tag) {
		jdbc.update("""
				INSERT INTO inc_ticketless_incident
				SELECT (jsonb_populate_record(t, jsonb_build_object(
				    'id', gen_random_uuid(), 'client_request_id', gen_random_uuid(),
				    'description', t.description || ' ' || ? || '-' || g,
				    'reported_at', t.reported_at - g * interval '47 minutes',
				    'resolved_at', t.resolved_at - g * interval '47 minutes'))).*
				FROM inc_ticketless_incident t CROSS JOIN generate_series(1, ?) g
				WHERE t.id = ?::uuid
				""", tag, copies, template);
	}

	// ---------------------------------------------------------------- Apertura de ticket

	private void measureOpenTicket() throws Exception {
		String template = JsonPath.read(send(analyst, "/api/v1/incidents/ticketless",
				TicketlessFixtures.chatbotResolved(UUID.randomUUID()), 201), "$.id");
		cloneTicketless(template, ROUNDS, "perf-apertura");
		List<UUID> candidates = jdbc.queryForList(
				"SELECT id FROM inc_ticketless_incident WHERE id = ?::uuid OR description LIKE '%perf-apertura-%' ORDER BY id",
				UUID.class, template);
		long version = jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?::uuid", Long.class,
				template);
		report.add("## Apertura de ticket desde una incidencia sin ticket (%d candidatas)".formatted(candidates.size()));
		// Todas son del chatbot: desde la segunda hay un ticket abierto del mismo elemento y la apertura lleva su motivo.
		probe("Apertura de ticket", 500, round -> post("/api/v1/incidents/ticketless/" + candidates.get(round)
				+ "/open-ticket").cookie(analyst).with(WebSessions.xsrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"clientRequestId\":\"%s\",\"version\":%d,\"duplicateOverrideReason\":\"Prueba de rendimiento\"}"
						.formatted(UUID.randomUUID(), version)),
				201);
	}

	// ---------------------------------------------------------------- Informe semanal oficial

	private void measureWeeklyOfficial() throws Exception {
		long started = System.nanoTime();
		LocalDate last = WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone());
		seedWeeklyHistory(last);
		analyze("upt_measurement", "upt_measurement_revision");
		report.add("## Informe semanal oficial: %d conectores, %d lecturas validadas en %d semanas (siembra %d s)".formatted(
				CONNECTORS, count("upt_measurement"), WEEKS, seconds(started)));

		long worst = 0;
		for (int run = 1; run <= 3; run++) {
			long begin = System.nanoTime();
			ok(mvc.perform(get("/api/v1/uptime/weekly-official/recognition/preview").cookie(admin)).andReturn()
					.getResponse().getStatus(), 200, "vista previa");
			long millis = (System.nanoTime() - begin) / 1_000_000;
			worst = Math.max(worst, millis);
			report.add("Vista previa del historico, ejecucion %d: %d ms".formatted(run, millis));
		}
		check("Vista previa del historico (peor de 3)", worst, 30_000);

		long begin = System.nanoTime();
		send(admin, "/api/v1/uptime/weekly-official/recognition", null, 202);
		awaitRecognition();
		report.add("Aplicacion del reconocimiento (informativo, sin meta): %d ms".formatted((System.nanoTime() - begin)
				/ 1_000_000));
		analyze("upt_weekly_recognition_entry");
		report.add("Libro del reconocimiento: " + jdbc.queryForList("""
				SELECT outcome || ' ' || count(*) FROM upt_weekly_recognition_entry GROUP BY outcome ORDER BY outcome
				""", String.class));
		String official = new String(mvc.perform(get("/api/v1/uptime/summary?periodKind=OFFICIAL&from="
				+ last.minusWeeks(WEEKS - 1) + "&to=" + last.plusWeeks(1)).cookie(analyst)).andReturn().getResponse()
				.getContentAsByteArray(), StandardCharsets.UTF_8);
		report.add("Tablero oficial de 52 semanas: resolvedPeriod.kind %s, KPI %s con %s de %s pares conector-semana".formatted(
				JsonPath.read(official, "$.resolvedPeriod.kind"), JsonPath.read(official, "$.weeklyOfficial.kpi.value"),
				JsonPath.read(official, "$.weeklyOfficial.kpi.pairs"), JsonPath.read(official, "$.weeklyOfficial.kpi.expectedPairs")));

		probe("Tablero, apertura", 1_500, round -> get("/api/v1/uptime/summary").cookie(analyst));
		probe("Tablero, 52 semanas oficiales", 1_500, round -> get("/api/v1/uptime/summary?periodKind=OFFICIAL&from="
				+ last.minusWeeks(WEEKS - 1) + "&to=" + last.plusWeeks(1)).cookie(analyst));
		probe("Tablero, una semana con el selector", 1_500, round -> get("/api/v1/uptime/summary?periodType=ROLLING_7D"
				+ "&referenceWeek=" + last.minusWeeks(3)).cookie(analyst));
		probe("Tablero, semana calendario exacta", 1_500, round -> get("/api/v1/uptime/summary?periodType=EXACT_WEEK&from="
				+ last.minusWeeks(3) + "&to=" + last.minusWeeks(2)).cookie(analyst));
	}

	/** 300 conectores con 52 semanas del Excel validado y capturas de 7 dias en 85 de ellos: 20.020 lecturas. */
	private void seedWeeklyHistory(LocalDate last) {
		jdbc.update("""
				INSERT INTO asset_equipment (id, network, infrastructure_type, brand, name, serial, assigned_code,
				    admin_status, schedule_mode, created_at, updated_at, version)
				SELECT gen_random_uuid(), 'JAC', 'CHARGING_STATION', 'BENNY', 'QA012 Perf ' || g, 'perf012-' || g,
				    'perf012-' || g, 1, 'NOT_DEFINED', now(), now(), 0
				FROM generate_series(1, ?) g
				""", CONNECTORS);
		jdbc.update("""
				INSERT INTO asset_connector (id, equipment_id, ordinal, connector_type_id, active, created_at, updated_at,
				    version)
				SELECT gen_random_uuid(), e.id, 1, ?, TRUE, now(), now(), 0
				FROM asset_equipment e WHERE e.name LIKE 'QA012 Perf %'
				""", Feature005Fixtures.CCS2);
		jdbc.execute("DROP TABLE IF EXISTS qa_week012");
		jdbc.execute("""
				CREATE TABLE qa_week012 AS
				SELECT gen_random_uuid() AS id, c.id AS connector_id, c.equipment_id,
				       date '%s' - n * 7 AS week, row_number() OVER (PARTITION BY n ORDER BY e.name) AS rank
				FROM asset_connector c JOIN asset_equipment e ON e.id = c.equipment_id AND e.name LIKE 'QA012 Perf %%'
				CROSS JOIN generate_series(0, %d) n
				""".formatted(last, WEEKS - 1));
		jdbc.update("""
				INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
				    effective_revision, period_precision, reference_week, reference_period_type, created_at, updated_at,
				    version)
				SELECT id, connector_id, equipment_id, 'ENERLINK', 'America/Guayaquil', 1, 1, 'REFERENCE_WEEK', week,
				    'ROLLING_7D', now(), now(), 0
				FROM qa_week012
				""");
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, fault_minutes, offline_minutes, reported_percent, review_state, observations, origin,
				    equipment_label, connector_type_label, entered_at, validated_at, uptime_basis)
				SELECT gen_random_uuid(), id, 1, 'MEASURED', 'ROLLING_7D', 9815, 0, 234, 97.68 - (rank %% 7), 'VALIDATED',
				    '[]', 'FILE', 'Equipo de rendimiento', 'CCS2', now(), now(), 'REPORTED_PERCENT'
				FROM qa_week012
				""".replace("%%", "%"));
		// Capturas de 7 dias con semana de referencia: la mitad repite el porcentaje del Excel y la otra mitad no.
		jdbc.execute("DROP TABLE IF EXISTS qa_capture012");
		jdbc.update("""
				CREATE TABLE qa_capture012 AS
				SELECT gen_random_uuid() AS id, connector_id, equipment_id, week, rank FROM qa_week012 WHERE rank <= ?
				""", CAPTURE_CONNECTORS);
		jdbc.update("""
				INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
				    effective_revision, period_precision, reference_week, reference_period_type, period_start, period_end,
				    created_at, updated_at, version)
				SELECT id, connector_id, equipment_id, 'ENERLINK', 'America/Guayaquil', 1, 1, 'KNOWN_RANGE', week,
				    'ROLLING_7D', (week + 1) + time '08:00:05' AT TIME ZONE 'America/Guayaquil',
				    (week + 8) + time '08:00:05' AT TIME ZONE 'America/Guayaquil', now(), now(), 0
				FROM qa_capture012
				""");
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, occupied_minutes, fault_minutes, offline_minutes, reported_percent, review_state,
				    observations, origin, equipment_label, connector_type_label, entered_at, validated_at, uptime_basis)
				SELECT gen_random_uuid(), id, 1, 'MEASURED', 'ROLLING_7D', 9000, 700, 80, 300,
				    CASE WHEN rank % 2 = 0 THEN 97.68 - (rank % 7) ELSE 91 END, 'VALIDATED', '[]', 'MANUAL',
				    'Equipo de rendimiento', 'CCS2', now(), now(), 'STATES'
				FROM qa_capture012
				""");
		jdbc.execute("DROP TABLE qa_capture012");
		jdbc.execute("DROP TABLE qa_week012");
	}

	private void awaitRecognition() throws InterruptedException {
		long deadline = System.nanoTime() + 300_000_000_000L;
		while (System.nanoTime() < deadline) {
			String status = jdbc.queryForObject(
					"SELECT status FROM upt_weekly_recognition_run ORDER BY created_at DESC LIMIT 1", String.class);
			if ("COMPLETED".equals(status)) {
				return;
			}
			if ("FAILED".equals(status)) {
				throw new AssertionError("El reconocimiento termino en FAILED");
			}
			Thread.sleep(100);
		}
		throw new AssertionError("El reconocimiento no termino en 5 minutos");
	}

	// ---------------------------------------------------------------- Medicion

	private void probe(String label, long limitMillis, IntFunction<RequestBuilder> request) throws Exception {
		probe(label, limitMillis, request, 200);
	}

	/** Una llamada de calentamiento (ronda 0) y el p95 de las 20 siguientes. */
	private void probe(String label, long limitMillis, IntFunction<RequestBuilder> request, int expected)
			throws Exception {
		ok(mvc.perform(request.apply(0)).andReturn().getResponse().getStatus(), expected, label + " (calentamiento)");
		long[] millis = new long[ROUNDS];
		for (int round = 0; round < ROUNDS; round++) {
			RequestBuilder next = request.apply(round + 1);
			long started = System.nanoTime();
			int status = mvc.perform(next).andReturn().getResponse().getStatus();
			millis[round] = (System.nanoTime() - started) / 1_000_000;
			ok(status, expected, label);
		}
		Arrays.sort(millis);
		long p95 = millis[(int) Math.ceil(ROUNDS * 0.95) - 1];
		report.add("%s: p50 %d ms, p95 %d ms, max %d ms (%d rondas tras 1 de calentamiento)".formatted(label,
				millis[ROUNDS / 2], p95, millis[ROUNDS - 1], ROUNDS));
		check(label + " (p95)", p95, limitMillis);
	}

	private void check(String label, long millis, long limit) {
		String verdict = millis < limit ? "cumple" : "NO CUMPLE";
		report.add("  -> %s: %d ms frente a la meta < %d ms, %s".formatted(label, millis, limit, verdict));
		if (millis >= limit) {
			failures.add(label);
		}
	}

	private void ok(int status, int expected, String label) {
		assertThat(status).as(label).isEqualTo(expected);
	}

	private String send(Cookie session, String url, String body, int expected) throws Exception {
		var request = post(url).cookie(session).with(WebSessions.xsrf());
		if (body != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		if (url.endsWith("/recognition")) {
			request = request.header("Idempotency-Key", UUID.randomUUID().toString());
		}
		var response = mvc.perform(request).andReturn().getResponse();
		String answer = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
		assertThat(response.getStatus()).as(url + " -> " + answer).isEqualTo(expected);
		return answer;
	}

	private Cookie login(String email, Set<Role> roles) throws Exception {
		String hash = encoder.encode(Feature010Fixtures.PASSWORD);
		UserAccount account = UserAccount.create(new Email(email), "Rendimiento 012", roles, hash);
		account.changePassword(hash);
		users.save(account);
		return WebSessions.login(mvc, email, Feature010Fixtures.PASSWORD);
	}

	private void analyze(String... tables) {
		for (String table : tables) {
			jdbc.execute("ANALYZE " + table);
		}
	}

	private long count(String table) {
		return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
	}

	private static long seconds(long started) {
		return (System.nanoTime() - started) / 1_000_000_000;
	}
}
