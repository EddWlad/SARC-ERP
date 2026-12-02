package com.tidsec.sarc_bakend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

/** Entorno optativo de navegador con base desechable y documentos sinteticos en memoria. */
@EnabledIfSystemProperty(named = "sarc.qa.browser014", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"sarc.security.bcrypt-strength=4", "server.address=127.0.0.1", "spring.docker.compose.enabled=false" })
@Import(TestcontainersConfiguration.class)
class Feature014BrowserSandbox {

	@LocalServerPort
	int port;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	FileStorage storage;

	private final Map<String, byte[]> documents = new ConcurrentHashMap<>();

	@Test
	void browserAcceptanceAgainstDisposableDatabase() throws Exception {
		for (Role role : new Role[] { Role.ADMINISTRADOR, Role.ANALISTA, Role.GERENTE }) {
			String password = encoder.encode("Prueba-Feature014-2026");
			UserAccount user = UserAccount.create(new Email(role.name().toLowerCase() + "@qa014.example.test"),
					"QA 014 " + role, Set.of(role), password);
			user.changePassword(password);
			users.save(user);
		}
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String reference = "sandbox/014/" + UUID.randomUUID();
			byte[] content = invocation.getArgument(2);
			documents.put(reference, content.clone());
			return reference;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> {
			byte[] content = documents.get(invocation.getArgument(0));
			return content == null ? null : content.clone();
		});
		for (String name : new String[] { "A", "B" }) {
			jdbc.update("""
					insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
					admin_status,schedule_mode,created_at,updated_at,version)
					values(?,'JAC','CHARGING_STATION','BENNY',?,?,?,1,'NOT_DEFINED',now(),now(),0)
					""", UUID.randomUUID(), "QA014 Cargador " + name, "QA014-" + name, "QA014-" + name);
		}
		String header = "ID\tINICIO (UTC+00:00)\tTERMINO (UTC+00:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA\n";
		String row = "8362\t15-06-2026 10:00:00\t15-06-2026 11:00:00\tPlaza QA\tCargador QA\tA - PUESTO 1 - CCS1\t";
		byte[] original = (header + row + "20\n").getBytes(StandardCharsets.UTF_8);
		String reference = storage.storeDocument("sandbox/014", "autoeastern.tsv", original);
		assertThat(MessageDigest.getInstance("SHA-256").digest(storage.readDocument(reference)))
				.isEqualTo(MessageDigest.getInstance("SHA-256").digest(original));
		Files.writeString(Path.of("target/feature014-autoeastern.tsv"), header + row + "20\n");
		Files.writeString(Path.of("target/feature014-jac.tsv"), header + row + "30\n");
		Path done = Path.of("target/feature014-browser.done");
		Files.deleteIfExists(done);
		Files.writeString(Path.of("target/feature014-browser-proxy.json"),
				"{\"/api\":{\"target\":\"http://127.0.0.1:" + port + "\",\"secure\":false}}");
		Files.writeString(Path.of("target/feature014-browser.ready"), Integer.toString(port));
		Instant deadline = Instant.now().plus(Duration.ofMinutes(45));
		while (!Files.exists(done) && Instant.now().isBefore(deadline)) {
			Thread.sleep(250);
		}
		assertThat(Files.exists(done)).as("Recorrido QA014 finalizado").isTrue();
	}
}
