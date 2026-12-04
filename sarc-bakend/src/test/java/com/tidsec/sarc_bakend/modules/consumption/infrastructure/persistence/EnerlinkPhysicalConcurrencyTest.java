package com.tidsec.sarc_bakend.modules.consumption.infrastructure.persistence;

import static com.tidsec.sarc_bakend.support.WebSessions.login;
import static com.tidsec.sarc_bakend.support.WebSessions.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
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
 * Concurrencia de la vinculacion masiva de pendientes y de la importacion con instancia (Feature 014, US3, FR-005 a
 * FR-008). Una cola de mas de un tramo (500 sesiones) se vincula con tramos independientes: el bloqueo de cada tramo
 * se libera al confirmarlo, antes de terminar la operacion, y una confirmacion concurrente de la misma lectura fisica
 * deja una sola sesion oficial. El reintento acotado de un tramo con conflicto transitorio lo prueba
 * {@code AdvisoryLocksTest}; el orden de llegada entre vinculo e importacion, {@code EnerlinkImportContractTest}.
 */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkPhysicalConcurrencyTest {

	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final String HEADER = "ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n";
	private static final DateTimeFormatter SOURCE = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss");
	private static final LocalDateTime FIRST = LocalDateTime.of(2027, 6, 15, 0, 0, 0);
	private static final int BACKLOG = 1100;

	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired DataSource dataSource;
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
		UserAccount user = UserAccount.create(new Email("analista@qa014c.example.test"), "QA Analista",
				Set.of(Role.ANALISTA), password);
		user.changePassword(password);
		users.save(user);
		analyst = login(mvc, "analista@qa014c.example.test", PASSWORD);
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
		jdbc.update("""
				insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,normalized_asset,
				normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at,version)
				values(?,'JAC_ECUADOR',?,'Plaza','Carga','PLAZA','CARGA','VERIFIED',?,now(),'QA',now(),now(),0)
				""", UUID.randomUUID(), equipment, UUID.randomUUID());
	}

	@AfterEach
	void dropSlowdown() {
		jdbc.execute("DROP TRIGGER IF EXISTS qa014_slow_link ON energy_session");
		jdbc.execute("DROP FUNCTION IF EXISTS qa014_slow_link()");
	}

	private static String report(int rows, String idPrefix, int firstMinute) {
		StringBuilder text = new StringBuilder(HEADER);
		for (int i = 0; i < rows; i++) {
			LocalDateTime start = FIRST.plusMinutes(firstMinute + i);
			text.append(idPrefix).append(i).append('\t').append(SOURCE.format(start)).append('\t')
					.append(SOURCE.format(start.plusMinutes(1))).append("\tPlaza\tCarga\tCCS\t5\n");
		}
		return text.toString();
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
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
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

	/** Pendientes de vinculo heredados: sin instancia y sin equipo, con una identidad externa verificada por resolver. */
	private void seedLegacyBacklog() throws Exception {
		confirm(upload("AUTOEASTERN", report(BACKLOG, "L", 0)));
		jdbc.update("update energy_session set source_scope = '', version = version + 1");
		jdbc.update("""
				insert into asset_external_identity(id,equipment_id,platform,scope,external_id,verified,verified_at,
				created_at,updated_at,version) values(?,?,'ENERLINK','Plaza','Carga',true,now(),now(),now(),0)
				""", UUID.randomUUID(), equipment);
		assertThat(jdbc.queryForObject("select count(*) from energy_session where state = 'PENDING_LINK'",
				Integer.class)).isEqualTo(BACKLOG);
	}

	/** Cada vinculo tarda unos milisegundos: la operacion dura lo bastante para observarla desde otra conexion. */
	private void slowDownLinking() {
		jdbc.execute("""
				CREATE FUNCTION qa014_slow_link() RETURNS trigger LANGUAGE plpgsql AS
				'BEGIN IF OLD.equipment_id IS NULL AND NEW.equipment_id IS NOT NULL THEN PERFORM pg_sleep(0.004); END IF; RETURN NEW; END'
				""");
		jdbc.execute("CREATE TRIGGER qa014_slow_link BEFORE UPDATE ON energy_session FOR EACH ROW "
				+ "EXECUTE FUNCTION qa014_slow_link()");
	}

	private Callable<Void> linkPending() {
		return () -> {
			mvc.perform(post("/api/v1/energy/sessions/link-pending").with(xsrf()).cookie(analyst))
					.andExpect(status().isOk());
			return null;
		};
	}

	/** Intenta tomar, desde una conexion aparte, el bloqueo fisico que toma la vinculacion; lo suelta enseguida. */
	private boolean physicalLockIsFree(UUID sessionEquipment, Instant start) throws Exception {
		String key = "physical:" + sessionEquipment + ":" + start.getEpochSecond() + ":" + start.getNano();
		try (Connection connection = dataSource.getConnection()) {
			connection.setAutoCommit(false);
			try (var statement = connection.prepareStatement("select pg_try_advisory_xact_lock(1403, hashtext(?))")) {
				statement.setString(1, key);
				try (var result = statement.executeQuery()) {
					result.next();
					return result.getBoolean(1);
				}
			}
			finally {
				connection.rollback();
			}
		}
	}

	@Test
	void aBacklogOfSeveralChunksIsLinkedAndEachChunkReleasesItsLocksBeforeTheOperationEnds() throws Exception {
		seedLegacyBacklog();
		slowDownLinking();
		// La primera sesion por identificador pertenece al primer tramo de 500.
		Map<String, Object> first = jdbc.queryForMap("select id, started_at from energy_session order by id limit 1");
		Instant start = ((java.sql.Timestamp) first.get("started_at")).toInstant();

		try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
			Future<Void> operation = pool.submit(linkPending());
			boolean sawItHeld = false;
			boolean releasedWhileRunning = false;
			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
			while (!operation.isDone() && System.nanoTime() < deadline) {
				boolean free = physicalLockIsFree(equipment, start);
				if (!free) {
					sawItHeld = true;
				}
				else if (sawItHeld && !operation.isDone()) {
					releasedWhileRunning = true;
					break;
				}
				Thread.sleep(10);
			}
			assertThat(sawItHeld).as("el tramo toma el bloqueo fisico de sus sesiones").isTrue();
			assertThat(releasedWhileRunning).as("el bloqueo del primer tramo se libera antes de que acabe la operacion")
					.isTrue();
			operation.get(120, TimeUnit.SECONDS);
		}

		assertThat(jdbc.queryForObject("select count(*) from energy_session where equipment_id = ?", Integer.class,
				equipment)).isEqualTo(BACKLOG);
		assertThat(jdbc.queryForObject("select count(*) from energy_session where state = 'PENDING_LINK'",
				Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review", Integer.class)).isZero();
	}

	@Test
	void aConfirmationThatArrivesDuringTheLinkingLeavesOneOfficialSessionForThePhysicalReading() throws Exception {
		seedLegacyBacklog();
		slowDownLinking();
		// Una carga del portal JAC en el mismo instante que la sesion heredada numero 800 de la cola.
		int collidingMinute = 800;
		String portalBatch = upload("JAC_ECUADOR", report(1, "J", collidingMinute));

		try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
			Future<Void> link = pool.submit(linkPending());
			Thread.sleep(300);
			Future<Void> importing = pool.submit(() -> {
				confirm(portalBatch);
				return null;
			});
			link.get(120, TimeUnit.SECONDS);
			importing.get(120, TimeUnit.SECONDS);
		}

		// Sea cual sea el orden de llegada, el instante fisico tiene una sola sesion con equipo y una revision pendiente.
		Instant start = FIRST.plusMinutes(collidingMinute).atZone(java.time.ZoneId.of("-05:00")).toInstant();
		assertThat(jdbc.queryForObject("select count(*) from energy_session where equipment_id = ? and started_at = ?",
				Integer.class, equipment, java.sql.Timestamp.from(start))).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_physical_review where status = 'PENDING'",
				Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from energy_session where equipment_id = ?", Integer.class,
				equipment)).isEqualTo(BACKLOG);
		// Ninguna clave externa queda duplicada.
		assertThat(jdbc.queryForObject("""
				select count(*) from (select source_scope, external_session_id from energy_session
				 group by 1, 2 having count(*) > 1) d
				""", Integer.class)).isZero();
	}
}
