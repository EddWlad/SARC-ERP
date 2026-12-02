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
 * Contrato de la proteccion del periodo [2026-07-01, 2026-12-02) en confirmacion, reintento y vista de filas
 * (Feature 014, US2: FR-009 a FR-011). Los bordes y el lote mixto estan en {@code EnerlinkImportContractTest}; aqui
 * se prueban los lotes anteriores a la activacion, la precedencia entre fecha protegida y portal ausente, y el
 * recuento y la paginacion de las filas protegidas.
 */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkProtectionContractTest {

	private static final String PASSWORD = UUID.randomUUID().toString();
	private static final String HEADER = "ID\tINICIO (UTC-05:00)\tTÉRMINO (UTC-05:00)\tACTIVO\tCARGADOR\tCONECTOR\tENERGIA CARGADA (kWh)\n";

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
				+ "energy_import_row, energy_session_revision, energy_session, energy_import_batch, "
				+ "asset_enerlink_portal_identity, asset_equipment CASCADE");
		String password = encoder.encode(PASSWORD);
		UserAccount user = UserAccount.create(new Email("analista@qa014p.example.test"), "QA Analista",
				Set.of(Role.ANALISTA), password);
		user.changePassword(password);
		users.save(user);
		analyst = login(mvc, "analista@qa014p.example.test", PASSWORD);
		when(storage.storeDocument(anyString(), anyString(), any())).thenAnswer(invocation -> {
			String ref = "qa/" + UUID.randomUUID();
			originals.put(ref, ((byte[]) invocation.getArgument(2)).clone());
			return ref;
		});
		when(storage.readDocument(anyString())).thenAnswer(invocation -> originals.get(invocation.getArgument(0)));
	}

	private static String row(int id, String day) {
		return id + "\t" + day + " 10:00:00\t" + day + " 11:00:00\tPlaza\tCarga\tCCS\t20\n";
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

	/** Un lote como los que quedaron pendientes antes de activar la feature: sin instancia. */
	private UUID legacyPending(String text) throws Exception {
		UUID id = UUID.fromString(upload("AUTOEASTERN", text));
		jdbc.update("update energy_import_batch set source_scope = '', version = version + 1 where id = ?", id);
		return id;
	}

	private long version(UUID id) {
		return jdbc.queryForObject("select version from energy_import_batch where id = ?", Long.class, id);
	}

	private org.springframework.test.web.servlet.ResultActions confirm(UUID id) throws Exception {
		return mvc.perform(post("/api/v1/energy/imports/" + id + "/confirm").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version(id) + "}"));
	}

	private int sessions() {
		return jdbc.queryForObject("select count(*) from energy_session", Integer.class);
	}

	@Test
	void aPendingBatchWithoutPortalAndAProtectedDateIsBlockedByTheProtectionFirst() throws Exception {
		UUID id = legacyPending(HEADER + row(8362, "30-06-2026") + row(8363, "01-07-2026"));

		confirm(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENERLINK_PERIOD_PROTECTED"));

		assertThat(sessions()).isZero();
		assertThat(jdbc.queryForObject("select applied_rows from energy_import_batch where id = ?", Integer.class, id))
				.isZero();
	}

	@Test
	void aPendingBatchWithoutPortalAndOnlyAllowedDatesAsksForThePortalAndANewPreview() throws Exception {
		UUID id = legacyPending(HEADER + row(8362, "30-06-2026") + row(8363, "02-12-2026"));

		confirm(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMPORT_PREVIEW_REQUIRED"));

		assertThat(sessions()).isZero();
		// La evaluacion queda guardada y completa: no hay filas protegidas.
		assertThat(jdbc.queryForObject("select evaluation_state from energy_import_protection where batch_id = ?",
				String.class, id)).isEqualTo("COMPLETE");
		assertThat(jdbc.queryForObject("select protected_rows from energy_import_protection where batch_id = ?",
				Integer.class, id)).isZero();
	}

	@Test
	void protectedRowsAreCountedFilteredAndPagedWithTheirDate() throws Exception {
		String report = HEADER + row(8362, "30-06-2026") + row(8363, "01-07-2026") + row(8364, "15-09-2026")
				+ row(8365, "01-12-2026") + row(8366, "02-12-2026");
		String batch = upload("AUTOEASTERN", report);

		mvc.perform(get("/api/v1/energy/imports/" + batch).cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.protectedPeriod.state").value("COMPLETE"))
				.andExpect(jsonPath("$.protectedPeriod.fromInclusive").value("2026-07-01"))
				.andExpect(jsonPath("$.protectedPeriod.toExclusive").value("2026-12-02"))
				.andExpect(jsonPath("$.protectedPeriod.blockedRowCount").value(3));

		mvc.perform(get("/api/v1/energy/imports/" + batch + "/rows").param("protected", "true").param("size", "2")
				.param("page", "0").cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.content.length()").value(2))
				.andExpect(jsonPath("$.content[0].rowNumber").value(3))
				.andExpect(jsonPath("$.content[0].protectedPeriod").value(true));
		mvc.perform(get("/api/v1/energy/imports/" + batch + "/rows").param("protected", "true").param("size", "2")
				.param("page", "1").cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].rowNumber").value(5));
		mvc.perform(get("/api/v1/energy/imports/" + batch + "/rows").param("protected", "false").cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));

		confirm(UUID.fromString(batch)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ENERLINK_PERIOD_PROTECTED"));
		assertThat(sessions()).isZero();
	}

	@Test
	void retryingAFailedBatchWithProtectedDatesAppliesNothingMore() throws Exception {
		UUID id = legacyPending(HEADER + row(8362, "30-06-2026") + row(8363, "01-07-2026"));
		jdbc.update("update energy_import_batch set status = 'FAILED', confirmed_at = now(), applied_rows = 0, "
				+ "version = version + 1 where id = ?", id);

		mvc.perform(post("/api/v1/energy/imports/" + id + "/retry").with(xsrf()).cookie(analyst)
				.contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version(id) + "}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENERLINK_PERIOD_PROTECTED"));

		assertThat(sessions()).isZero();
	}
	@Test
	void onlyTheFirstSheetOfAWorkbookIsReadAndItReceivesTheChosenPortal() throws Exception {
		// La segunda hoja trae una fila del periodo protegido: no se lee, asi que no bloquea el lote (US1.3, FR-002).
		byte[] workbook;
		try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
				var out = new java.io.ByteArrayOutputStream()) {
			String[] header = HEADER.trim().split("	");
			String[] allowed = row(8362, "15-06-2027").trim().split("	");
			String[] protectedRow = row(9999, "01-07-2026").trim().split("	");
			var first = book.createSheet("Enerlink");
			var second = book.createSheet("Otra");
			var headerRow = first.createRow(0);
			var allowedRow = first.createRow(1);
			var secondHeader = second.createRow(0);
			var secondRow = second.createRow(1);
			for (int c = 0; c < header.length; c++) {
				headerRow.createCell(c).setCellValue(header[c]);
				allowedRow.createCell(c).setCellValue(allowed[c]);
				secondHeader.createCell(c).setCellValue(header[c]);
				secondRow.createCell(c).setCellValue(protectedRow[c]);
			}
			book.write(out);
			workbook = out.toByteArray();
		}
		String response = mvc.perform(multipart("/api/v1/energy/imports")
				.file(new MockMultipartFile("file", "libro.xlsx",
						"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", workbook))
				.param("source", "ENERLINK").param("scope", "JAC_ECUADOR").with(xsrf()).cookie(analyst))
				.andExpect(status().isAccepted()).andExpect(jsonPath("$.scope").value("JAC_ECUADOR")).andReturn()
				.getResponse().getContentAsString();
		String id = JsonPath.read(response, "$.id");
		waitStatus(id, "READY");

		mvc.perform(get("/api/v1/energy/imports/" + id).cookie(analyst)).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalRows").value(1))
				.andExpect(jsonPath("$.protectedPeriod.blockedRowCount").value(0));
		confirm(UUID.fromString(id)).andExpect(status().isAccepted());
		waitStatus(id, "COMPLETED");
		assertThat(sessions()).isEqualTo(1);
		assertThat(jdbc.queryForObject("select source_scope from energy_session", String.class)).isEqualTo("JAC_ECUADOR");
	}
}
