package com.tidsec.sarc_bakend.modules.incident.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.incident.support.IncidentApiSupport;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;
import com.tidsec.sarc_bakend.support.Feature010Fixtures;
import com.tidsec.sarc_bakend.support.WebSessions;

import jakarta.servlet.http.Cookie;

/** Permisos de las incidencias sin ticket (FR-119): escribe Administrador y Analista; los cinco roles consultan. */
class TicketlessSecurityTest extends IncidentApiSupport {

	private static final String PATH = "/ticketless";

	private static boolean isEditor(Set<Role> roles) {
		return roles.contains(Role.ADMINISTRADOR) || roles.contains(Role.ANALISTA);
	}

	private UUID register() throws Exception {
		String body = post(analyst(), PATH, TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return UUID.fromString(JsonPath.read(body, "$.id"));
	}

	private RequestBuilder write(String kind, UUID id, Cookie session, boolean withCsrf) {
		long version = jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?", Long.class, id);
		return switch (kind) {
			case "register" -> finish(MockMvcRequestBuilders.post(BASE + PATH).contentType(MediaType.APPLICATION_JSON)
					.content(TicketlessFixtures.wallboxLoadStopped(UUID.randomUUID())), session, withCsrf);
			case "correct" -> finish(MockMvcRequestBuilders.post(BASE + PATH + "/" + id + "/corrections")
					.contentType(MediaType.APPLICATION_JSON).content(
							"{\"version\":%d,\"justification\":\"x\",\"changes\":{\"description\":\"y\"}}"
									.formatted(version)),
					session, withCsrf);
			case "annul" -> finish(MockMvcRequestBuilders.post(BASE + PATH + "/" + id + "/annul")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"version\":%d,\"reason\":\"x\"}".formatted(version)), session, withCsrf);
			default -> finish(MockMvcRequestBuilders.multipart(BASE + PATH + "/" + id + "/evidence")
					.file(new MockMultipartFile("file", "a.png", "image/png", new byte[] { 1 })), session, withCsrf);
		};
	}

	private static <B extends AbstractMockHttpServletRequestBuilder<B>> RequestBuilder finish(B request,
			Cookie session, boolean withCsrf) {
		if (session != null) {
			request.cookie(session);
		}
		return withCsrf ? request.with(WebSessions.xsrf()) : request;
	}

	private static final List<String> WRITES = List.of("register", "correct", "annul", "evidence");

	@Test
	void everyWriteIsForbiddenToTheReadOnlyRolesAndChangesNothing() throws Exception {
		UUID id = register();
		int incidents = count("inc_ticketless_incident");
		int events = count("inc_ticketless_event");

		for (Set<Role> roles : Feature010Fixtures.ROLE_SETS) {
			if (isEditor(roles)) {
				continue;
			}
			for (String kind : WRITES) {
				int status = mvc.perform(write(kind, id, as(roles.toArray(Role[]::new)), true)).andReturn()
						.getResponse().getStatus();
				assertThat(status).as("%s como %s", kind, roles).isEqualTo(403);
			}
		}

		assertThat(count("inc_ticketless_incident")).isEqualTo(incidents);
		assertThat(count("inc_ticketless_event")).isEqualTo(events);
		assertThat(count("inc_ticketless_evidence")).isZero();
	}

	@Test
	void theEditorsReachTheUseCases() throws Exception {
		UUID id = register();

		for (Set<Role> roles : Feature010Fixtures.ROLE_SETS) {
			if (!isEditor(roles)) {
				continue;
			}
			for (String kind : List.of("correct", "evidence")) {
				int status = mvc.perform(write(kind, id, as(roles.toArray(Role[]::new)), true)).andReturn()
						.getResponse().getStatus();
				assertThat(status).as("%s como %s", kind, roles).isNotIn(401, 403);
			}
		}
	}

	@Test
	void withoutASessionAnswers401AndWithoutCsrfAnswers403() throws Exception {
		UUID id = register();
		int events = count("inc_ticketless_event");

		for (String kind : WRITES) {
			assertThat(mvc.perform(write(kind, id, null, true)).andReturn().getResponse().getStatus())
					.as("sin sesion: %s", kind).isEqualTo(401);
			assertThat(mvc.perform(write(kind, id, analyst(), false)).andReturn().getResponse().getStatus())
					.as("sin CSRF: %s", kind).isEqualTo(403);
		}
		mvc.perform(MockMvcRequestBuilders.get(BASE + PATH + "/" + id)).andExpect(status().isUnauthorized());
		assertThat(count("inc_ticketless_event")).isEqualTo(events);
	}

	@Test
	void theFiveRolesReadTheDetailButOnlyEditorsSeeAnAnnulledOne() throws Exception {
		UUID id = register();
		for (Set<Role> roles : Feature010Fixtures.ROLE_SETS) {
			get(as(roles.toArray(Role[]::new)), PATH + "/" + id).andExpect(status().isOk());
		}
		get(as(Role.GERENTE), PATH + "/" + id).andExpect(
				org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.permissions.canEdit")
						.value(false));
		long version = jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?", Long.class, id);
		post(analyst(), PATH + "/" + id + "/annul", "{\"version\":%d,\"reason\":\"Duplicado\"}".formatted(version))
				.andExpect(status().isOk());

		for (Set<Role> roles : Feature010Fixtures.ROLE_SETS) {
			int expected = isEditor(roles) ? 200 : 404;
			get(as(roles.toArray(Role[]::new)), PATH + "/" + id).andExpect(status().is(expected));
		}
	}
}
