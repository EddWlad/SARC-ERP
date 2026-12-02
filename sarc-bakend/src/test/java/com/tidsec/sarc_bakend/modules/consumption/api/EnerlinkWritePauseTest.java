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
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.servlet.http.Cookie;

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

@SpringBootTest(properties = { "sarc.security.bcrypt-strength=4", "sarc.energy.write-pause-file=target/qa014-pause-test.flag" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkWritePauseTest {
	private static final Path FLAG = Path.of("target/qa014-pause-test.flag");
	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final String TEXT = "ID\tINICIO (UTC-05:00)\tTERMINO\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA\n"
			+ "8362\t15-06-2027 10:00:00\t\tPlaza\tCarga\tCCS\t20\n";
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@MockitoBean FileStorage storage;
	@MockitoSpyBean EnergySessionRepository sessions;
	private Cookie analyst;
	private final Map<String, byte[]> originals = new ConcurrentHashMap<>();

	@BeforeEach void setup() throws Exception {
		Files.deleteIfExists(FLAG);
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch CASCADE");
		String password = encoder.encode(PASSWORD);
		UserAccount user = UserAccount.create(new Email("analista@qa014.example.test"), "QA", Set.of(Role.ANALISTA), password);
		user.changePassword(password); users.save(user);
		analyst = login(mvc, "analista@qa014.example.test", PASSWORD);
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String ref = "qa/" + UUID.randomUUID(); originals.put(ref, ((byte[]) invocation.getArgument(2)).clone()); return ref;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> originals.get(invocation.getArgument(0)));
	}
	@AfterEach void cleanup() throws Exception { Files.deleteIfExists(FLAG); }

	@Test void directWritesArePausedButReadsRemainAvailable() throws Exception {
		Files.writeString(FLAG, "pause");
		mvc.perform(get("/api/v1/energy/imports").cookie(analyst)).andExpect(status().isOk());
		for (String path : new String[] { "/api/v1/energy/imports/paste", "/api/v1/energy/imports/" + UUID.randomUUID() + "/retry",
				"/api/v1/energy/sessions/link-pending", "/api/v1/energy/physical-reviews/" + UUID.randomUUID() + "/decision" }) {
			mvc.perform(post(path).with(xsrf()).cookie(analyst).contentType(MediaType.APPLICATION_JSON).content("{}"))
					.andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ENERGY_WRITES_PAUSED"));
		}
	}

	@Test void pauseDuringChunkRollsBackAndRetryRevalidatesBeforeWriting() throws Exception {
		String response = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "sample.tsv", "text/tab-separated-values", TEXT.getBytes(StandardCharsets.UTF_8)))
				.param("source", "ENERLINK").param("scope", "AUTOEASTERN").with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String batch = JsonPath.read(response, "$.id");
		waitStatus(batch, "READY");
		AtomicBoolean arm = new AtomicBoolean(true);
		doAnswer(invocation -> {
			if (arm.compareAndSet(true, false)) Files.writeString(FLAG, "pause");
			return invocation.callRealMethod();
		}).when(sessions).findByKeys(any(), anyString(), any());
		postVersion(batch, "confirm").andExpect(status().isAccepted());
		waitStatus(batch, "FAILED");
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isZero();
		postVersion(batch, "retry").andExpect(status().isServiceUnavailable());
		Files.delete(FLAG);
		postVersion(batch, "retry").andExpect(status().isAccepted());
		waitStatus(batch, "COMPLETED");
		assertThat(jdbc.queryForObject("select count(*) from energy_session", Integer.class)).isEqualTo(1);
	}

	private org.springframework.test.web.servlet.ResultActions postVersion(String id, String action) throws Exception {
		Long version = jdbc.queryForObject("select version from energy_import_batch where id=?", Long.class, UUID.fromString(id));
		return mvc.perform(post("/api/v1/energy/imports/" + id + "/" + action).with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"));
	}
	private void waitStatus(String id, String expected) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
		String state;
		do {
			state = jdbc.queryForObject("select status from energy_import_batch where id=?", String.class, UUID.fromString(id));
			if (expected.equals(state)) return;
			Thread.sleep(50);
		} while (System.nanoTime() < deadline);
		assertThat(state).isEqualTo(expected);
	}
}
