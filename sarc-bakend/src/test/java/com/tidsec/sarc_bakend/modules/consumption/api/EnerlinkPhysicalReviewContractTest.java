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
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

import jakarta.servlet.http.Cookie;

/**
 * Contrato de la cola paginada y de la decision de revision fisica (Feature 014, US3: FR-003 a FR-008): filtros y
 * paginacion, permisos, justificacion de 1 a 500 caracteres, version obsoleta, reintento identico, original requerido
 * y caso pendiente sin evidencia suficiente. La cuarentena y la preservacion del estado del original estan en
 * {@code EnerlinkImportContractTest}.
 */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkPhysicalReviewContractTest {

	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final String BASE = "/api/v1/energy/physical-reviews";
	private static final String TEXT = "ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n"
			+ "8362\t15-06-2027 10:00:00\t15-06-2027 11:00:00\tPlaza\tCarga\tCCS\t20\n";

	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@MockitoBean FileStorage storage;
	private final Map<String, byte[]> originals = new ConcurrentHashMap<>();
	private Cookie analyst;
	private Cookie manager;
	private UUID review;
	private UUID original;
	private UUID batch;

	@BeforeEach
	void setup() throws Exception {
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch, "
				+ "asset_enerlink_portal_identity, asset_equipment CASCADE");
		for (Role role : new Role[] { Role.ANALISTA, Role.GERENTE }) {
			String password = encoder.encode(PASSWORD);
			UserAccount user = UserAccount.create(new Email(role.name().toLowerCase() + "@qa014r.example.test"),
					"QA " + role, Set.of(role), password);
			user.changePassword(password);
			users.save(user);
		}
		analyst = login(mvc, "analista@qa014r.example.test", PASSWORD);
		manager = login(mvc, "gerente@qa014r.example.test", PASSWORD);
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String ref = "qa/" + UUID.randomUUID();
			originals.put(ref, ((byte[]) invocation.getArgument(2)).clone());
			return ref;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> originals.get(invocation.getArgument(0)));

		// El mismo equipo y el mismo instante llegan por dos portales: la segunda carga queda en revision.
		UUID equipment = UUID.randomUUID();
		jdbc.update("""
				insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
				admin_status,schedule_mode,created_at,updated_at,version)
				values(?,'JAC','CHARGING_STATION','BENNY','QA014',?,?,1,'NOT_DEFINED',now(),now(),0)
				""", equipment, equipment.toString(), equipment.toString());
		identity("AUTOEASTERN", equipment);
		identity("JAC_ECUADOR", equipment);
		confirm(upload("AUTOEASTERN", TEXT));
		batch = UUID.fromString(upload("JAC_ECUADOR", TEXT.replace("CCS\t20", "CCS\t30")));
		confirm(batch.toString());
		review = jdbc.queryForObject("select id from energy_physical_review", UUID.class);
		original = jdbc.queryForObject("select id from energy_session where source_scope = 'AUTOEASTERN'", UUID.class);
	}

	private void identity(String portal, UUID equipment) {
		jdbc.update("""
				insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,normalized_asset,
				normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at,version)
				values(?,?,?,'Plaza','Carga','PLAZA','CARGA','VERIFIED',?,now(),'QA',now(),now(),0)
				""", UUID.randomUUID(), portal, equipment, UUID.randomUUID());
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

	private long reviewVersion() {
		return jdbc.queryForObject("select version from energy_physical_review where id = ?", Long.class, review);
	}

	private ResultActions decide(Cookie who, long version, String decision, String reason, UUID originalId)
			throws Exception {
		String body = "{\"version\":" + version + ",\"decision\":\"" + decision + "\",\"reason\":\"" + reason + "\""
				+ (originalId == null ? "" : ",\"originalSessionId\":\"" + originalId + "\"") + "}";
		return mvc.perform(post(BASE + "/" + review + "/decision").with(xsrf()).cookie(who)
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@Test
	void theQueueIsPagedAndFilteredByStatusAndBatch() throws Exception {
		mvc.perform(get(BASE).cookie(analyst)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].id").value(review.toString()))
				.andExpect(jsonPath("$.content[0].status").value("PENDING"))
				.andExpect(jsonPath("$.content[0].scope").value("JAC_ECUADOR"))
				.andExpect(jsonPath("$.content[0].candidates.length()").value(1));
		mvc.perform(get(BASE).param("status", "PENDING").param("batchId", batch.toString()).param("size", "1")
				.cookie(analyst)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
		mvc.perform(get(BASE).param("status", "DUPLICATE").cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(0));
		mvc.perform(get(BASE).param("batchId", UUID.randomUUID().toString()).cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(0));
		mvc.perform(get(BASE).param("page", "1").param("size", "1").cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(0));
		mvc.perform(get(BASE).param("size", "0").cookie(analyst)).andExpect(status().is4xxClientError())
				.andExpect(jsonPath("$.code").value("INVALID_PAGE"));
	}

	@Test
	void onlyEditorsReadTheQueueAndDecide() throws Exception {
		mvc.perform(get(BASE).cookie(manager)).andExpect(status().isForbidden());
		mvc.perform(get(BASE + "/" + review).cookie(manager)).andExpect(status().isForbidden());
		decide(manager, 0, "DISTINCT", "Distinta", null).andExpect(status().isForbidden());
		assertThat(jdbc.queryForObject("select status from energy_physical_review where id = ?", String.class, review))
				.isEqualTo("PENDING");
	}

	@Test
	void theReasonIsRequiredAndLimitedToFiveHundredCharacters() throws Exception {
		// La validacion del cuerpo rechaza la justificacion en blanco antes de llegar al caso de uso.
		decide(analyst, 0, "DUPLICATE", "   ", original).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		decide(analyst, 0, "DUPLICATE", "x".repeat(501), original).andExpect(status().is4xxClientError())
				.andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_REASON_REQUIRED"));
		assertThat(jdbc.queryForObject("select status from energy_physical_review where id = ?", String.class, review))
				.isEqualTo("PENDING");
		decide(analyst, 0, "DUPLICATE", "x".repeat(500), original).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DUPLICATE"));
	}

	@Test
	void anOutdatedVersionIsRejectedAndNothingChanges() throws Exception {
		decide(analyst, 7, "DUPLICATE", "Cotejada", original).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
		assertThat(jdbc.queryForObject("select status from energy_physical_review where id = ?", String.class, review))
				.isEqualTo("PENDING");
		mvc.perform(post(BASE + "/" + review + "/refresh").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":7}")).andExpect(status().isConflict());
	}

	@Test
	void aDuplicateNeedsACurrentCandidateAndADistinctionDoesNotChooseOne() throws Exception {
		decide(analyst, 0, "DUPLICATE", "Cotejada", null).andExpect(status().is4xxClientError())
				.andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_ORIGINAL_REQUIRED"));
		decide(analyst, 0, "DUPLICATE", "Cotejada", UUID.randomUUID()).andExpect(status().is4xxClientError())
				.andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_ORIGINAL_REQUIRED"));
		decide(analyst, 0, "DISTINCT", "Distinta", original).andExpect(status().is4xxClientError())
				.andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_ORIGINAL_INVALID"));
		assertThat(jdbc.queryForObject("select status from energy_physical_review where id = ?", String.class, review))
				.isEqualTo("PENDING");
	}

	@Test
	void anIdenticalRetryReturnsTheSameDecisionAndADifferentOneIsStale() throws Exception {
		decide(analyst, 0, "DUPLICATE", "Cotejada", original).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DUPLICATE")).andExpect(jsonPath("$.version").value(1));
		decide(analyst, 0, "DUPLICATE", "Cotejada", original).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DUPLICATE")).andExpect(jsonPath("$.version").value(1));
		decide(analyst, 0, "DISTINCT", "Otra decision", null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_STALE"));
		assertThat(jdbc.queryForObject("select version from energy_physical_review where id = ?", Long.class, review))
				.isEqualTo(1L);
	}

	@Test
	void aPendingCaseWithoutCurrentEvidenceStaysPending() throws Exception {
		// La candidata ya no coincide con el instante y la revision no conserva evidencia vigente.
		jdbc.update("delete from energy_physical_review_candidate where review_id = ?", review);
		jdbc.update("update energy_session set started_at = started_at + interval '1 hour' "
				+ "where source_scope = 'AUTOEASTERN'");
		decide(analyst, reviewVersion(), "DISTINCT", "Distinta", null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PHYSICAL_REVIEW_INSUFFICIENT_EVIDENCE"));
		assertThat(jdbc.queryForObject("select status from energy_physical_review where id = ?", String.class, review))
				.isEqualTo("PENDING");
	}
}
