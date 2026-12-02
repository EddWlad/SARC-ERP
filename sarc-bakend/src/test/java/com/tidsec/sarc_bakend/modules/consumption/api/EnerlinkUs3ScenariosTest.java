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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

import jakarta.servlet.http.Cookie;

/**
 * Escenarios de US3 que el resto de las pruebas no cubren por si solos (Feature 014, FR-003 a FR-008, FR-012):
 * asociacion verificada solo en otro portal (US3.3), historica con instancia vacia y el mismo ID con otra carga
 * (US3.5), reimportacion identica de una sesion dada de baja (US3.1) y sesion pendiente de aprobacion confirmada como
 * duplicada (US3.8). Los demas escenarios de US3 estan en {@code ConsumptionApiTest} y {@code EnerlinkImportContractTest}.
 */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkUs3ScenariosTest {

	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final String HEADER = "ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n";

	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@MockitoBean FileStorage storage;
	private final Map<String, byte[]> originals = new ConcurrentHashMap<>();
	private Cookie analyst;
	private UUID equipment;

	@BeforeEach
	void setup() throws Exception {
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch, "
				+ "asset_enerlink_portal_identity, asset_external_identity, asset_equipment CASCADE");
		String password = encoder.encode(PASSWORD);
		UserAccount user = UserAccount.create(new Email("analista@qa014s.example.test"), "QA Analista",
				Set.of(Role.ANALISTA), password);
		user.changePassword(password);
		users.save(user);
		analyst = login(mvc, "analista@qa014s.example.test", PASSWORD);
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String ref = "qa/" + UUID.randomUUID();
			originals.put(ref, ((byte[]) invocation.getArgument(2)).clone());
			return ref;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> originals.get(invocation.getArgument(0)));
		equipment = UUID.randomUUID();
		jdbc.update("""
				insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
				admin_status,schedule_mode,created_at,updated_at,version)
				values(?,'JAC','CHARGING_STATION','BENNY','QA014',?,?,1,'NOT_DEFINED',now(),now(),0)
				""", equipment, equipment.toString(), equipment.toString());
	}

	private void identity(String portal) {
		jdbc.update("""
				insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,normalized_asset,
				normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at,version)
				values(?,?,?,'Plaza','Carga','PLAZA','CARGA','VERIFIED',?,now(),'QA',now(),now(),0)
				""", UUID.randomUUID(), portal, equipment, UUID.randomUUID());
	}

	private static String report(String id, String day, String kwh) {
		return HEADER + id + "\t" + day + " 10:00:00\t" + day + " 11:00:00\tPlaza\tCarga\tCCS\t" + kwh + "\n";
	}

	private String upload(String portal, String text) throws Exception {
		String response = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "sample.tsv", "text/tab-separated-values",
						text.getBytes(StandardCharsets.UTF_8)))
				.param("source", "ENERLINK").param("scope", portal).with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(response, "$.id");
		waitStatus(id, "READY");
		return id;
	}

	private void confirm(String id) throws Exception {
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class,
				UUID.fromString(id));
		mvc.perform(post("/api/v1/energy/imports/" + id + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isAccepted());
		waitStatus(id, "COMPLETED");
	}

	private void waitStatus(String id, String expected) throws Exception {
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
		String state;
		do {
			state = jdbc.queryForObject("select status from energy_import_batch where id = ?", String.class,
					UUID.fromString(id));
			if (expected.equals(state) || "FAILED".equals(state)) {
				break;
			}
			Thread.sleep(50);
		} while (System.nanoTime() < deadline);
		assertThat(state).isEqualTo(expected);
	}

	private void official(String from, String to, int sessions, Number energy) throws Exception {
		mvc.perform(get("/api/v1/energy/summary").param("from", from).param("to", to).cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.official.sessions").value(sessions))
				.andExpect(jsonPath("$.official.energyKwh").value(energy));
	}

	@Test
	void aPairVerifiedOnlyInAnotherPortalStaysPendingWithZeroOfficialUntilItIsVerifiedForTheChosenOne() throws Exception {
		identity("AUTOEASTERN");
		confirm(upload("JAC_ECUADOR", report("8362", "15-06-2027", "20")));

		assertThat(jdbc.queryForObject("select state from energy_session", String.class)).isEqualTo("PENDING_LINK");
		assertThat(jdbc.queryForObject("select equipment_id from energy_session", UUID.class)).isNull();
		official("2027-06-15", "2027-06-16", 0, 0);

		identity("JAC_ECUADOR");
		mvc.perform(post("/api/v1/energy/sessions/link-pending").with(xsrf()).cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(1));
		assertThat(jdbc.queryForObject("select equipment_id from energy_session", UUID.class)).isEqualTo(equipment);
		official("2027-06-15", "2027-06-16", 1, 20);
	}

	@Test
	void aHistoricalSessionWithoutInstanceKeepsItAndANewRowWithTheSameIdButAnotherChargeContinues() throws Exception {
		identity("AUTOEASTERN");
		identity("JAC_ECUADOR");
		confirm(upload("AUTOEASTERN", report("8362", "15-06-2027", "20")));
		jdbc.update("update energy_session set source_scope = '', version = version + 1");

		// Mismo ID, otro instante: evidencia de una carga distinta, sin coincidencia fisica con la historica.
		confirm(upload("JAC_ECUADOR", report("8362", "16-06-2027", "30")));

		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("select count(*) from energy_session where source_scope = ''", Integer.class))
				.isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_session where source_scope = 'JAC_ECUADOR' "
				+ "and state = 'VALIDATED'", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review", Integer.class)).isZero();
		official("2027-06-15", "2027-06-17", 2, 50);
	}

	@Test
	void reimportingALogicallyDeletedSessionKeepsItsStateAndAddsZero() throws Exception {
		identity("AUTOEASTERN");
		String file = report("8362", "15-06-2027", "20");
		confirm(upload("AUTOEASTERN", file));
		jdbc.update("update energy_session set deleted_at = now(), deletion_reason = 'QA', version = version + 1");
		official("2027-06-15", "2027-06-16", 0, 0);

		confirm(upload("AUTOEASTERN", file));

		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select deleted_at is not null from energy_session", Boolean.class)).isTrue();
		official("2027-06-15", "2027-06-16", 0, 0);
	}

	@Test
	void aSessionAwaitingApprovalConfirmedAsDuplicateKeepsItsIdentifierAndState() throws Exception {
		identity("AUTOEASTERN");
		identity("JAC_ECUADOR");
		confirm(upload("AUTOEASTERN", report("8362", "15-06-2027", "20")));
		jdbc.update("update energy_session set state = 'AWAITING_APPROVAL', version = version + 1");
		UUID original = jdbc.queryForObject("select id from energy_session", UUID.class);

		confirm(upload("JAC_ECUADOR", report("8362", "15-06-2027", "30")));
		UUID review = jdbc.queryForObject("select id from energy_physical_review where status = 'PENDING'", UUID.class);
		mvc.perform(post("/api/v1/energy/physical-reviews/" + review + "/decision").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"decision\":\"DUPLICATE\","
						+ "\"reason\":\"Es la misma carga\",\"originalSessionId\":\"" + original + "\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DUPLICATE"));

		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select id from energy_session", UUID.class)).isEqualTo(original);
		assertThat(jdbc.queryForObject("select state from energy_session", String.class)).isEqualTo("AWAITING_APPROVAL");
		official("2027-06-15", "2027-06-16", 0, 0);
	}
}
