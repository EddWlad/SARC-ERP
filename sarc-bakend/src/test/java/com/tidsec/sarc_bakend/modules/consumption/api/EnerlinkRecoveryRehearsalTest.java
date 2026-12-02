package com.tidsec.sarc_bakend.modules.consumption.api;

import static com.tidsec.sarc_bakend.support.WebSessions.login;
import static com.tidsec.sarc_bakend.support.WebSessions.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.EnergySessionRepository;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

import jakarta.servlet.http.Cookie;

/**
 * Ensayo de pausa con estado parcial y recuperacion (Feature 014, T043, docs/operacion/recuperar.md). Un lote de 1.200
 * filas (tres tramos de 500) alcanza la pausa despues de confirmar el primer tramo: ese tramo se conserva, el siguiente
 * se revierte y el lote queda recuperable. Con la pausa activa las lecturas siguen disponibles y el historico no cambia;
 * al retirarla, el reintento aplica solo lo que falta, sin duplicar, y la comparacion de lecturas posterior muestra
 * historico identico y todas las cargas validas presentes.
 */
@SpringBootTest(properties = { "sarc.security.bcrypt-strength=4",
		"sarc.energy.write-pause-file=target/qa014-recovery-test.flag" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkRecoveryRehearsalTest {

	private static final Path FLAG = Path.of("target/qa014-recovery-test.flag");
	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final DateTimeFormatter SOURCE = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss");
	private static final int HISTORICAL = 600;
	private static final int INCOMING = 1200;

	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@MockitoBean FileStorage storage;
	@MockitoSpyBean EnergySessionRepository sessions;
	private final Map<String, byte[]> originals = new ConcurrentHashMap<>();
	private Cookie analyst;
	private UUID equipment;

	@BeforeEach
	void setup() throws Exception {
		Files.deleteIfExists(FLAG);
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch, "
				+ "asset_enerlink_portal_identity, asset_external_identity, asset_equipment CASCADE");
		String password = encoder.encode(PASSWORD);
		UserAccount user = UserAccount.create(new Email("analista@qa014rr.example.test"), "QA", Set.of(Role.ANALISTA),
				password);
		user.changePassword(password);
		users.save(user);
		analyst = login(mvc, "analista@qa014rr.example.test", PASSWORD);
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
				values(?,'JAC','CHARGING_STATION','BENNY','QA recuperacion','QA-REC','QA-REC',1,'NOT_DEFINED',now(),now(),0)
				""", equipment);
		jdbc.update("""
				insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,normalized_asset,
				normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at,version)
				values(?,'AUTOEASTERN',?,'Plaza','Carga','PLAZA','CARGA','VERIFIED',?,now(),'QA',now(),now(),0)
				""", UUID.randomUUID(), equipment, UUID.randomUUID());
		UUID batch = UUID.randomUUID();
		jdbc.update("""
				insert into energy_import_batch(id,source,source_scope,origin,checksum,original_ref,status,created_at,updated_at,version)
				values(?,'ENERLINK','','FILE','historico','private','COMPLETED',now(),now(),0)
				""", batch);
		jdbc.update("""
				insert into energy_session(id,source,source_scope,external_session_id,equipment_id,network,
				infrastructure_type,source_connector,started_at,start_date,energy_kwh,state,revision,import_batch_id,
				source_approved,created_at,updated_at,version)
				select gen_random_uuid(),'ENERLINK','','H-' || n,?,'JAC','CHARGING_STATION','CCS',
				timestamptz '2025-01-01 05:00:00+00' + n * interval '1 minute', date '2025-01-01', 2,
				'VALIDATED',1,?,false,now(),now(),0 from generate_series(1,%d) n
				""".formatted(HISTORICAL), equipment, batch);
	}

	@AfterEach
	void cleanup() throws Exception {
		Files.deleteIfExists(FLAG);
	}

	private record Reading(int sessions, double energy) { }

	private Reading read(String from, String to) throws Exception {
		String body = mvc.perform(get("/api/v1/energy/summary").param("from", from).param("to", to).cookie(analyst))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return new Reading(JsonPath.<Integer>read(body, "$.official.sessions"),
				Double.parseDouble(JsonPath.read(body, "$.official.energyKwh").toString()));
	}

	private Reading historical() throws Exception {
		return read("2025-01-01", "2025-01-03");
	}

	private Reading incoming() throws Exception {
		return read("2027-01-01", "2027-01-08");
	}

	private void waitStatus(String id, String expected) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
		String state;
		do {
			state = jdbc.queryForObject("select status from energy_import_batch where id = ?", String.class,
					UUID.fromString(id));
			if (expected.equals(state)) {
				return;
			}
			Thread.sleep(50);
		} while (System.nanoTime() < deadline);
		assertThat(state).isEqualTo(expected);
	}

	private org.springframework.test.web.servlet.ResultActions action(String id, String name) throws Exception {
		Long version = jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class,
				UUID.fromString(id));
		return mvc.perform(post("/api/v1/energy/imports/" + id + "/" + name).with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"));
	}

	@Test
	void aBatchInterruptedByThePauseKeepsItsConfirmedChunkAndRecoversWithoutDuplicatingOrChangingTheHistory()
			throws Exception {
		Reading before = historical();
		assertThat(before).isEqualTo(new Reading(HISTORICAL, 2d * HISTORICAL));
		assertThat(incoming()).isEqualTo(new Reading(0, 0d));

		StringBuilder text = new StringBuilder(
				"ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n");
		LocalDateTime start = LocalDateTime.of(2027, 1, 1, 0, 0);
		for (int i = 0; i < INCOMING; i++) {
			text.append("N-").append(i).append('\t').append(SOURCE.format(start.plusMinutes(2L * i))).append('\t')
					.append(SOURCE.format(start.plusMinutes(2L * i + 1))).append("\tPlaza\tCarga\tCCS\t1\n");
		}
		String response = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "sample.tsv", "text/tab-separated-values",
						text.toString().getBytes(StandardCharsets.UTF_8)))
				.param("source", "ENERLINK").param("scope", "AUTOEASTERN").with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String batch = JsonPath.read(response, "$.id");
		waitStatus(batch, "READY");

		// La pausa llega cuando el segundo tramo empieza a aplicarse: el primero ya esta confirmado.
		AtomicInteger calls = new AtomicInteger();
		doAnswer(invocation -> {
			if (calls.incrementAndGet() == 2) {
				Files.writeString(FLAG, "pause");
			}
			return invocation.callRealMethod();
		}).when(sessions).findByKeys(any(), anyString(), any());
		action(batch, "confirm").andExpect(status().isAccepted());
		waitStatus(batch, "FAILED");

		int committed = jdbc.queryForObject("select count(*) from energy_session where external_session_id like 'N-%'",
				Integer.class);
		assertThat(committed).as("el tramo confirmado se conserva y el interrumpido se revierte").isBetween(1,
				INCOMING - 1);
		// Cada fila del tramo confirmado tiene su resultado terminal; las demas siguen sin resultado (el contador
		// applied_rows se recalcula al completar el lote, no en un fallo).
		assertThat(jdbc.queryForObject("select count(*) from energy_import_row where batch_id = ? and outcome is not null",
				Integer.class, UUID.fromString(batch))).isEqualTo(committed);

		// Con la pausa activa: las lecturas siguen, el historico no cambia y las escrituras se rechazan.
		assertThat(historical()).isEqualTo(before);
		assertThat(incoming()).isEqualTo(new Reading(committed, committed));
		action(batch, "retry").andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("ENERGY_WRITES_PAUSED"));
		mvc.perform(post("/api/v1/energy/sessions/link-pending").with(xsrf()).cookie(analyst))
				.andExpect(status().isServiceUnavailable());
		assertThat(jdbc.queryForObject("select count(*) from energy_session where external_session_id like 'N-%'",
				Integer.class)).isEqualTo(committed);

		// Se retira la pausa: el reintento continua solo con lo que falta.
		Files.delete(FLAG);
		action(batch, "retry").andExpect(status().isAccepted());
		waitStatus(batch, "COMPLETED");

		assertThat(jdbc.queryForObject("select count(*) from energy_session where external_session_id like 'N-%'",
				Integer.class)).isEqualTo(INCOMING);
		assertThat(jdbc.queryForObject("""
				select count(*) from (select external_session_id from energy_session
				 group by source_scope, external_session_id having count(*) > 1) d
				""", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select applied_rows from energy_import_batch where id = ?", Integer.class,
				UUID.fromString(batch))).isEqualTo(INCOMING);
		// Comparacion de lecturas despues de recuperar: historico identico y todas las cargas validas presentes.
		assertThat(historical()).isEqualTo(before);
		assertThat(incoming()).isEqualTo(new Reading(INCOMING, INCOMING));
		assertThat(jdbc.queryForObject("select count(*) from energy_session where state = 'VALIDATED'", Integer.class))
				.isEqualTo(HISTORICAL + INCOMING);
	}
}
