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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.math.BigDecimal;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;
import com.jayway.jsonpath.JsonPath;

/** Contrato de portal tanto para archivo como para pegado, en entorno aislado. */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkImportContractTest {
	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final String TEXT = "ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n"
			+ "8362\t15-06-2026 10:00:00\t15-06-2026 11:00:00\tPlaza\tCarga\tCCS\t20\n";
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@MockitoBean FileStorage storage;
	private final Map<String, byte[]> originals = new ConcurrentHashMap<>();
	private Cookie analyst;
	private Cookie manager;

	@BeforeEach
	void setup() throws Exception {
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch, "
				+ "asset_enerlink_portal_identity, asset_equipment CASCADE");
		for (Role role : new Role[] { Role.ANALISTA, Role.GERENTE }) {
			String password = encoder.encode(PASSWORD);
			UserAccount user = UserAccount.create(new Email(role.name().toLowerCase() + "@qa014.example.test"), "QA " + role, Set.of(role), password);
			user.changePassword(password);
			users.save(user);
		}
		analyst = login(mvc, "analista@qa014.example.test", PASSWORD);
		manager = login(mvc, "gerente@qa014.example.test", PASSWORD);
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String ref = "qa/" + UUID.randomUUID();
			originals.put(ref, ((byte[]) invocation.getArgument(2)).clone());
			return ref;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> originals.get(invocation.getArgument(0)));
	}

	@ParameterizedTest
	@CsvSource({ "2026-07-01,FILE", "2026-07-01,PASTE", "2026-12-01,FILE", "2026-12-01,PASTE" })
	void wallboxRemainsAvailableWithinEnerlinkProtectedPeriod(String date, String mode) throws Exception {
		UUID equipment = UUID.randomUUID();
		jdbc.update("""
				insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
				usage_status,uid_puk,admin_status,schedule_mode,created_at,updated_at,version)
				values(?,'KIA','CHARGING_POINT','WALLBOX','QA Wallbox','WB-QA-014',?,'FREE','PUK-QA-014',1,'NOT_DEFINED',now(),now(),0)
				""", equipment, "204518");
		String text = "Serial number\tCharger\tSession id\tStart\tEnd\tEnergy (kWh)\n"
				+ "WB-QA-014\tQA\tWB-014\t" + date + " 08:00:00\t" + date + " 09:00:00\t8\n";
		for (int i = 0; i < 2; i++) {
			String response;
			if (mode.equals("FILE")) {
				response = mvc.perform(multipart("/api/v1/energy/imports").file(new MockMultipartFile("file", "wallbox.csv",
						"text/csv", text.getBytes(StandardCharsets.UTF_8))).param("source", "WALLBOX").with(xsrf()).cookie(analyst))
						.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
			} else {
				String escaped = text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
				response = mvc.perform(post("/api/v1/energy/imports/paste").with(xsrf()).cookie(analyst)
						.contentType(MediaType.APPLICATION_JSON).content("{\"source\":\"WALLBOX\",\"text\":\"" + escaped + "\"}"))
						.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
			}
			String id = JsonPath.read(response, "$.id"); waitStatus(id, "READY"); confirm(id);
			if (i == 1) assertThat(jdbc.queryForObject("select applied_rows from energy_import_batch where id=?", Integer.class,
					UUID.fromString(id))).isZero();
		}
		assertThat(jdbc.queryForObject("select start_date from energy_session where source='WALLBOX'", java.time.LocalDate.class))
				.isEqualTo(java.time.LocalDate.parse(date));
		mvc.perform(get("/api/v1/energy/summary").param("from", date).param("to", java.time.LocalDate.parse(date).plusDays(1).toString())
				.cookie(analyst)).andExpect(status().isOk()).andExpect(jsonPath("$.official.sessions").value(1))
				.andExpect(jsonPath("$.official.energyKwh").value(8));
	}

	@Test
	void portalIsRequiredAndExactForBothEntryMethods() throws Exception {
		for (String scope : new String[] { "", "autoeastern", "otro" }) {
			String expected = scope.isEmpty() ? "ENERLINK_PORTAL_REQUIRED" : "ENERLINK_PORTAL_INVALID";
			mvc.perform(multipart("/api/v1/energy/imports").file(file()).param("source", "ENERLINK")
					.param("scope", scope).with(xsrf()).cookie(analyst))
					.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(expected));
			mvc.perform(post("/api/v1/energy/imports/paste").with(xsrf()).cookie(analyst).contentType(MediaType.APPLICATION_JSON)
					.content(paste(scope))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(expected));
		}
		assertThat(jdbc.queryForObject("select count(*) from energy_import_batch", Integer.class)).isZero();
	}

	@Test
	void acceptedPortalIsPreservedInFilePasteAndHistory() throws Exception {
		mvc.perform(multipart("/api/v1/energy/imports").file(file()).param("source", "ENERLINK")
				.param("scope", "AUTOEASTERN").with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andExpect(jsonPath("$.scope").value("AUTOEASTERN"));
		mvc.perform(post("/api/v1/energy/imports/paste").with(xsrf()).cookie(analyst).contentType(MediaType.APPLICATION_JSON)
				.content(paste("JAC_ECUADOR"))).andExpect(status().isAccepted()).andExpect(jsonPath("$.scope").value("JAC_ECUADOR"));
		String history = mvc.perform(get("/api/v1/energy/imports").cookie(analyst)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertThat(history).contains("AUTOEASTERN", "JAC_ECUADOR").doesNotContain("qa/");
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
		while (System.nanoTime() < deadline && jdbc.queryForObject(
				"select count(*) from energy_import_batch where status = 'PARSING'", Integer.class) > 0) Thread.sleep(50);
		assertThat(jdbc.queryForObject("select count(*) from energy_import_batch where status = 'PARSING'", Integer.class)).isZero();
	}

	@ParameterizedTest
	@CsvSource({ "AUTOEASTERN,FILE", "AUTOEASTERN,PASTE", "JAC_ECUADOR,FILE", "JAC_ECUADOR,PASTE",
			"KIA_ECUADOR,FILE", "KIA_ECUADOR,PASTE" })
	void eachPortalWorksWithBothInputModes(String portal, String mode) throws Exception {
		String response;
		if (mode.equals("FILE")) {
			response = mvc.perform(multipart("/api/v1/energy/imports").file(file()).param("source", "ENERLINK")
					.param("scope", portal).with(xsrf()).cookie(analyst)).andExpect(status().isAccepted())
					.andExpect(jsonPath("$.scope").value(portal)).andReturn().getResponse().getContentAsString();
		} else {
			response = mvc.perform(post("/api/v1/energy/imports/paste").with(xsrf()).cookie(analyst)
					.contentType(MediaType.APPLICATION_JSON).content(paste(portal))).andExpect(status().isAccepted())
					.andExpect(jsonPath("$.scope").value(portal)).andReturn().getResponse().getContentAsString();
		}
		String id = JsonPath.read(response, "$.id"); waitStatus(id, "READY");
		mvc.perform(get("/api/v1/energy/imports/" + id).cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.scope").value(portal));
		String history = mvc.perform(get("/api/v1/energy/imports").cookie(analyst)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertThat(history).contains(portal).doesNotContain("qa/");
	}

	@ParameterizedTest
	@CsvSource({ "15-06-2026,FILE", "15-06-2026,PASTE", "15-06-2027,FILE", "15-06-2027,PASTE" })
	void sameExternalIdResolvesToDifferentVerifiedEquipmentAcrossPortalsAndReimportsAreIdempotent(String date, String mode) throws Exception {
		UUID first = seedEquipmentAndIdentity("AUTOEASTERN");
		UUID second = seedEquipmentAndIdentity("JAC_ECUADOR");
		String sample = TEXT.replace("15-06-2026", date);
		String a = uploadMode("AUTOEASTERN", sample, mode);
		String b = uploadMode("JAC_ECUADOR", sample.replace("CCS\t20", "CCS\t30"), mode);
		confirm(a); confirm(b);
		assertThat(jdbc.queryForObject("select equipment_id from energy_session where source_scope = 'AUTOEASTERN' and external_session_id = '8362'", UUID.class)).isEqualTo(first);
		assertThat(jdbc.queryForObject("select equipment_id from energy_session where source_scope = 'JAC_ECUADOR' and external_session_id = '8362'", UUID.class)).isEqualTo(second);
		assertThat(jdbc.queryForObject("select energy_kwh from energy_session where equipment_id = ?", BigDecimal.class, first)).isEqualByComparingTo("20");
		assertThat(jdbc.queryForObject("select energy_kwh from energy_session where equipment_id = ?", BigDecimal.class, second)).isEqualByComparingTo("30");
		assertThat(jdbc.queryForObject("select sum(energy_kwh) from energy_session where external_session_id = '8362'", BigDecimal.class))
				.isEqualByComparingTo("50");
		assertDashboard(date, null, 2, 50);
		assertDashboard(date, first, 1, 20);
		assertDashboard(date, second, 1, 30);
		String againA = uploadMode("AUTOEASTERN", sample, mode);
		String againB = uploadMode("JAC_ECUADOR", sample.replace("CCS\t20", "CCS\t30"), mode);
		confirm(againA); confirm(againB);
		assertThat(jdbc.queryForObject("select sum(applied_rows) from energy_import_batch where id in (?,?)", Integer.class,
				UUID.fromString(againA), UUID.fromString(againB))).isZero();
		assertThat(jdbc.queryForObject("select count(*) from energy_session where external_session_id = '8362'", Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("select sum(energy_kwh) from energy_session where external_session_id = '8362'", BigDecimal.class))
				.isEqualByComparingTo("50");
		assertDashboard(date, null, 2, 50);
		assertDashboard(date, first, 1, 20);
		assertDashboard(date, second, 1, 30);
		if (date.equals("15-06-2027") && mode.equals("FILE")) assertGlobalReports("2027-06-15", "2027-06-16");
	}

	private void assertGlobalReports(String from, String to) throws Exception {
		byte[] xlsx = mvc.perform(get("/api/v1/energy/report").param("format", "XLSX").param("from", from).param("to", to)
				.cookie(analyst)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(xlsx))) {
			var summary = book.getSheet("Resumen");
			Double sessions = null; Double energy = null;
			for (var row : summary) {
				if (row.getCell(0) == null || row.getCell(1) == null) continue;
				if ("Sesiones".equals(row.getCell(0).getStringCellValue())) sessions = row.getCell(1).getNumericCellValue();
				if ("Energía (kWh)".equals(row.getCell(0).getStringCellValue())) energy = row.getCell(1).getNumericCellValue();
			}
			assertThat(sessions).isEqualTo(2d);
			assertThat(energy).isEqualTo(50d);
		}
		byte[] pdf = mvc.perform(get("/api/v1/energy/report").param("format", "PDF").param("from", from).param("to", to)
				.cookie(manager)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		try (var reader = new org.openpdf.text.pdf.PdfReader(pdf)) {
			var extractor = new org.openpdf.text.pdf.parser.PdfTextExtractor(reader);
			StringBuilder content = new StringBuilder();
			for (int page = 1; page <= reader.getNumberOfPages(); page++) content.append(extractor.getTextFromPage(page));
			assertThat(content.toString()).contains("50");
		}
	}

	private void assertDashboard(String date, UUID equipment, int count, int energy) throws Exception {
		String year = date.substring(6);
		var request = get("/api/v1/energy/summary").param("from", year + "-06-15").param("to", year + "-06-16");
		if (equipment != null) request.param("equipmentId", equipment.toString());
		mvc.perform(request.cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.official.sessions").value(count)).andExpect(jsonPath("$.official.energyKwh").value(energy));
	}

	private UUID seedEquipmentAndIdentity(String portal) {
		UUID equipment = UUID.randomUUID();
		jdbc.update("""
				insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
				admin_status,schedule_mode,created_at,updated_at,version)
				values(?,'JAC','CHARGING_STATION','BENNY','QA014',?,?,1,'NOT_DEFINED',now(),now(),0)
				""", equipment, equipment.toString(), equipment.toString());
		seedIdentity(portal, equipment);
		return equipment;
	}
	private void seedIdentity(String portal, UUID equipment) {
		jdbc.update("""
				insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,normalized_asset,
				normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at,version)
				values(?,?,?,'Plaza','Carga','PLAZA','CARGA','VERIFIED',?,now(),'QA',now(),now(),0)
				""", UUID.randomUUID(), portal, equipment, UUID.randomUUID());
	}

	@ParameterizedTest
	@ValueSource(strings = { "VALIDATED", "TEST", "DELETED" })
	void samePhysicalSessionAcrossPortalsIsQuarantinedForReview(String originalCondition) throws Exception {
		UUID equipment = seedEquipmentAndIdentity("AUTOEASTERN");
		seedIdentity("JAC_ECUADOR", equipment);
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		confirm(upload("AUTOEASTERN", sample));
		if (originalCondition.equals("TEST")) jdbc.update("update energy_session set state='TEST', version=version+1");
		if (originalCondition.equals("DELETED")) jdbc.update("update energy_session set deleted_at=now(), deletion_reason='QA', version=version+1");
		String other = upload("JAC_ECUADOR", sample.replace("CCS\t20", "CCS\t30"));
		String preview = mvc.perform(get("/api/v1/energy/imports/" + other + "/rows").cookie(analyst))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		assertThat(preview).contains("POSSIBLE_PHYSICAL_MATCH");
		confirm(other);
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select status from energy_physical_review where source_scope='JAC_ECUADOR' and external_session_id='8362'", String.class))
				.isEqualTo("PENDING");
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review_candidate", Integer.class)).isEqualTo(1);
		UUID review = jdbc.queryForObject("select id from energy_physical_review", UUID.class);
		UUID original = jdbc.queryForObject("select id from energy_session", UUID.class);
		String originalState = jdbc.queryForObject("select state from energy_session where id=?", String.class, original);
		String body = "{\"version\":0,\"decision\":\"DUPLICATE\",\"reason\":\"Cotejada\",\"originalSessionId\":\"" + original + "\"}";
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/decision").with(xsrf()).cookie(manager)
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
		for (int i = 0; i < 2; i++) {
			mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/decision").with(xsrf()).cookie(analyst)
					.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value("DUPLICATE"));
		}
		assertThat(jdbc.queryForObject("select state from energy_session where id=?", String.class, original)).isEqualTo(originalState);
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select deleted_at is not null from energy_session where id=?", Boolean.class, original))
				.isEqualTo(originalCondition.equals("DELETED"));
		String again = upload("JAC_ECUADOR", sample.replace("CCS\t20", "CCS\t30"));
		confirm(again);
		assertThat(jdbc.queryForObject("select applied_rows from energy_import_batch where id=?", Integer.class, UUID.fromString(again))).isZero();
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review where status='DUPLICATE'", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review_occurrence where review_id=?", Integer.class, review)).isEqualTo(2);
	}

	@Test
	void reviewKeepsZeroDistinctFromMissingEnergyAndShowsAvailableEnd() throws Exception {
		UUID equipment = seedEquipmentAndIdentity("AUTOEASTERN"); seedIdentity("JAC_ECUADOR", equipment);
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		confirm(upload("AUTOEASTERN", sample.replace("CCS\t20", "CCS\t0")));
		String missing = sample.replace("\t15-06-2027 11:00:00\t", "\t\t").replace("CCS\t20", "CCS\t");
		confirm(upload("JAC_ECUADOR", missing));
		UUID review = jdbc.queryForObject("select id from energy_physical_review", UUID.class);
		mvc.perform(get("/api/v1/energy/physical-reviews/" + review).cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.energyKwh").doesNotExist())
				.andExpect(jsonPath("$.endedAt").doesNotExist())
				.andExpect(jsonPath("$.candidates[0].energyKwh").value(0))
				.andExpect(jsonPath("$.candidates[0].endedAt").exists());
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
	}

	@Test
	void staleCandidateRequiresNewReviewBeforeDecision() throws Exception {
		UUID equipment = seedEquipmentAndIdentity("AUTOEASTERN"); seedIdentity("JAC_ECUADOR", equipment);
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		confirm(upload("AUTOEASTERN", sample)); confirm(upload("JAC_ECUADOR", sample));
		UUID review = jdbc.queryForObject("select id from energy_physical_review", UUID.class);
		UUID original = jdbc.queryForObject("select id from energy_session", UUID.class);
		jdbc.update("update energy_session set version=version+1 where id=?", original);
		String body = "{\"version\":0,\"decision\":\"DUPLICATE\",\"reason\":\"Revisada\",\"originalSessionId\":\"" + original + "\"}";
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/decision").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_STALE"));
		assertThat(jdbc.queryForObject("select status from energy_physical_review where id=?", String.class, review)).isEqualTo("PENDING");
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/refresh").with(xsrf()).cookie(manager)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/refresh").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review_candidate_history where review_id=? and review_version=0", Integer.class, review)).isEqualTo(1);
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/decision").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content(body.replace("\"version\":0", "\"version\":1")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DUPLICATE"));
	}

	@Test
	void refreshedReviewWithoutCandidatesStaysPending() throws Exception {
		UUID equipment = seedEquipmentAndIdentity("AUTOEASTERN"); seedIdentity("JAC_ECUADOR", equipment);
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		confirm(upload("AUTOEASTERN", sample)); confirm(upload("JAC_ECUADOR", sample));
		UUID review = jdbc.queryForObject("select id from energy_physical_review", UUID.class);
		jdbc.update("update energy_session set started_at=started_at + interval '1 hour', version=version+1");
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/refresh").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.candidates.length()").value(0));
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/decision").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"version\":1,\"decision\":\"DISTINCT\",\"reason\":\"Sin evidencia\"}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_INSUFFICIENT_EVIDENCE"));
		assertThat(jdbc.queryForObject("select status from energy_physical_review where id=?", String.class, review)).isEqualTo("PENDING");
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
	}

	@Test
	void distinctDecisionAppliesTheRetainedReadingOnce() throws Exception {
		UUID equipment = seedEquipmentAndIdentity("AUTOEASTERN");
		seedIdentity("JAC_ECUADOR", equipment);
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		confirm(upload("AUTOEASTERN", sample));
		String other = upload("JAC_ECUADOR", sample.replace("CCS\t20", "CCS\t30"));
		confirm(other);
		UUID review = jdbc.queryForObject("select id from energy_physical_review", UUID.class);
		String body = "{\"version\":0,\"decision\":\"DISTINCT\",\"reason\":\"Dos cargas cotejadas\"}";
		for (int i = 0; i < 2; i++) {
			mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/decision").with(xsrf()).cookie(analyst)
					.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value("DISTINCT"));
		}
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("select sum(energy_kwh) from energy_session", BigDecimal.class)).isEqualByComparingTo("50");
		assertThat(jdbc.queryForObject("select applied_rows from energy_import_batch where id=?", Integer.class, UUID.fromString(other))).isEqualTo(1);
	}

	@Test
	void editCannotMoveASessionOntoAConflictingPhysicalReading() throws Exception {
		UUID equipment = seedEquipmentAndIdentity("AUTOEASTERN");
		seedIdentity("JAC_ECUADOR", equipment);
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		confirm(upload("AUTOEASTERN", sample));
		confirm(upload("JAC_ECUADOR", sample.replace("10:00:00", "12:00:00").replace("11:00:00", "13:00:00")));
		UUID id = jdbc.queryForObject("select id from energy_session where source_scope='JAC_ECUADOR'", UUID.class);
		Long version = jdbc.queryForObject("select version from energy_session where id=?", Long.class, id);
		mvc.perform(patch("/api/v1/energy/sessions/" + id).with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"version\":" + version + ",\"reason\":\"Corrección\",\"startedAt\":\"2027-06-15T10:00:00-05:00\"}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENERGY_PHYSICAL_EDIT_REQUIRES_REVIEW"))
				// El mensaje nombra la sesion con la que coincide y la salida, sin aplicar nada.
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.allOf(
						org.hamcrest.Matchers.containsString("sesión 8362 de Autoeastern"),
						org.hamcrest.Matchers.containsString("No se aplicó ningún cambio"),
						org.hamcrest.Matchers.containsString("dé de baja esta sesión"))));
		assertThat(jdbc.queryForObject("select started_at from energy_session where id=?", java.time.OffsetDateTime.class, id).toInstant())
				.isEqualTo(java.time.Instant.parse("2027-06-15T17:00:00Z"));
		assertThat(jdbc.queryForObject("select count(*) from energy_session_revision where session_id=?", Integer.class, id)).isZero();
	}

	@Test
	void concurrentConfirmationsAllowAtMostOneAutomaticPhysicalSession() throws Exception {
		UUID equipment = seedEquipmentAndIdentity("AUTOEASTERN");
		seedIdentity("JAC_ECUADOR", equipment);
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		String a = upload("AUTOEASTERN", sample);
		String b = upload("JAC_ECUADOR", sample);
		var gate = new java.util.concurrent.CountDownLatch(1);
		try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> { gate.await(); confirm(a); return null; });
			var second = pool.submit(() -> { gate.await(); confirm(b); return null; });
			gate.countDown();
			first.get(30, java.util.concurrent.TimeUnit.SECONDS);
			second.get(30, java.util.concurrent.TimeUnit.SECONDS);
		}
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review where status='PENDING'", Integer.class)).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void legacyLinkAndPortalImportDetectEachOtherInEitherOrder(boolean linkFirst) throws Exception {
		UUID equipment = seedEquipmentAndIdentity("JAC_ECUADOR");
		String sample = TEXT.replace("15-06-2026", "15-06-2027");
		confirm(upload("AUTOEASTERN", sample));
		jdbc.update("update energy_session set source_scope='' where source_scope='AUTOEASTERN'");
		jdbc.update("""
				insert into asset_external_identity(id,equipment_id,platform,scope,external_id,verified,verified_at,
				created_at,updated_at,version) values(?,?,'ENERLINK','Plaza','Carga',true,now(),now(),now(),0)
				""", UUID.randomUUID(), equipment);
		if (linkFirst) linkPending();
		confirm(upload("JAC_ECUADOR", sample));
		if (!linkFirst) linkPending();
		assertThat(jdbc.queryForObject("select count(*) from energy_session where equipment_id is not null", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review where status='PENDING'", Integer.class)).isEqualTo(1);
		if (!linkFirst) {
			assertThat(jdbc.queryForObject("select state from energy_session where source_scope=''", String.class)).isEqualTo("PENDING_LINK");
			assertThat(jdbc.queryForObject("select equipment_id from energy_session where source_scope=''", UUID.class)).isNull();
			mvc.perform(post("/api/v1/energy/sessions/link-pending").with(xsrf()).cookie(analyst))
					.andExpect(status().isOk()).andExpect(jsonPath("$.awaitingPhysicalReview").value(0))
					.andExpect(jsonPath("$.linked").value(0));
			assertThat(jdbc.queryForObject("select count(*) from energy_physical_review where status='PENDING'", Integer.class)).isEqualTo(1);
		}
	}

	private void linkPending() throws Exception {
		mvc.perform(post("/api/v1/energy/sessions/link-pending").with(xsrf()).cookie(analyst)).andExpect(status().isOk());
	}
	private String upload(String portal, String text) throws Exception {
		String response = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "sample.tsv", "text/tab-separated-values", text.getBytes(StandardCharsets.UTF_8)))
				.param("source", "ENERLINK").param("scope", portal).with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(response, "$.id");
		waitStatus(id, "READY");
		return id;
	}
	private String uploadMode(String portal, String text, String mode) throws Exception {
		if (mode.equals("FILE")) return upload(portal, text);
		String escaped = text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
		String response = mvc.perform(post("/api/v1/energy/imports/paste").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"source\":\"ENERLINK\",\"scope\":\"" + portal + "\",\"text\":\"" + escaped + "\"}"))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(response, "$.id"); waitStatus(id, "READY"); return id;
	}

	@Test
	void changingPortalCreatesOneRecoverableSuccessorAndMakesOldPreviewReadOnly() throws Exception {
		String original = upload("AUTOEASTERN", TEXT);
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, UUID.fromString(original));
		String request = "{\"scope\":\"JAC_ECUADOR\",\"version\":" + version + "}";
		String first = mvc.perform(post("/api/v1/energy/imports/" + original + "/portal-preview").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isAccepted())
				.andExpect(jsonPath("$.scope").value("JAC_ECUADOR")).andReturn().getResponse().getContentAsString();
		String successor = JsonPath.read(first, "$.id");
		waitStatus(successor, "READY");
		String repeated = mvc.perform(post("/api/v1/energy/imports/" + original + "/portal-preview").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isAccepted())
				.andReturn().getResponse().getContentAsString();
		assertThat((String) JsonPath.read(repeated, "$.id")).isEqualTo(successor);
		mvc.perform(post("/api/v1/energy/imports/" + original + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMPORT_BATCH_SUPERSEDED"));
		UUID oldRow = jdbc.queryForObject("select id from energy_import_row where batch_id=?", UUID.class, UUID.fromString(original));
		mvc.perform(put("/api/v1/energy/imports/" + original + "/rows/decision").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"rowIds\":[\"" + oldRow + "\"],\"test\":true}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMPORT_BATCH_SUPERSEDED"));
		mvc.perform(get("/api/v1/energy/imports/" + original).cookie(analyst)).andExpect(status().isOk());
	}

	@Test
	void concurrentRetriesOfFailedSuccessorReuseOnePreparation() throws Exception {
		String original = upload("AUTOEASTERN", TEXT);
		Long version = jdbc.queryForObject("select version from energy_import_batch where id=?", Long.class, UUID.fromString(original));
		String body = "{\"scope\":\"JAC_ECUADOR\",\"version\":" + version + "}";
		String response = mvc.perform(post("/api/v1/energy/imports/" + original + "/portal-preview").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isAccepted())
				.andReturn().getResponse().getContentAsString();
		String successor = JsonPath.read(response, "$.id"); waitStatus(successor, "READY");
		UUID successorId = UUID.fromString(successor);
		jdbc.update("delete from energy_import_row where batch_id=?", successorId);
		jdbc.update("update energy_import_batch set status='FAILED', failure_code='IMPORT_INTERRUPTED', failure_message='QA', version=version+1 where id=?", successorId);
		var gate = new java.util.concurrent.CountDownLatch(1);
		try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> { gate.await(); return mvc.perform(post("/api/v1/energy/imports/" + original + "/portal-preview")
					.with(xsrf()).cookie(analyst).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isAccepted())
					.andReturn().getResponse().getContentAsString(); });
			var second = pool.submit(() -> { gate.await(); return mvc.perform(post("/api/v1/energy/imports/" + original + "/portal-preview")
					.with(xsrf()).cookie(analyst).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isAccepted())
					.andReturn().getResponse().getContentAsString(); });
			gate.countDown();
			assertThat((String) JsonPath.read(first.get(30, java.util.concurrent.TimeUnit.SECONDS), "$.id")).isEqualTo(successor);
			assertThat((String) JsonPath.read(second.get(30, java.util.concurrent.TimeUnit.SECONDS), "$.id")).isEqualTo(successor);
		}
		waitStatus(successor, "READY");
		assertThat(jdbc.queryForObject("select count(*) from energy_import_row where batch_id=?", Integer.class, successorId)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_import_succession where predecessor_id=?", Integer.class, UUID.fromString(original))).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from audit_event where action='ENERGY_IMPORT_PREVIEW_READY' and entity_id=?", Integer.class, successorId)).isEqualTo(2);
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isZero();
	}

	@Test
	void legacyPartialContinuationProcessesOnlyMissingRowsAndPreservesTerminalOutcomes() throws Exception {
		String report = TEXT + "8363\t15-06-2026 12:00:00\t15-06-2026 13:00:00\tPlaza\tCarga\tCCS\t30\n";
		String predecessor = upload("AUTOEASTERN", report);
		UUID id = UUID.fromString(predecessor);
		jdbc.update("update energy_import_row set outcome='UNCHANGED' where batch_id=? and row_number=2", id);
		jdbc.update("update energy_import_batch set source_scope='', status='FAILED', confirmed_at=now(), applied_rows=99, version=version+1 where id=?", id);
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, id);
		String response = mvc.perform(post("/api/v1/energy/imports/" + predecessor + "/portal-preview").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"JAC_ECUADOR\",\"version\":" + version + "}"))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String successor = JsonPath.read(response, "$.id");
		waitStatus(successor, "READY");
		assertThat(jdbc.queryForList("select row_number from energy_import_row where batch_id=?", Integer.class,
				UUID.fromString(successor))).containsExactly(3);
		assertThat(jdbc.queryForObject("select outcome from energy_import_row where batch_id=? and row_number=2", String.class, id)).isEqualTo("UNCHANGED");
		confirm(successor);
		assertThat(jdbc.queryForList("select external_session_id from energy_session", String.class)).containsExactly("8363");
	}

	@Test
	void legacyContinuationDetectsDuplicateIdAgainstAlreadyTerminalRows() throws Exception {
		String predecessor = upload("AUTOEASTERN", TEXT + "8362\t15-06-2026 12:00:00\t\tPlaza\tCarga\tCCS\t30\n");
		UUID id = UUID.fromString(predecessor);
		jdbc.update("update energy_import_row set outcome='SKIPPED' where batch_id=? and row_number=2", id);
		jdbc.update("update energy_import_batch set source_scope='', status='FAILED', confirmed_at=now(), version=version+1 where id=?", id);
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, id);
		String response = mvc.perform(post("/api/v1/energy/imports/" + predecessor + "/portal-preview").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"JAC_ECUADOR\",\"version\":" + version + "}"))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String successor = JsonPath.read(response, "$.id");
		waitStatus(successor, "READY");
		assertThat(jdbc.queryForObject("select classification from energy_import_row where batch_id=? and row_number=3", String.class,
				UUID.fromString(successor))).isEqualTo("DUPLICATE");
		confirm(successor);
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isZero();
	}

	@Test
	void protectedLegacyPartialRejectsRetryAndContinuationWithoutAdditionalWrites() throws Exception {
		String report = TEXT + "8363\t01-07-2026 10:00:00\t\tPlaza\tCarga\tCCS\t30\n";
		String predecessor = upload("AUTOEASTERN", report);
		UUID id = UUID.fromString(predecessor);
		jdbc.update("update energy_import_row set outcome='SKIPPED' where batch_id=? and row_number=2", id);
		jdbc.update("update energy_import_batch set source_scope='', status='FAILED', confirmed_at=now(), applied_rows=1, version=version+1 where id=?", id);
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, id);
		String body = "{\"version\":" + version + "}";
		mvc.perform(post("/api/v1/energy/imports/" + predecessor + "/retry").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ENERLINK_PERIOD_PROTECTED"));
		mvc.perform(post("/api/v1/energy/imports/" + predecessor + "/portal-preview").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"JAC_ECUADOR\",\"version\":" + version + "}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENERLINK_PERIOD_PROTECTED"));
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select outcome from energy_import_row where batch_id=? and row_number=2", String.class, id)).isEqualTo("SKIPPED");
		assertThat(jdbc.queryForObject("select count(*) from energy_import_succession", Integer.class)).isZero();
	}

	@Test
	void alteredOriginalBlocksConfirmationAndRecordsIncompleteEvaluation() throws Exception {
		String batch = upload("AUTOEASTERN", TEXT);
		UUID id = UUID.fromString(batch);
		String reference = jdbc.queryForObject("select original_ref from energy_import_batch where id=?", String.class, id);
		originals.put(reference, "alterado".getBytes(StandardCharsets.UTF_8));
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, id);
		mvc.perform(post("/api/v1/energy/imports/" + batch + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENERLINK_ORIGINAL_UNVERIFIED"));
		assertThat(jdbc.queryForObject("select evaluation_state from energy_import_protection where batch_id=?", String.class, id)).isEqualTo("INCOMPLETE");
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isZero();
	}
	private void confirm(String id) throws Exception {
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, UUID.fromString(id));
		mvc.perform(post("/api/v1/energy/imports/" + id + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isAccepted());
		waitStatus(id, "COMPLETED");
	}

	@ParameterizedTest
	@ValueSource(strings = { "01-07-2026", "30-11-2026" })
	void protectedDayBlocksWholeMixedBatchEvenForInvalidRow(String day) throws Exception {
		String report = TEXT.replace("15-06-2026", "30-06-2026")
				+ "\t" + day + " 00:30:00\tincorrecto\tPlaza\tCarga\tCCS\tmal\n";
		String batch = upload("AUTOEASTERN", report);
		assertThat(jdbc.queryForObject("select declared_start_date from energy_import_row where batch_id = ? and row_number = 3",
				java.time.LocalDate.class, UUID.fromString(batch))).isEqualTo(java.time.LocalDate.parse(
				day.equals("01-07-2026") ? "2026-07-01" : "2026-11-30"));
		mvc.perform(get("/api/v1/energy/imports/" + batch).cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.protectedPeriod.fromInclusive").value("2026-07-01"))
				.andExpect(jsonPath("$.protectedPeriod.toExclusive").value("2026-12-01"))
				.andExpect(jsonPath("$.protectedPeriod.blockedRowCount").value(1));
		mvc.perform(get("/api/v1/energy/imports/" + batch + "/rows").param("protected", "true").param("size", "1")
				.cookie(analyst)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].rowNumber").value(3)).andExpect(jsonPath("$.content[0].protectedPeriod").value(true));
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, UUID.fromString(batch));
		mvc.perform(post("/api/v1/energy/imports/" + batch + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENERLINK_PERIOD_PROTECTED"));
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select protected_rows from energy_import_protection where batch_id = ?",
				Integer.class, UUID.fromString(batch))).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "30-06-2026", "01-12-2026", "02-12-2026" })
	void daysOutsideProtectedIntervalRemainAllowed(String day) throws Exception {
		String batch = upload("AUTOEASTERN", TEXT.replace("15-06-2026", day));
		confirm(batch);
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
	}

	@Test
	void previousEvaluationAllowsDecemberFirstAndDiscardedBatchCanBeReimported() throws Exception {
		String report = TEXT.replace("15-06-2026", "01-12-2026");
		String originalId = upload("AUTOEASTERN", report);
		UUID id = UUID.fromString(originalId);
		jdbc.update("update energy_import_protection set policy_version=1, protected_rows=1 where batch_id=?", id);
		jdbc.update("""
				insert into energy_import_protected_row(batch_id, row_number, declared_start_date)
				values (?, 2, date '2026-12-01')
				""", id);
		mvc.perform(get("/api/v1/energy/imports/" + originalId).cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.protectedPeriod.blockedRowCount").value(0));
		mvc.perform(get("/api/v1/energy/imports/" + originalId + "/rows").cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.content[0].protectedPeriod").value(false));
		mvc.perform(get("/api/v1/energy/imports/" + originalId + "/rows").param("protected", "true").cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));

		Long version = jdbc.queryForObject("select version from energy_import_batch where id=?", Long.class, id);
		mvc.perform(post("/api/v1/energy/imports/" + originalId + "/discard").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isOk());
		String replacement = upload("AUTOEASTERN", report);
		assertThat(replacement).isNotEqualTo(originalId);
		confirm(replacement);
		assertThat(jdbc.queryForObject("select status from energy_import_batch where id=?", String.class, id))
				.isEqualTo("DISCARDED");
		assertThat(jdbc.queryForObject("select count(*) from energy_session where start_date=date '2026-12-01'", Integer.class))
				.isEqualTo(1);
	}
	private void waitStatus(String id, String expected) throws Exception {
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
		String state;
		do {
			state = jdbc.queryForObject("select status from energy_import_batch where id = ?", String.class, UUID.fromString(id));
			if (expected.equals(state) || "FAILED".equals(state)) break;
			Thread.sleep(50);
		} while (System.nanoTime() < deadline);
		assertThat(state).isEqualTo(expected);
	}

	private static MockMultipartFile file() {
		return new MockMultipartFile("file", "reporte.tsv", "text/tab-separated-values", TEXT.getBytes(StandardCharsets.UTF_8));
	}
	private static String paste(String scope) {
		String escaped = TEXT.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
		return "{\"source\":\"ENERLINK\",\"scope\":\"%s\",\"text\":\"%s\"}".formatted(scope, escaped);
	}
}
