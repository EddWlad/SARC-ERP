package com.tidsec.sarc_bakend.modules.inventory.api;

import static com.tidsec.sarc_bakend.support.WebSessions.login;
import static com.tidsec.sarc_bakend.support.WebSessions.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;
import java.util.List;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Email;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.identity.domain.model.UserAccount;
import com.tidsec.sarc_bakend.modules.identity.domain.repository.UserRepository;
import com.tidsec.sarc_bakend.shared.catalog.EquipmentDirectory;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkIdentityMatch;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;

/** Contrato HTTP y permisos con datos sinteticos en PostgreSQL aislado. */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EnerlinkPortalIdentityContractTest {
	private static final String PASSWORD = UUID.randomUUID().toString();
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder encoder;
	@Autowired EquipmentDirectory directory;
	private Cookie analyst;
	private Cookie manager;
	private Cookie admin;
	private UUID equipmentA;
	private UUID equipmentB;

	@BeforeEach
	void setup() throws Exception {
		jdbc.execute("TRUNCATE spring_session, spring_session_attributes, audit_event, auth_user_role, auth_user, "
				+ "asset_external_identity, asset_equipment CASCADE");
		for (Role role : new Role[] { Role.ANALISTA, Role.GERENTE, Role.ADMINISTRADOR }) {
			String password = encoder.encode(PASSWORD);
			UserAccount user = UserAccount.create(new Email(role.name().toLowerCase() + "@qa014.example.test"),
					"QA " + role, Set.of(role), password);
			user.changePassword(password);
			users.save(user);
		}
		analyst = login(mvc, "analista@qa014.example.test", PASSWORD);
		manager = login(mvc, "gerente@qa014.example.test", PASSWORD);
		admin = login(mvc, "administrador@qa014.example.test", PASSWORD);
		equipmentA = seedEquipment();
		equipmentB = seedEquipment();
	}

	@Test
	void legacyIdentityIsOnlyEvidenceAndStillRequiresVerificationInEachPortal() throws Exception {
		UUID legacyId = UUID.randomUUID();
		jdbc.update("""
				insert into asset_external_identity(id,equipment_id,platform,scope,external_id,verified,verified_at,
				created_at,updated_at,version) values(?,?,'ENERLINK','Sitio A','Cargador A',true,now(),now(),now(),0)
				""", legacyId, equipmentA);
		ExternalKey pair = new ExternalKey("sitio a", "cargador a");
		assertThat(match(EnerlinkPortal.KIA_ECUADOR, pair).status()).isEqualTo(EnerlinkIdentityMatch.Status.NOT_REGISTERED);
		String body = "{\"portal\":\"KIA_ECUADOR\",\"assetName\":\"Sitio A\",\"chargerName\":\"Cargador A\",\"legacyIdentityId\":\"%s\"}".formatted(legacyId);
		create(equipmentB, body, admin).andExpect(status().isUnprocessableEntity());
		MvcResult proposed = create(equipmentA, body, admin).andExpect(status().is2xxSuccessful()).andReturn();
		String json = proposed.getResponse().getContentAsString();
		assertThat(match(EnerlinkPortal.KIA_ECUADOR, pair).status()).isEqualTo(EnerlinkIdentityMatch.Status.NOT_VERIFIED);
		decision(equipmentA, JsonPath.read(json, "$.id"), "verify", JsonPath.read(json, "$.version"),
				"Cotejo independiente", admin).andExpect(status().is2xxSuccessful());
		assertThat(match(EnerlinkPortal.KIA_ECUADOR, pair).equipment().id()).isEqualTo(equipmentA);
		assertThat(match(EnerlinkPortal.JAC_ECUADOR, pair).status()).isEqualTo(EnerlinkIdentityMatch.Status.NOT_REGISTERED);
	}

	@Test
	void proposalsRequireExplicitVerificationAndResolveAmbiguityWithVersionedAuditableDecisions() throws Exception {
		ExternalKey pair = new ExternalKey("PLAZA A", "carga 1");
		assertThat(match(EnerlinkPortal.AUTOEASTERN, pair).status()).isEqualTo(EnerlinkIdentityMatch.Status.NOT_REGISTERED);
		assertThat(match(EnerlinkPortal.AUTOEASTERN, new ExternalKey("", "carga 1")).status())
				.isEqualTo(EnerlinkIdentityMatch.Status.INCOMPLETE);
		String payload = "{\"portal\":\"AUTOEASTERN\",\"assetName\":\"Plaza Á\",\"chargerName\":\"Carga 1\"}";
		MvcResult created = create(equipmentA, payload, analyst).andExpect(status().is2xxSuccessful()).andReturn();
		String association = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
		Number version = JsonPath.read(created.getResponse().getContentAsString(), "$.version");
		assertThat((String) JsonPath.read(created.getResponse().getContentAsString(), "$.state")).isEqualTo("PROPOSED");
		assertThat(match(EnerlinkPortal.AUTOEASTERN, pair).status()).isEqualTo(EnerlinkIdentityMatch.Status.NOT_VERIFIED);
		MvcResult repeated = create(equipmentA, payload, analyst).andExpect(status().is2xxSuccessful()).andReturn();
		assertThat((String) JsonPath.read(repeated.getResponse().getContentAsString(), "$.id")).isEqualTo(association);
		MvcResult other = create(equipmentB, "{\"portal\":\"AUTOEASTERN\",\"assetName\":\"plaza a\",\"chargerName\":\"CARGA 1\"}", analyst)
				.andExpect(status().is2xxSuccessful()).andReturn();
		String otherId = JsonPath.read(other.getResponse().getContentAsString(), "$.id");
		Number otherVersion = JsonPath.read(other.getResponse().getContentAsString(), "$.version");
		assertThat(match(EnerlinkPortal.AUTOEASTERN, pair).status()).isEqualTo(EnerlinkIdentityMatch.Status.AMBIGUOUS);
		decision(equipmentA, association, "verify", version, "evidencia", analyst).andExpect(status().isConflict());
		decision(equipmentB, otherId, "retire", otherVersion, "Equipo incorrecto", analyst).andExpect(status().is2xxSuccessful());
		decision(equipmentA, association, "verify", version, "   ", analyst).andExpect(status().isBadRequest());
		MvcResult verified = decision(equipmentA, association, "verify", version, "Cotejado con portal", analyst)
				.andExpect(status().is2xxSuccessful()).andReturn();
		assertThat((String) JsonPath.read(verified.getResponse().getContentAsString(), "$.state")).isEqualTo("VERIFIED");
		assertThat(match(EnerlinkPortal.AUTOEASTERN, pair).equipment().id()).isEqualTo(equipmentA);
		decision(equipmentA, association, "retire", version, "Version antigua", analyst).andExpect(status().isConflict());
		decision(equipmentA, association, "retire", version, "Sin permiso", manager).andExpect(status().isForbidden());
		mvc.perform(get(path(equipmentA)).cookie(analyst)).andExpect(status().isOk());
		String managerView = mvc.perform(get(path(equipmentA)).cookie(manager)).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString();
		assertThat(managerView).doesNotContain("Cotejado con portal");
		assertThat(jdbc.queryForObject("select count(*) from audit_event where entity_id = ?", Integer.class,
				UUID.fromString(association))).isGreaterThanOrEqualTo(2);
		MvcResult jac = create(equipmentB, payload.replace("AUTOEASTERN", "JAC_ECUADOR"), analyst)
				.andExpect(status().is2xxSuccessful()).andReturn();
		String jacBody = jac.getResponse().getContentAsString();
		decision(equipmentB, JsonPath.read(jacBody, "$.id"), "verify", JsonPath.read(jacBody, "$.version"),
				"Cotejado JAC", analyst).andExpect(status().is2xxSuccessful());
		assertThat(match(EnerlinkPortal.JAC_ECUADOR, pair).equipment().id()).isEqualTo(equipmentB);
		create(equipmentB, payload, analyst).andExpect(status().is2xxSuccessful());
		assertThat(match(EnerlinkPortal.AUTOEASTERN, pair).status()).isEqualTo(EnerlinkIdentityMatch.Status.AMBIGUOUS);
	}

	private EnerlinkIdentityMatch match(EnerlinkPortal portal, ExternalKey pair) {
		return directory.matchEnerlinkIdentities(portal, List.of(pair)).get(pair);
	}

	private org.springframework.test.web.servlet.ResultActions create(UUID equipment, String body, Cookie actor) throws Exception {
		return mvc.perform(post(path(equipment)).with(xsrf()).cookie(actor).contentType(MediaType.APPLICATION_JSON).content(body));
	}
	private org.springframework.test.web.servlet.ResultActions decision(UUID equipment, String id, String action,
			Number version, String reason, Cookie actor) throws Exception {
		return mvc.perform(post(path(equipment) + "/" + id + "/" + action).with(xsrf()).cookie(actor)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"version\":%s,\"reason\":\"%s\"}".formatted(version, reason)));
	}
	private static String path(UUID equipment) { return "/api/v1/equipment/" + equipment + "/enerlink-portal-identities"; }
	private UUID seedEquipment() {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
				admin_status,schedule_mode,created_at,updated_at,version)
				values(?,'JAC','CHARGING_STATION','BENNY','QA014',?,?,1,'NOT_DEFINED',now(),now(),0)
				""", id, id.toString(), id.toString());
		return id;
	}
}
