package com.tidsec.sarc_bakend.modules.consumption.api;

import static com.tidsec.sarc_bakend.support.WebSessions.login;
import static com.tidsec.sarc_bakend.support.WebSessions.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

import jakarta.servlet.http.Cookie;

/**
 * Paridad de lectura de Consumo con datos historicos de instancia vacia (Feature 014, US4: FR-012, SC-005). Una cohorte
 * de 2.000 sesiones Enerlink sin instancia, repartida en tres equipos y con fechas dentro y fuera del periodo protegido,
 * se consulta por el tablero y por el informe con los mismos filtros y se contrasta con un calculo independiente en
 * SQL de lo que ya contaba la version publicada: sesiones validadas, sin baja y con equipo. Tambien se prueba que cada
 * rol consulta, que solo administradores y analistas importan o deciden, y que ninguna respuesta expone la referencia
 * privada al original.
 */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkHistoricalParityTest {

	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final String OFFICIAL = "state = 'VALIDATED' and deleted_at is null and equipment_id is not null";

	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@MockitoBean FileStorage storage;
	private final Map<String, byte[]> originals = new ConcurrentHashMap<>();
	private final Map<Role, Cookie> cookies = new java.util.EnumMap<>(Role.class);
	private List<UUID> equipment;

	@BeforeEach
	void setup() throws Exception {
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch, "
				+ "asset_enerlink_portal_identity, asset_external_identity, asset_equipment CASCADE");
		for (Role role : Role.values()) {
			String password = encoder.encode(PASSWORD);
			UserAccount user = UserAccount.create(new Email(role.name().toLowerCase() + "@qa014h.example.test"),
					"QA " + role, Set.of(role), password);
			user.changePassword(password);
			users.save(user);
		}
		for (Role role : Role.values()) {
			cookies.put(role, login(mvc, role.name().toLowerCase() + "@qa014h.example.test", PASSWORD));
		}
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String ref = "qa/" + UUID.randomUUID();
			originals.put(ref, ((byte[]) invocation.getArgument(2)).clone());
			return ref;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> originals.get(invocation.getArgument(0)));
		equipment = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
		for (int i = 0; i < equipment.size(); i++) {
			jdbc.update("""
					insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
					admin_status,schedule_mode,created_at,updated_at,version)
					values(?,'JAC','CHARGING_STATION','BENNY',?,?,?,1,'NOT_DEFINED',now(),now(),0)
					""", equipment.get(i), "Equipo QA " + i, "SER-" + i, "SER-" + i);
		}
		seedCohort();
	}

	/** Sesiones heredadas: instancia vacia, todos los estados, con y sin energia, con y sin equipo y con baja. */
	private void seedCohort() {
		UUID batch = UUID.randomUUID();
		jdbc.update("""
				insert into energy_import_batch(id,source,source_scope,origin,checksum,original_ref,status,created_at,updated_at,version)
				values(?,'ENERLINK','','FILE','historico','private','COMPLETED',now(),now(),0)
				""", batch);
		String[] ids = equipment.stream().map(UUID::toString).toArray(String[]::new);
		jdbc.update("""
				insert into energy_session(id,source,source_scope,external_session_id,equipment_id,network,
				infrastructure_type,source_connector,started_at,start_date,energy_kwh,state,deleted_at,deletion_reason,
				revision,import_batch_id,source_approved,created_at,updated_at,version)
				select gen_random_uuid(),'ENERLINK','',n::text,
				  case when n % 10 = 3 then null else (array[?,?,?])[1 + n % 3]::uuid end,
				  case when n % 10 = 3 then null else 'JAC' end, case when n % 10 = 3 then null else 'CHARGING_STATION' end, 'CCS',
				  timestamptz '2026-06-20 12:00:00+00' + n * interval '2 hours',
				  ((timestamptz '2026-06-20 12:00:00+00' + n * interval '2 hours') at time zone 'America/Guayaquil')::date,
				  case when n % 13 = 0 then null else (n % 97)::numeric / 10 end,
				  case n % 10 when 0 then 'TEST' when 2 then 'AWAITING_APPROVAL' when 3 then 'PENDING_LINK' else 'VALIDATED' end,
				  case when n % 10 = 1 then now() end, case when n % 10 = 1 then 'Baja QA' end,
				  1,?,false,now(),now(),0
				from generate_series(1,2000) n
				""", ids[0], ids[1], ids[2], batch);
	}

	private record Window(String from, String to) { }

	private static final List<Window> WINDOWS = List.of(
			new Window("2026-06-20", "2026-06-30"),
			new Window("2026-07-01", "2026-12-01"),
			new Window("2026-12-01", "2026-12-02"),
			new Window("2026-06-20", "2026-12-31"));

	private MockHttpServletRequestBuilder summary(Window window, UUID equipmentId) {
		var request = get("/api/v1/energy/summary").param("from", window.from()).param("to", window.to());
		return equipmentId == null ? request : request.param("equipmentId", equipmentId.toString());
	}

	private String where(Window window, UUID equipmentId) {
		return OFFICIAL + " and start_date >= date '" + window.from() + "' and start_date < date '" + window.to() + "'"
				+ (equipmentId == null ? "" : " and equipment_id = '" + equipmentId + "'");
	}

	@Test
	void theDashboardMatchesTheIndependentCountForEveryWindowAndEquipmentIncludingTheProtectedPeriod() throws Exception {
		List<UUID> scopes = new java.util.ArrayList<>();
		scopes.add(null);
		scopes.addAll(equipment);
		for (Window window : WINDOWS) {
			for (UUID scope : scopes) {
				long sessions = jdbc.queryForObject("select count(*) from energy_session where " + where(window, scope),
						Long.class);
				BigDecimal energy = jdbc.queryForObject(
						"select coalesce(sum(energy_kwh), 0) from energy_session where " + where(window, scope),
						BigDecimal.class);
				String body = mvc.perform(summary(window, scope).cookie(cookies.get(Role.GERENTE)))
						.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
				assertThat(JsonPath.<Integer>read(body, "$.official.sessions").longValue())
						.as("sesiones %s %s", window, scope).isEqualTo(sessions);
				assertThat(new BigDecimal(JsonPath.read(body, "$.official.energyKwh").toString()))
						.as("kWh %s %s", window, scope).isEqualByComparingTo(energy);
			}
		}
		// Hay datos reales en el periodo protegido: la comparacion no es vacia.
		assertThat(jdbc.queryForObject("select count(*) from energy_session where " + where(WINDOWS.get(1), null),
				Long.class)).isGreaterThan(500);
	}

	@Test
	void pendingAndReviewedSessionsContributeZeroToTheOfficialFigures() throws Exception {
		Window all = WINDOWS.get(3);
		// Las pendientes y por aprobar son operativas: las ven administradores y analistas.
		String body = mvc.perform(summary(all, null).cookie(cookies.get(Role.ANALISTA))).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		long official = JsonPath.<Integer>read(body, "$.official.sessions").longValue();
		assertThat(official).isEqualTo(jdbc.queryForObject(
				"select count(*) from energy_session where " + where(all, null), Long.class));
		// Las pendientes de vinculo, por aprobar y de prueba se informan aparte y no suman al total oficial.
		long pending = jdbc.queryForObject("select count(*) from energy_session where state = 'PENDING_LINK' "
				+ "and deleted_at is null and start_date >= date '2026-06-20' and start_date < date '2026-12-31'", Long.class);
		assertThat(pending).isPositive();
		assertThat(JsonPath.<Integer>read(body, "$.pendingLink.sessions").longValue()).isEqualTo(pending);
		assertThat(jdbc.queryForObject("select count(*) from energy_session where state <> 'VALIDATED' and "
				+ OFFICIAL.replace("state = 'VALIDATED' and ", ""), Long.class)).isPositive();
	}

	@Test
	void theExcelReportShowsTheSameTotalsAsTheDashboard() throws Exception {
		Window window = WINDOWS.get(1);
		long sessions = jdbc.queryForObject("select count(*) from energy_session where " + where(window, null), Long.class);
		BigDecimal energy = jdbc.queryForObject(
				"select coalesce(sum(energy_kwh), 0) from energy_session where " + where(window, null), BigDecimal.class);
		byte[] xlsx = mvc.perform(get("/api/v1/energy/report").param("format", "XLSX").param("from", window.from())
				.param("to", window.to()).cookie(cookies.get(Role.ANALISTA))).andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", org.hamcrest.Matchers.allOf(
						org.hamcrest.Matchers.containsString("no-store"), org.hamcrest.Matchers.containsString("private"))))
				.andReturn().getResponse().getContentAsByteArray();
		Double reportedSessions = null;
		Double reportedEnergy = null;
		Double reportedWithoutEnergy = null;
		try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(xlsx))) {
			for (var row : book.getSheet("Resumen")) {
				if (row.getCell(0) == null || row.getCell(1) == null) {
					continue;
				}
				if ("Sesiones".equals(row.getCell(0).getStringCellValue())) {
					reportedSessions = row.getCell(1).getNumericCellValue();
				}
				// Con sesiones sin energia informada el informe rotula la suma como «conocida» (D10, D11).
				if ("Energía conocida (kWh)".equals(row.getCell(0).getStringCellValue())) {
					reportedEnergy = row.getCell(1).getNumericCellValue();
				}
				if ("Sesiones sin energía informada".equals(row.getCell(0).getStringCellValue())) {
					reportedWithoutEnergy = row.getCell(1).getNumericCellValue();
				}
			}
		}
		long withoutEnergy = jdbc.queryForObject("select count(*) from energy_session where " + where(window, null)
				+ " and energy_kwh is null", Long.class);
		assertThat(withoutEnergy).isPositive();
		assertThat(reportedWithoutEnergy).isEqualTo((double) withoutEnergy);
		assertThat(reportedSessions).isEqualTo((double) sessions);
		assertThat(BigDecimal.valueOf(reportedEnergy)).isEqualByComparingTo(energy);
	}

	@Test
	void everyRoleReadsButOnlyAdministratorsAndAnalystsImportOrDecide() throws Exception {
		Window window = WINDOWS.get(1);
		for (Role role : Role.values()) {
			mvc.perform(summary(window, null).cookie(cookies.get(role))).andExpect(status().isOk());
			mvc.perform(get("/api/v1/energy/sessions").cookie(cookies.get(role))).andExpect(status().isOk());
		}
		for (Role role : new Role[] { Role.GERENTE, Role.SUPERVISOR, Role.ASISTENTE }) {
			mvc.perform(get("/api/v1/energy/imports").cookie(cookies.get(role))).andExpect(status().isForbidden());
			mvc.perform(get("/api/v1/energy/physical-reviews").cookie(cookies.get(role))).andExpect(status().isForbidden());
			mvc.perform(post("/api/v1/energy/sessions/link-pending").with(xsrf()).cookie(cookies.get(role)))
					.andExpect(status().isForbidden());
		}
		for (Role role : new Role[] { Role.ADMINISTRADOR, Role.ANALISTA }) {
			mvc.perform(get("/api/v1/energy/imports").cookie(cookies.get(role))).andExpect(status().isOk());
			mvc.perform(get("/api/v1/energy/physical-reviews").cookie(cookies.get(role))).andExpect(status().isOk());
		}
	}

	@Test
	void noResponseExposesThePrivateReferenceToTheOriginalFile() throws Exception {
		String text = "ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n"
				+ "8362\t15-06-2027 10:00:00\t15-06-2027 11:00:00\tPlaza\tCarga\tCCS\t20\n";
		String created = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "sample.tsv", "text/tab-separated-values",
						text.getBytes(StandardCharsets.UTF_8)))
				.param("source", "ENERLINK").param("scope", "AUTOEASTERN").with(xsrf())
				.cookie(cookies.get(Role.ANALISTA))).andExpect(status().isAccepted()).andReturn().getResponse()
				.getContentAsString();
		String id = JsonPath.read(created, "$.id");
		String storedRef = originals.keySet().iterator().next();
		String detail = mvc.perform(get("/api/v1/energy/imports/" + id).cookie(cookies.get(Role.ANALISTA)))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		String history = mvc.perform(get("/api/v1/energy/imports").cookie(cookies.get(Role.ANALISTA)))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		for (String body : List.of(created, detail, history)) {
			assertThat(body).doesNotContain(storedRef).doesNotContain("originalRef").doesNotContain("original_ref");
		}
	}
}
