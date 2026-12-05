package com.tidsec.sarc_bakend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature004Fixtures;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;
import com.tidsec.sarc_bakend.support.Feature008Fixtures;
import com.tidsec.sarc_bakend.support.Feature010Fixtures;
import com.tidsec.sarc_bakend.support.WebSessions;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Regresion de la Feature 012 (SC-114, FR-167): Consumo, Inventario, Intermitencias, Uptime (semana exacta y ventanas
 * de captura), las cifras de incidencias de la 010, los informes y los usuarios dan lo mismo antes y despues de
 * registrar incidencias sin ticket, abrir un ticket desde una de ellas, reconocer el historico semanal y emitir
 * informes. Lo unico que puede cambiar es lo que agrega la 012: el bloque {@code weeklyOfficial} del tablero de uptime,
 * las tablas {@code inc_ticketless_*}, el ticket nuevo (con su aviso fuera del rango comparado) y el archivo de informes.
 */
@SpringBootTest(properties = { "sarc.security.bcrypt-strength=4", "spring.docker.compose.enabled=false" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class Feature012RegressionBaseline {

	private static final String RANGE = "from=2026-10-01&to=2026-11-01";
	private static final String INTERMITTENCY_RANGE = "preset=CUSTOM&from=2026-10-01&to=2026-11-01";
	private static final String ADMIN = "admin012@qa.example.test";
	private static final String ANALYST = "analista012@qa.example.test";
	private static final String MANAGER = "gerente012@qa.example.test";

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

	@MockitoBean
	FileStorage storage;

	private final ObjectMapper json = new ObjectMapper();
	private final Map<String, Cookie> sessions = new HashMap<>();

	/** Lo que leen las pantallas que la 012 no debe cambiar, ya sin horas de calculo. */
	private List<String> snapshot() throws Exception {
		List<String> lines = new ArrayList<>();
		LocalDate week = WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone());
		for (String role : List.of(MANAGER, ANALYST)) {
			lines.add("## " + role + " energy summary");
			lines.add(text(fetch(role, "/api/v1/energy/summary?" + RANGE)));
			lines.add("## " + role + " energy PDF");
			lines.addAll(pdf(fetch(role, "/api/v1/energy/report?format=PDF&" + RANGE)));
			lines.add("## " + role + " energy XLSX");
			lines.addAll(excel(fetch(role, "/api/v1/energy/report?format=XLSX&" + RANGE)));
			lines.add("## " + role + " uptime summary default");
			lines.add(withoutWeeklyBlocks(fetch(role, "/api/v1/uptime/summary")));
			// Captura de 7 dias con semana de referencia, semana calendario exacta y ventanas de captura.
			for (String query : List.of(
					"periodType=ROLLING_7D&referenceWeek=" + week.minusWeeks(1) + "&temporalSection=REFERENCE_WEEK",
					"periodType=EXACT_WEEK&from=" + week.minusWeeks(2) + "&to=" + week.minusWeeks(1),
					"periodKind=PROVISIONAL&periodType=ROLLING_7D&temporalSection=KNOWN_RANGE")) {
				lines.add("## " + role + " uptime summary " + query);
				lines.add(withoutWeeklyBlocks(fetch(role, "/api/v1/uptime/summary?" + query)));
				lines.add("## " + role + " uptime connectors " + query);
				lines.add(text(fetch(role, "/api/v1/uptime/results/connectors?" + query)));
			}
			lines.add("## " + role + " intermittency summary");
			lines.add(text(fetch(role, "/api/v1/intermittency/summary?" + INTERMITTENCY_RANGE)));
			lines.add("## " + role + " equipment");
			lines.add(text(fetch(role, "/api/v1/equipment?size=100")));
			lines.add("## " + role + " incidents summary");
			lines.add(text(fetch(role, "/api/v1/incidents/summary?" + RANGE)));
			lines.add("## " + role + " incidents control PDF");
			lines.addAll(pdf(fetch(role, "/api/v1/incidents/reports/control?format=PDF&" + RANGE)));
			lines.add("## " + role + " incidents management XLSX");
			lines.addAll(excel(fetch(role, "/api/v1/incidents/reports/management?format=XLSX&" + RANGE)));
		}
		lines.add("## users");
		lines.add(text(fetch(ADMIN, "/api/v1/users?size=100")));
		return lines;
	}

	private byte[] fetch(String email, String url) throws Exception {
		var response = mvc.perform(get(url).cookie(sessions.get(email))).andReturn().getResponse();
		String body = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
		assertThat(response.getStatus()).as(url + " -> " + (body.length() > 400 ? "" : body)).isEqualTo(200);
		return response.getContentAsByteArray();
	}

	private String send(String email, String url, String body, int expected) throws Exception {
		var request = post(url).cookie(sessions.get(email)).with(WebSessions.xsrf());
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

	private static String text(byte[] body) {
		return new String(body, StandardCharsets.UTF_8).replaceAll(
				"\"(cutOff|generatedAt|createdAt|updatedAt|lastLoginAt|calculatedAt)\":\"[^\"]*\"", "\"$1\":\"-\"");
	}

	/**
	 * Lo que el reconocimiento cambia por diseño (research R15): el bloque «Informe semanal oficial» y los bloques de la
	 * vista provisional (cifra, cobertura y composicion), que dejan de contar las capturas ya reconocidas como oficiales.
	 * Se compara el resto del tablero; el cambio de la vista provisional se comprueba aparte.
	 */
	private String withoutWeeklyBlocks(byte[] body) throws Exception {
		JsonNode tree = json.readTree(body);
		if (tree instanceof ObjectNode object) {
			boolean provisionalView = "PROVISIONAL".equals(object.path("resolvedPeriod").path("kind").asString(""));
			List<String> drop = new ArrayList<>(List.of("weeklyOfficial"));
			for (var property : object.properties()) {
				if (property.getKey().startsWith("provisional") || provisionalView && property.getKey().equals("coverage")) {
					drop.add(property.getKey());
				}
			}
			drop.forEach(object::remove);
		}
		return text(json.writeValueAsBytes(tree));
	}

	private int provisionalConnectors() throws Exception {
		return json.readTree(fetch(ANALYST, "/api/v1/uptime/summary")).path("provisional").path("connectorsIncluded")
				.asInt(-1);
	}

	private void login(String email, String name, Set<Role> roles) throws Exception {
		String hash = encoder.encode(Feature010Fixtures.PASSWORD);
		UserAccount account = UserAccount.create(new Email(email), name, roles, hash);
		account.changePassword(hash);
		users.save(account);
		sessions.put(email, WebSessions.login(mvc, email, Feature010Fixtures.PASSWORD));
	}

	/** Un ticket de la 010 por SQL sobre un equipo existente, cerrado o abierto. */
	private void ticket(int number, UUID equipment, String t0, String t4) {
		UUID id = UUID.randomUUID();
		OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
		jdbc.update("""
				INSERT INTO inc_ticket (id, ticket_number, client_request_id, state, element_class, equipment_id,
				    equipment_label_at_t0, network_at_t0, infrastructure_type_at_t0, incident_type, report_origin,
				    description, priority, current_responsible_id, current_responsible_name, duplicate_key,
				    last_activity_at, created_at, updated_at, version)
				VALUES (?, ?, ?, ?, 'EQUIPMENT', ?, 'Equipo de prueba', 'KIA', 'CHARGING_POINT', 'DISCONNECTION',
				    'PLATFORM', 'Regresion', 'HIGH', ?, 'Analista', ?, ?, ?, ?, 0)
				""", id, number, UUID.randomUUID(), t4 == null ? "OPEN" : "CLOSED", equipment, UUID.randomUUID(),
				"EQ:" + number, now, now, now);
		UUID episode = UUID.randomUUID();
		UUID version = jdbc.queryForObject("SELECT id FROM inc_reference_version ORDER BY effective_from LIMIT 1", UUID.class);
		jdbc.update("""
				INSERT INTO inc_episode (id, ticket_id, ordinal, state, reference_version_id, closure_result, cause_kind,
				    created_at, updated_at, version)
				VALUES (?, ?, 1, ?, ?, ?, ?, ?, ?, 0)
				""", episode, id, t4 == null ? "OPEN" : "CLOSED", version, t4 == null ? null : "RECOVERED",
				t4 == null ? null : "UNDETERMINED", now, now);
		milestone(episode, "T0", "RECORDED", t0, now);
		for (String kind : List.of("T1", "T2", "T3")) {
			milestone(episode, kind, "PENDING", null, now);
		}
		milestone(episode, "T4", t4 == null ? "PENDING" : "RECORDED", t4, now);
	}

	private void milestone(UUID episode, String kind, String status, String at, OffsetDateTime recorded) {
		jdbc.update("""
				INSERT INTO inc_milestone (episode_id, kind, status, occurred_at, retroactive, order_warning_ack, recorded_at)
				VALUES (?, ?, ?, ?, FALSE, FALSE, ?)
				""", episode, kind, status, at == null ? null : OffsetDateTime.parse(at), recorded);
	}

	/** Lecturas semanales de Enerlink y capturas con horario: lo que el reconocimiento clasifica. */
	private void seedWeeklyReadings() {
		LocalDate week = WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone()).minusWeeks(2);
		UUID first = Feature005Fixtures.connectorId(Feature005Fixtures.JAC_STATION, 1);
		UUID second = Feature005Fixtures.connectorId(Feature005Fixtures.JAC_STATION, 2);
		WeeklyOfficialFixture.report(jdbc, first, week, "97.68", true);
		WeeklyOfficialFixture.report(jdbc, second, week, "0", true);
		WeeklyOfficialFixture.capture(jdbc, first, week.plusWeeks(1), "91");
		WeeklyOfficialFixture.report(jdbc, second, week.plusWeeks(1), "88", true);
		WeeklyOfficialFixture.capture(jdbc, second, week.plusWeeks(1), "80");
	}

	/** Lo que agrega la 012: incidencias sin ticket, un ticket abierto desde una de ellas, reconocimiento e informes. */
	private void addFeature012Data() throws Exception {
		send(ANALYST, "/api/v1/incidents/ticketless", TicketlessFixtures.chatbotResolved(UUID.randomUUID()), 201);
		String second = send(ANALYST, "/api/v1/incidents/ticketless",
				TicketlessFixtures.chatbotResolved(UUID.randomUUID()).replace("Chatbot sin respuesta unos minutos",
						"Chatbot lento al responder"), 201);
		String id = JsonPath.read(second, "$.id");
		long version = jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?::uuid", Long.class, id);
		send(ANALYST, "/api/v1/incidents/ticketless/" + id + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":%d}".formatted(UUID.randomUUID(), version), 201);
		send(ADMIN, "/api/v1/uptime/weekly-official/recognition", null, 202);
		for (String role : List.of(MANAGER, ANALYST)) {
			fetch(role, "/api/v1/incidents/registry?size=50");
			fetch(role, "/api/v1/uptime/report?format=PDF");
			fetch(role, "/api/v1/uptime/report?format=XLSX");
			fetch(role, "/api/v1/incidents/reports/management?format=PDF&from=2026-11-01&to=2026-12-01");
		}
	}

	@Test
	void everyOtherModuleIsIdenticalBeforeAndAfterTicketlessIncidentsRecognitionAndReports() throws Exception {
		Feature010Fixtures.clearIncidents(jdbc);
		WeeklyOfficialFixture.clean(jdbc);
		jdbc.execute("TRUNCATE upt_weekly_review_decision, upt_measurement_revision, upt_measurement,"
				+ " itm_reviewed_day_event, itm_reviewed_day, itm_window_revision, itm_import_row, itm_window,"
				+ " itm_import_batch, energy_import_row, energy_session_revision, energy_session_review, energy_session,"
				+ " energy_import_batch, asset_equipment, report_issued, auth_user, spring_session, audit_event CASCADE");
		Feature004Fixtures.seed(jdbc, false);
		Feature008Fixtures.seedInventory(jdbc);
		Feature005Fixtures.seedInventory(jdbc);
		Feature010Fixtures.configureNumbering(jdbc);
		seedWeeklyReadings();
		ticket(8001, Feature008Fixtures.BLOCKED, "2026-10-05T08:00:00-05:00", "2026-10-05T11:00:00-05:00");
		ticket(8002, Feature008Fixtures.FREE, "2026-10-06T10:00:00-05:00", null);
		login(ADMIN, "Administrador 012", Set.of(Role.ADMINISTRADOR));
		login(ANALYST, "Analista 012", Set.of(Role.ANALISTA));
		login(MANAGER, "Gerente 012", Set.of(Role.GERENTE));
		Map<String, byte[]> stored = new HashMap<>();
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String reference = "qa012/report-" + stored.size();
			stored.put(reference, invocation.getArgument(2));
			return reference;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> stored.get(invocation.<String>getArgument(0)));
		String measurementsBefore = measurementsChecksum();

		List<String> before = snapshot();
		int provisionalBefore = provisionalConnectors();
		addFeature012Data();
		List<String> after = snapshot();

		assertThat(before).as("el snapshot no puede estar vacio").hasSizeGreaterThan(40);
		assertThat(after).as(() -> differences(before, after)).isEqualTo(before);
		// La captura reconocida sale del bloque provisional; la del par duplicado sigue alli mientras se revisa.
		assertThat(provisionalBefore).isEqualTo(2);
		assertThat(provisionalConnectors()).isEqualTo(1);
		// Lo agregado por la 012 si existe, y las lecturas siguen intactas tras el reconocimiento.
		assertThat(jdbc.queryForObject("SELECT count(*) FROM inc_ticketless_incident", Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM inc_ticketless_incident WHERE status = 'CONVERTED'",
				Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM inc_ticket", Integer.class)).isEqualTo(3);
		assertThat(jdbc.queryForObject("SELECT status FROM upt_weekly_recognition_run", String.class))
				.isEqualTo("COMPLETED");
		assertThat(measurementsChecksum()).isEqualTo(measurementsBefore);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM energy_session", Integer.class)).isPositive();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_measurement", Integer.class)).isEqualTo(5);
	}

	/** Solo las lineas que cambiaron, con su seccion, para leer el fallo sin el snapshot entero. */
	private static String differences(List<String> before, List<String> after) {
		StringBuilder out = new StringBuilder("lineas distintas:");
		String section = "";
		for (int i = 0; i < Math.max(before.size(), after.size()); i++) {
			String left = i < before.size() ? before.get(i) : "<sin linea>";
			String right = i < after.size() ? after.get(i) : "<sin linea>";
			if (left.startsWith("## ")) {
				section = left;
			}
			if (!left.equals(right)) {
				int from = 0;
				while (from < Math.min(left.length(), right.length()) && left.charAt(from) == right.charAt(from)) {
					from++;
				}
				int start = Math.max(0, from - 80);
				out.append("\n").append(section)
						.append("\n  antes:   ").append(left, start, Math.min(left.length(), from + 220))
						.append("\n  despues: ").append(right, start, Math.min(right.length(), from + 220));
			}
		}
		return out.toString();
	}

	private String measurementsChecksum() {
		return jdbc.queryForObject("""
				SELECT encode(sha256(convert_to(coalesce(string_agg(row::text, '|' ORDER BY id::text), ''), 'UTF8')), 'hex')
				  FROM (SELECT m.id, m.connector_id, m.version, m.latest_revision, m.effective_revision, m.excluded,
				               m.period_start, m.period_end, m.reference_week, r.reported_percent, r.review_state
				          FROM upt_measurement m JOIN upt_measurement_revision r ON r.measurement_id = m.id) row
				""", String.class);
	}

	private static List<String> pdf(byte[] bytes) throws Exception {
		List<String> lines = new ArrayList<>();
		try (PdfReader reader = new PdfReader(bytes)) {
			PdfTextExtractor extractor = new PdfTextExtractor(reader);
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				extractor.getTextFromPage(page).lines().filter(line -> !line.contains("Corte") && !line.contains("corte")
						&& !line.contains("Generado") && !line.contains("Página")).forEach(lines::add);
			}
		}
		return lines;
	}

	private static List<String> excel(byte[] bytes) throws Exception {
		List<String> lines = new ArrayList<>();
		try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
			DataFormatter formatter = new DataFormatter();
			for (Sheet sheet : book) {
				for (Row row : sheet) {
					if (row.getRowNum() >= 4) {
						StringBuilder line = new StringBuilder(sheet.getSheetName());
						row.forEach(cell -> line.append('|').append(formatter.formatCellValue(cell)));
						// La antigüedad de un episodio abierto crece con el reloj: no es una cifra de la 012.
						lines.add(line.toString().replaceAll("^(Episodios\\|.*\\|Abierto\\|.*)\\|\\d+$", "$1|-"));
					}
				}
			}
		}
		return lines;
	}
}
