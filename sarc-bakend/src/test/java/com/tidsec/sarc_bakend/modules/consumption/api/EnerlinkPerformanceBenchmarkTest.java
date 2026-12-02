package com.tidsec.sarc_bakend.modules.consumption.api;

import static com.tidsec.sarc_bakend.support.WebSessions.login;
import static com.tidsec.sarc_bakend.support.WebSessions.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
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

/** Medición optativa, sintética y reproducible; no forma parte del tiempo normal de CI. */
@EnabledIfSystemProperty(named = "sarc.qa.benchmark014", matches = "true")
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkPerformanceBenchmarkTest {
	private static final UUID EQUIPMENT = UUID.fromString("10000000-0000-0000-0000-000000000014");
	private static final UUID BATCH = UUID.fromString("20000000-0000-0000-0000-000000000014");
	private static final DateTimeFormatter DATES = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss");
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@MockitoBean FileStorage storage;
	private final Map<String, byte[]> originals = new ConcurrentHashMap<>();
	private Cookie analyst;

	@BeforeEach
	void setup() throws Exception {
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch, asset_external_identity, asset_equipment CASCADE");
		originals.clear();
		String password = encoder.encode("clave-sintetica-014");
		UserAccount user = UserAccount.create(new Email("benchmark@qa014.example.test"), "QA rendimiento", Set.of(Role.ANALISTA), password);
		user.changePassword(password); users.save(user);
		analyst = login(mvc, "benchmark@qa014.example.test", "clave-sintetica-014");
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String reference = "qa/" + UUID.randomUUID();
			originals.put(reference, ((byte[]) invocation.getArgument(2)).clone());
			return reference;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> originals.get(invocation.getArgument(0)));
		jdbc.update("""
				insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
				admin_status,schedule_mode,created_at,updated_at,version)
				values(?,'JAC','CHARGING_STATION','BENNY','QA escala','QA-ESCALA','QA-ESCALA',1,'NOT_DEFINED',now(),now(),0)
				""", EQUIPMENT);
		jdbc.update("""
				insert into asset_external_identity(id,equipment_id,platform,scope,external_id,verified,verified_at,created_at,updated_at,version)
				values(gen_random_uuid(),?,'ENERLINK','Plaza','Carga',true,now(),now(),now(),0)
				""", EQUIPMENT);
		Boolean candidate = jdbc.queryForObject("select to_regclass('asset_enerlink_portal_identity') is not null", Boolean.class);
		if (Boolean.TRUE.equals(candidate)) jdbc.update("""
				insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,normalized_asset,
				normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at,version)
				values(gen_random_uuid(),'AUTOEASTERN',?,'Plaza','Carga','PLAZA','CARGA','VERIFIED',gen_random_uuid(),now(),'QA',now(),now(),0)
				""", EQUIPMENT);
		jdbc.update("""
				insert into energy_import_batch(id,source,source_scope,origin,checksum,original_ref,status,created_at,updated_at,version)
				values(?,'ENERLINK','','FILE','escala','private','COMPLETED',now(),now(),0)
				""", BATCH);
		jdbc.update("""
				insert into energy_session(id,source,source_scope,external_session_id,equipment_id,network,infrastructure_type,
				source_connector,started_at,start_date,energy_kwh,state,revision,import_batch_id,source_approved,created_at,updated_at,version)
				select md5('qa014-' || n)::uuid,'ENERLINK','','H-' || n,?,'JAC','CHARGING_STATION','CCS',
				timestamptz '2025-01-01 00:00:00+00' + n * interval '1 minute',date '2025-01-01' + (n / 1440),
				(n %% 300)::numeric / 10,'VALIDATED',1,?,false,now(),now(),0 from generate_series(1,33324) n
				""".replace("%%", "%"), EQUIPMENT, BATCH);
	}

	@RepeatedTest(2)
	void simultaneousConfirmationsOnEquivalentHistoricalCohort() throws Exception {
		boolean candidate = Boolean.TRUE.equals(jdbc.queryForObject(
				"select to_regclass('asset_enerlink_portal_identity') is not null", Boolean.class));
		if (candidate) jdbc.update("""
				insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,normalized_asset,
				normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at,version)
				values(gen_random_uuid(),'JAC_ECUADOR',?,'Plaza','Carga','PLAZA','CARGA','VERIFIED',gen_random_uuid(),now(),'QA',now(),now(),0)
				""", EQUIPMENT);
		StringBuilder input = new StringBuilder("ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n");
		LocalDateTime start = LocalDateTime.of(2027, 1, 1, 0, 0);
		for (int i = 0; i < 100; i++) input.append("C-").append(i).append('\t')
				.append(DATES.format(start.plusMinutes(i))).append('\t').append(DATES.format(start.plusMinutes(i + 1)))
				.append("\tPlaza\tCarga\tCCS\t1\n");
		byte[] bytes = input.toString().getBytes(StandardCharsets.UTF_8);
		String a = prepare("AUTOEASTERN", bytes); String b = prepare("JAC_ECUADOR", bytes);
		long av = jdbc.queryForObject("select version from energy_import_batch where id=?", Long.class, UUID.fromString(a));
		long bv = jdbc.queryForObject("select version from energy_import_batch where id=?", Long.class, UUID.fromString(b));
		var gate = new java.util.concurrent.CountDownLatch(1);
		long startBoth = System.nanoTime();
		long[] requestMs = new long[2];
		try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> { gate.await(); requestMs[0] = confirm(a, av); return null; });
			var second = pool.submit(() -> { gate.await(); requestMs[1] = confirm(b, bv); return null; });
			gate.countDown(); first.get(60, TimeUnit.SECONDS); second.get(60, TimeUnit.SECONDS);
		}
		int maxWaiting = 0;
		long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(10);
		while (System.nanoTime() < deadline) {
			Integer waiting = jdbc.queryForObject("select count(*) from pg_locks where locktype='advisory' and not granted", Integer.class);
			maxWaiting = Math.max(maxWaiting, waiting == null ? 0 : waiting);
			Integer completed = jdbc.queryForObject("select count(*) from energy_import_batch where id in (?,?) and status='COMPLETED'",
					Integer.class, UUID.fromString(a), UUID.fromString(b));
			if (completed != null && completed == 2) break;
			Thread.sleep(25);
		}
		waitStatus(a, "COMPLETED"); waitStatus(b, "COMPLETED");
		long totalMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startBoth);
		int counted = jdbc.queryForObject("select count(*) from energy_session where external_session_id like 'C-%'", Integer.class);
		assertThat(counted).isEqualTo(candidate ? 100 : 200);
		assertThat(jdbc.queryForObject("select sum(energy_kwh) from energy_session", java.math.BigDecimal.class))
				.isEqualByComparingTo(candidate ? "497965" : "498065");
		if (candidate) assertThat(jdbc.queryForObject("select count(*) from energy_physical_review where status='PENDING'", Integer.class)).isEqualTo(100);
		System.out.printf("QA014 CONCURRENTE histórico=33324 filas_por_lote=100 solicitudes_ms=%d,%d total_ms=%d esperas_advisory_máx=%d nuevas=%d kwh_global=%s%n",
				requestMs[0], requestMs[1], totalMs, maxWaiting, counted, candidate ? "497965" : "498065");
	}

	private String prepare(String scope, byte[] bytes) throws Exception {
		String response = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "qa.tsv", "text/tab-separated-values", bytes))
				.param("source", "ENERLINK").param("scope", scope).with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(response, "$.id"); waitStatus(id, "READY"); return id;
	}

	private long confirm(String id, long version) throws Exception {
		long start = System.nanoTime();
		mvc.perform(post("/api/v1/energy/imports/" + id + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isAccepted());
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
	}

	@RepeatedTest(2)
	void processingOnEquivalentHistoricalCohort() throws Exception {
		StringBuilder input = new StringBuilder("ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n");
		LocalDateTime start = LocalDateTime.of(2027, 1, 1, 0, 0);
		for (int i = 0; i < 1000; i++) input.append("N-").append(i).append('\t')
				.append(DATES.format(start.plusMinutes(i))).append('\t').append(DATES.format(start.plusMinutes(i + 1)))
				.append("\tPlaza\tCarga\tCCS\t1\n");
		byte[] bytes = input.toString().getBytes(StandardCharsets.UTF_8);
		long startPreview = System.nanoTime();
		String response = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "qa.tsv", "text/tab-separated-values", bytes))
				.param("source", "ENERLINK").param("scope", "AUTOEASTERN").with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(response, "$.id");
		waitStatus(id, "READY");
		long previewMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startPreview);
		long version = jdbc.queryForObject("select version from energy_import_batch where id=?", Long.class, UUID.fromString(id));
		long startConfirm = System.nanoTime();
		mvc.perform(post("/api/v1/energy/imports/" + id + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"))
				.andExpect(status().isAccepted());
		long requestMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startConfirm);
		waitStatus(id, "COMPLETED");
		long confirmMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startConfirm);
		assertThat(jdbc.queryForObject("select applied_rows from energy_import_batch where id=?", Integer.class, UUID.fromString(id))).isEqualTo(1000);
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(34324);
		assertThat(jdbc.queryForObject("select sum(energy_kwh) from energy_session", java.math.BigDecimal.class)).isEqualByComparingTo("498865");
		System.out.printf("QA014 BENCH histórico=33324 filas=1000 vista_ms=%d solicitud_ms=%d confirmación_ms=%d sesiones=34324 kwh=498865%n",
				previewMs, requestMs, confirmMs);
	}

	private void waitStatus(String id, String expected) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(10);
		String state;
		do {
			state = jdbc.queryForObject("select status from energy_import_batch where id=?", String.class, UUID.fromString(id));
			if (expected.equals(state) || "FAILED".equals(state)) break;
			Thread.sleep(250);
		} while (System.nanoTime() < deadline);
		assertThat(state).isEqualTo(expected);
	}
}
