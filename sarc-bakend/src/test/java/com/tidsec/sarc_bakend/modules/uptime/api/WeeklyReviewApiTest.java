package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;

/** Revision de casos semanales: duplicados, sin semana e incoherentes, con decisiones individuales y en lote (FR-123, FR-124). */
class WeeklyReviewApiTest extends UptimeApiSupport {

	private static final String CASES = "/api/v1/uptime/weekly-cases";
	private static final UUID JAC_3 = Feature005Fixtures.connectorId(Feature005Fixtures.JAC_STATION, 3);

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	private LocalDate week;

	@BeforeEach
	@AfterEach
	void clean() {
		jdbc.update("DELETE FROM upt_weekly_review_decision");
		WeeklyOfficialFixture.clean(jdbc);
	}

	@BeforeEach
	void seed() {
		week = WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone()).minusWeeks(2);
		// C1: duplicado con el mismo porcentaje (Excel y captura). C2: duplicado con porcentajes distintos.
		WeeklyOfficialFixture.report(jdbc, JAC_1, week, "97.50", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_1, week, "97.5");
		WeeklyOfficialFixture.report(jdbc, JAC_2, week, "97", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_2, week, "90");
		// C3: dos capturas del mismo origen con el mismo porcentaje: el lote no elige entre ellas.
		WeeklyOfficialFixture.capture(jdbc, JAC_3, week, "95", 8, true);
		WeeklyOfficialFixture.capture(jdbc, JAC_3, week, "95", 9, true);
	}

	private ResultActions cases(String query) throws Exception {
		return mvc.perform(get(CASES + (query.isEmpty() ? "" : "?" + query)).cookie(analyst)).andExpect(status().isOk());
	}

	private String casesBody(String query) throws Exception {
		return cases(query).andReturn().getResponse().getContentAsString();
	}

	/** El caso de ese conector, con las revisiones que vio quien consulta. */
	private Map<String, Object> caseOf(String body, UUID connector) {
		List<Map<String, Object>> items = JsonPath.read(body, "$.items[?(@.connectorId=='" + connector + "')]");
		assertThat(items).hasSize(1);
		return items.get(0);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, String> revisions(Map<String, Object> item) {
		Map<String, String> revisions = new java.util.LinkedHashMap<>();
		((List<Map<String, Object>>) item.get("candidates"))
				.forEach(c -> revisions.put((String) c.get("measurementId"), (String) c.get("validatedRevisionId")));
		return revisions;
	}

	@SuppressWarnings("unchecked")
	private static String idOfRoute(Map<String, Object> item, String route) {
		return ((List<Map<String, Object>>) item.get("candidates")).stream().filter(c -> route.equals(c.get("route")))
				.map(c -> (String) c.get("measurementId")).findFirst().orElseThrow();
	}

	private static String json(Object value) throws Exception {
		return net.minidev.json.JSONValue.toJSONString(value);
	}

	private ResultActions post(String path, Map<String, Object> body) throws Exception {
		return send(analyst, path.replace("/api/v1/uptime", ""), json(body));
	}

	private Map<String, Object> choose(Map<String, Object> item, UUID connector, String chosen, String justification) {
		Map<String, Object> body = new java.util.LinkedHashMap<>();
		body.put("connectorId", connector.toString());
		body.put("referenceWeek", week.toString());
		body.put("action", "CHOOSE");
		body.put("chosenMeasurementId", chosen);
		body.put("candidateRevisions", revisions(item));
		if (justification != null) {
			body.put("justification", justification);
		}
		return body;
	}

	@Test
	void listsTheDuplicatesWithTheirCandidatesTheSamePercentFlagAndTheTotals() throws Exception {
		String body = casesBody("");

		assertThat(JsonPath.<Integer>read(body, "$.totals.duplicate")).isEqualTo(3);
		assertThat(JsonPath.<Integer>read(body, "$.totals.noReferenceWeek")).isZero();
		Map<String, Object> same = caseOf(body, JAC_1);
		assertThat(same.get("reason")).isEqualTo("DUPLICATE");
		assertThat(same.get("samePercent")).isEqualTo(true);
		assertThat(revisions(same)).hasSize(2);
		assertThat(caseOf(body, JAC_2).get("samePercent")).isEqualTo(false);
		cases("samePercent=true").andExpect(jsonPath("$.items.length()").value(2));
		cases("samePercent=false").andExpect(jsonPath("$.items.length()").value(1));
		cases("reason=DUPLICATE&network=JAC").andExpect(jsonPath("$.items.length()").value(3));
		cases("reason=NO_REFERENCE_WEEK").andExpect(jsonPath("$.items.length()").value(0));
		cases("fromWeek=" + week.plusWeeks(1)).andExpect(jsonPath("$.items.length()").value(0));
	}

	@Test
	void anIndividualChoiceClosesTheCaseAndTheOtherReadingIsKept() throws Exception {
		Map<String, Object> item = caseOf(casesBody(""), JAC_2);
		String chosen = idOfRoute(item, "REPORT_FILE");

		post(CASES + "/decisions", choose(item, JAC_2, chosen, "El Excel es el informe enviado por Enerlink"))
				.andExpect(status().isNoContent());

		assertThat(JsonPath.<Integer>read(casesBody(""), "$.totals.duplicate")).isEqualTo(2);
		var row = jdbc.queryForMap("""
				SELECT action, chosen_measurement_id::text AS chosen, chosen_route, justification, superseded_at
				  FROM upt_weekly_review_decision WHERE connector_id = ?
				""", JAC_2);
		assertThat(row.get("action")).isEqualTo("CHOOSE");
		assertThat(row.get("chosen")).isEqualTo(chosen);
		assertThat(row.get("chosen_route")).isEqualTo("REPORT_FILE");
		assertThat(row.get("superseded_at")).isNull();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE action = 'UPTIME_WEEKLY_DECISION'",
				Integer.class)).isEqualTo(1);
		// Ninguna lectura cambio.
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_measurement_revision", Integer.class)).isEqualTo(6);
	}

	@Test
	void theDecisionIsRecordedInTheLedgerEvenBeforeTheRecognitionIsEnabled() throws Exception {
		Map<String, Object> item = caseOf(casesBody(""), JAC_2);

		post(CASES + "/decisions", choose(item, JAC_2, idOfRoute(item, "CAPTURE"), "Es la captura con horario"))
				.andExpect(status().isNoContent());

		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM upt_weekly_recognition_entry WHERE trigger = 'REVIEW_DECISION' AND run_id IS NULL",
				Integer.class)).isEqualTo(1);
		// Sin ejecucion completada la vista oficial no existe: el tablero sigue como en 006.
		mvc.perform(get("/api/v1/uptime/summary").cookie(manager).param("equipmentId",
				Feature005Fixtures.JAC_STATION.toString())).andExpect(jsonPath("$.weeklyOfficial").doesNotExist());
	}

	@Test
	void theChosenReadingBecomesTheOfficialOneAndNoPendingCaseEntersTheFigure() throws Exception {
		Map<String, Object> item = caseOf(casesBody(""), JAC_2);
		post(CASES + "/decisions", choose(item, JAC_2, idOfRoute(item, "REPORT_FILE"), "El Excel es el informe"))
				.andExpect(status().isNoContent());
		WeeklyOfficialFixture.enableRecognition(jdbc);

		// JAC_2 queda oficial con 97 %; los otros dos pares siguen en revision y no entran a la cifra.
		mvc.perform(get("/api/v1/uptime/summary").cookie(manager)
				.param("equipmentId", Feature005Fixtures.JAC_STATION.toString()).param("periodKind", "OFFICIAL")
				.param("from", week.toString()).param("to", week.plusWeeks(1).toString()))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(1))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.inReview").value(2))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("97.00"));
	}

	@Test
	void aBatchByRouteResolvesWhereTheRouteLeavesOneCandidateAndSaysWhatItLeaves() throws Exception {
		String body = casesBody("");
		Map<String, Object> same = caseOf(body, JAC_1);
		Map<String, Object> different = caseOf(body, JAC_2);
		Map<String, Object> twoCaptures = caseOf(body, JAC_3);

		Map<String, Object> batch = new java.util.LinkedHashMap<>();
		batch.put("route", "REPORT_FILE");
		batch.put("justification", "Lote de noviembre: el Excel es la fuente enviada");
		batch.put("cases", List.of(ref(JAC_1, same), ref(JAC_2, different)));
		String result = post(CASES + "/decisions/batch", batch).andExpect(status().isOk())
				.andExpect(jsonPath("$.applied").value(1)).andExpect(jsonPath("$.rejected.length()").value(1))
				.andExpect(jsonPath("$.rejected[0].reason").value("PERCENT_DIFFERS"))
				.andReturn().getResponse().getContentAsString();
		String batchId = JsonPath.read(result, "$.batchId");
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM upt_weekly_review_decision WHERE decision_batch_id = ?::uuid AND justification = ?",
				Integer.class, batchId, "Lote de noviembre: el Excel es la fuente enviada")).isEqualTo(1);

		// Dos capturas del mismo origen: por via CAPTURE no hay una unica candidata.
		Map<String, Object> byCapture = new java.util.LinkedHashMap<>();
		byCapture.put("route", "CAPTURE");
		byCapture.put("justification", "Lote por captura");
		byCapture.put("cases", List.of(ref(JAC_3, twoCaptures)));
		post(CASES + "/decisions/batch", byCapture).andExpect(status().isOk()).andExpect(jsonPath("$.applied").value(0))
				.andExpect(jsonPath("$.keptInReview[0].reason").value("ROUTE_NOT_UNIQUE"));
	}

	private Map<String, Object> ref(UUID connector, Map<String, Object> item) {
		Map<String, Object> ref = new java.util.LinkedHashMap<>();
		ref.put("connectorId", connector.toString());
		ref.put("referenceWeek", week.toString());
		ref.put("candidateRevisions", revisions(item));
		return ref;
	}

	@Test
	void theSamePercentIsComparedAtTwoDecimals() throws Exception {
		// 97,504 y 97,496 son el mismo 97,50 presentado; 97,50 y 97,51 no.
		jdbc.execute("TRUNCATE upt_measurement CASCADE");
		WeeklyOfficialFixture.report(jdbc, JAC_1, week, "97.504", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_1, week, "97.496");
		WeeklyOfficialFixture.report(jdbc, JAC_2, week, "97.50", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_2, week, "97.51");

		String body = casesBody("");

		assertThat(caseOf(body, JAC_1).get("samePercent")).isEqualTo(true);
		assertThat(caseOf(body, JAC_2).get("samePercent")).isEqualTo(false);
	}

	@Test
	void changedCandidatesGiveAConflictAndANeededJustificationIsValidated() throws Exception {
		Map<String, Object> item = caseOf(casesBody(""), JAC_2);
		Map<String, Object> stale = choose(item, JAC_2, idOfRoute(item, "REPORT_FILE"), "Justificacion");
		stale.put("candidateRevisions", Map.of(UUID.randomUUID().toString(), UUID.randomUUID().toString()));

		post(CASES + "/decisions", stale).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UPTIME_WEEKLY_CASE_CHANGED"));
		post(CASES + "/decisions", choose(item, JAC_2, idOfRoute(item, "REPORT_FILE"), null))
				.andExpect(jsonPath("$.code").value("UPTIME_WEEKLY_JUSTIFICATION_REQUIRED"));
		post(CASES + "/decisions", choose(item, JAC_2, idOfRoute(item, "REPORT_FILE"), "   "))
				.andExpect(jsonPath("$.code").value("UPTIME_WEEKLY_JUSTIFICATION_REQUIRED"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_review_decision", Integer.class)).isZero();
	}

	@Test
	void aCorrectionNotYetValidatedKeepsTheDecisionAndValidatingItReturnsTheCaseToReview() throws Exception {
		Map<String, Object> item = caseOf(casesBody(""), JAC_2);
		String chosen = idOfRoute(item, "REPORT_FILE");
		post(CASES + "/decisions", choose(item, JAC_2, chosen, "El Excel es el informe")).andExpect(status().isNoContent());
		assertThat(JsonPath.<Integer>read(casesBody(""), "$.totals.duplicate")).isEqualTo(2);

		// Una revision nueva sin validar no cambia la revision validada vigente: la decision sigue valiendo.
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, fault_minutes, offline_minutes, reported_percent, review_state, observations,
				    origin, equipment_label, connector_type_label, entered_at, uptime_basis)
				VALUES (gen_random_uuid(), ?::uuid, 2, 'MEASURED', 'ROLLING_7D', 9815, 0, 234, 96, 'PENDING', '[]', 'MANUAL',
				    'Equipo', 'CCS2', now(), 'REPORTED_PERCENT')
				""", chosen);
		jdbc.update("UPDATE upt_measurement SET latest_revision = 2 WHERE id = ?::uuid", chosen);
		assertThat(JsonPath.<Integer>read(casesBody(""), "$.totals.duplicate")).isEqualTo(2);

		// Validada la correccion, la revision validada cambia y el par vuelve a revision.
		jdbc.update("UPDATE upt_measurement_revision SET review_state = 'VALIDATED', validated_at = now() WHERE measurement_id = ?::uuid AND revision = 2",
				chosen);
		jdbc.update("UPDATE upt_measurement SET effective_revision = 2 WHERE id = ?::uuid", chosen);
		String after = casesBody("");
		assertThat(JsonPath.<Integer>read(after, "$.totals.duplicate")).isEqualTo(3);
		assertThat(caseOf(after, JAC_2).get("previousDecision")).isNotNull();
	}

	@Test
	void anOrphanCaptureCanGetAWeekAndAnOutOfMarginOneCanBeKeptProvisional() throws Exception {
		jdbc.execute("TRUNCATE upt_measurement CASCADE");
		UUID orphan = WeeklyOfficialFixture.capture(jdbc, JAC_1, week, "92", 8, false);
		// Termina 20 dias despues del lunes: fuera del margen de siete dias.
		UUID late = WeeklyOfficialFixture.capture(jdbc, JAC_2, week, "91", 20, true);
		String body = casesBody("");
		assertThat(JsonPath.<Integer>read(body, "$.totals.noReferenceWeek")).isEqualTo(1);
		assertThat(JsonPath.<Integer>read(body, "$.totals.incoherentWeek")).isEqualTo(1);

		Map<String, Object> assign = new java.util.LinkedHashMap<>();
		assign.put("action", "ASSIGN_WEEK");
		assign.put("measurementId", orphan.toString());
		assign.put("assignedWeek", week.toString());
		assign.put("candidateRevisions", revisions(caseOf(body, JAC_1)));
		assign.put("justification", "Era el informe de esa semana");
		post(CASES + "/decisions", assign).andExpect(status().isNoContent());

		Map<String, Object> keep = new java.util.LinkedHashMap<>();
		keep.put("connectorId", JAC_2.toString());
		keep.put("referenceWeek", week.toString());
		keep.put("action", "KEEP_PROVISIONAL");
		keep.put("measurementId", late.toString());
		keep.put("candidateRevisions", revisions(caseOf(body, JAC_2)));
		keep.put("justification", "El horario no corresponde a esa semana");
		post(CASES + "/decisions", keep).andExpect(status().isNoContent());

		String after = casesBody("");
		assertThat(JsonPath.<Integer>read(after, "$.totals.noReferenceWeek")).isZero();
		assertThat(JsonPath.<Integer>read(after, "$.totals.incoherentWeek")).isZero();
		// La lectura asignada es oficial sin haber cambiado: sigue sin semana en la medicion.
		WeeklyOfficialFixture.enableRecognition(jdbc);
		mvc.perform(get("/api/v1/uptime/summary").cookie(manager).param("equipmentId",
				Feature005Fixtures.JAC_STATION.toString()).param("periodKind", "OFFICIAL").param("from", week.toString())
				.param("to", week.plusWeeks(1).toString())).andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(1));
		assertThat(jdbc.queryForObject("SELECT reference_week FROM upt_measurement WHERE id = ?", java.sql.Date.class, orphan))
				.isNull();
	}
	@Test
	void anAnalystCanAcceptAnOutOfMarginReadingAndItBecomesOfficial() throws Exception {
		jdbc.execute("TRUNCATE upt_measurement CASCADE");
		// Termina 20 dias despues del lunes: fuera del margen de FR-120.6, por lo que queda en revision.
		UUID late = WeeklyOfficialFixture.capture(jdbc, JAC_2, week, "91", 20, true);
		WeeklyOfficialFixture.enableRecognition(jdbc);
		String summary = "/api/v1/uptime/summary";
		java.util.function.Supplier<org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder> official = () -> get(
				summary).cookie(manager).param("equipmentId", Feature005Fixtures.JAC_STATION.toString())
				.param("periodKind", "OFFICIAL").param("from", week.toString())
				.param("to", week.plusWeeks(1).toString());
		mvc.perform(official.get()).andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(0))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.inReview").value(1));

		Map<String, Object> item = caseOf(casesBody(""), JAC_2);
		post(CASES + "/decisions", choose(item, JAC_2, late.toString(), "Termina tarde, pero es el informe de esa semana"))
				.andExpect(status().isNoContent());

		assertThat(JsonPath.<Integer>read(casesBody(""), "$.totals.incoherentWeek")).isZero();
		mvc.perform(official.get()).andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(1))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.inReview").value(0));
		// La lectura no cambia: conserva su horario y su version.
		assertThat(jdbc.queryForObject("SELECT version FROM upt_measurement WHERE id = ?", Long.class, late)).isZero();
	}
}
