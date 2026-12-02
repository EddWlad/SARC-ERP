package com.tidsec.sarc_bakend.modules.consumption.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class EnerlinkMigrationTest {

	@Test
	void upgradePreservesAnIsolatedCohortOf33324HistoricalSessions() throws Exception {
		try (var postgres = new PostgreSQLContainer("postgres:18")) {
			postgres.start();
			Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
					.target("22").load().migrate();
			try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
					postgres.getPassword()); var sql = connection.createStatement()) {
				UUID equipment = UUID.randomUUID(); UUID batch = UUID.randomUUID();
				sql.executeUpdate("""
						insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
						admin_status,schedule_mode,created_at,updated_at,version)
						values('%s','JAC','CHARGING_STATION','BENNY','QA escala','QA-ESCALA','QA-ESCALA',1,'NOT_DEFINED',now(),now(),0)
						""".formatted(equipment));
				sql.executeUpdate("""
						insert into energy_import_batch(id,source,source_scope,origin,checksum,original_ref,status,created_at,updated_at,version)
						values('%s','ENERLINK','','FILE','escala','private','COMPLETED',now(),now(),0)
						""".formatted(batch));
				sql.executeUpdate("""
						insert into energy_session(id,source,source_scope,external_session_id,equipment_id,network,
						infrastructure_type,source_connector,started_at,start_date,energy_kwh,state,revision,import_batch_id,
						source_approved,created_at,updated_at,version)
						select gen_random_uuid(),'ENERLINK','',n::text,'%s','JAC','CHARGING_STATION','CCS',
						timestamptz '2025-01-01 00:00:00+00' + n * interval '1 minute',
						date '2025-01-01' + (n / 1440), (n %% 300)::numeric / 10,'VALIDATED',1,'%s',false,now(),now(),0
						from generate_series(1,33324) n
						""".formatted(equipment, batch));
				String query = "select count(*)||':'||sum(energy_kwh)||':'||md5(string_agg(id::text,',' order by id)) from energy_session";
				String before = snapshot(sql, query);
				long start = System.nanoTime();
				Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()).load().migrate();
				long millis = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
				assertThat(snapshot(sql, query)).isEqualTo(before).startsWith("33324:");
				assertThat(snapshot(sql, "select count(*) from pg_indexes where indexname='ix_energy_session_physical_candidate'")).isEqualTo("1");
				System.out.printf("QA014: V022->V023, 33324 sesiones, migración %d ms; resumen conservado %s%n", millis, before);
			}
		}
	}

	@Test
	void upgradePreservesLegacySessionAndSeparatesVerifiedPortalIdentities() throws Exception {
		try (var postgres = new PostgreSQLContainer("postgres:18")) {
			postgres.start();
			Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
					.target("22").load().migrate();
			try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
					postgres.getPassword()); var sql = connection.createStatement()) {
				UUID batch = UUID.randomUUID();
				UUID session = UUID.randomUUID();
				UUID first = UUID.randomUUID();
				UUID second = UUID.randomUUID();
				sql.executeUpdate("""
						insert into energy_import_batch(id,source,source_scope,origin,checksum,original_ref,status,created_at,updated_at,version)
						values ('%s','ENERLINK','','FILE','before','private','COMPLETED',now(),now(),0)
						""".formatted(batch));
				sql.executeUpdate("""
						insert into energy_session(id,source,source_scope,external_session_id,started_at,start_date,
						state,revision,import_batch_id,source_approved,created_at,updated_at,version)
						values ('%s','ENERLINK','','8362',now(),current_date,'PENDING_LINK',1,'%s',false,now(),now(),0)
						""".formatted(session, batch));
				for (UUID equipment : new UUID[] { first, second }) {
					sql.executeUpdate("""
							insert into asset_equipment(id,network,infrastructure_type,brand,name,serial,assigned_code,
							admin_status,schedule_mode,created_at,updated_at,version)
							values('%s','JAC','CHARGING_STATION','BENNY','QA','%s','%s',1,'NOT_DEFINED',now(),now(),0)
							""".formatted(equipment, equipment, equipment));
				}
				for (String[] fixture : new String[][] {
						{ "A", first.toString(), "VALIDATED", "20", "null", "null" },
						{ "B", second.toString(), "VALIDATED", "30", "null", "null" },
						{ "SIN_DATO", first.toString(), "VALIDATED", "null", "null", "null" },
						{ "PRUEBA", first.toString(), "TEST", "7", "null", "null" },
						{ "BAJA", second.toString(), "VALIDATED", "9", "now()", "'Baja QA'" } }) {
					sql.executeUpdate("""
							insert into energy_session(id,source,source_scope,external_session_id,equipment_id,network,
							infrastructure_type,started_at,start_date,energy_kwh,state,revision,import_batch_id,
							source_approved,deleted_at,deletion_reason,created_at,updated_at,version)
							values(gen_random_uuid(),'ENERLINK','','%s','%s','JAC','CHARGING_STATION',
							'2026-10-21 15:00:00+00','2026-10-21',%s,'%s',1,'%s',false,%s,%s,now(),now(),0)
							""".formatted(fixture[0], fixture[1], fixture[3], fixture[2], batch, fixture[4], fixture[5]));
				}
				sql.executeUpdate("update energy_session set revision=2 where external_session_id='A'");
				sql.executeUpdate("""
						insert into energy_session_revision(id,session_id,revision,started_at,energy_kwh,import_batch_id,
						superseded_at,superseded_by_batch,equipment_id,kind)
						select gen_random_uuid(),id,1,started_at,18,import_batch_id,now(),import_batch_id,equipment_id,'IMPORT'
						from energy_session where external_session_id='A'
						""");
				sql.executeUpdate("""
						insert into energy_session_review(id,session_id,session_revision,session_version,decision,justification,energy_kwh,decided_at)
						select gen_random_uuid(),id,1,0,'APPROVED','Revisión histórica QA',1500,now()
						from energy_session where external_session_id='PRUEBA'
						""");
				sql.executeUpdate("""
						insert into energy_import_row(id,batch_id,row_number,external_session_id,classification,issues,
						non_preferred_source,test,approved,reassigned,outcome,outcome_detail)
						values(gen_random_uuid(),'%s',2,'A','NEW','[]'::jsonb,false,false,false,false,'INSERTED','QA')
						""".formatted(batch));
				String batchBefore = snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t) order by id),'[]'::jsonb)::text from energy_import_batch t");
				String rowsBefore = snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t)-'declared_start_date' order by id),'[]'::jsonb)::text from energy_import_row t");
				String revisionsBefore = snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t) order by id),'[]'::jsonb)::text from energy_session_revision t");
				String reviewsBefore = snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t) order by id),'[]'::jsonb)::text from energy_session_review t");
				String sessionsBefore = snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(s) order by id),'[]'::jsonb)::text from energy_session s");
				String totalsBefore = snapshot(sql, """
						select jsonb_agg(to_jsonb(t) order by equipment_id nulls last)::text from
						(select equipment_id,count(*) as sessions,coalesce(sum(energy_kwh),0) as kwh
						from energy_session where state='VALIDATED' and deleted_at is null group by equipment_id) t
						""");
				Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
						.load().migrate();
				assertThat(snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(s) order by id),'[]'::jsonb)::text from energy_session s"))
						.isEqualTo(sessionsBefore);
				assertThat(snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t) order by id),'[]'::jsonb)::text from energy_import_batch t")).isEqualTo(batchBefore);
				assertThat(snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t)-'declared_start_date' order by id),'[]'::jsonb)::text from energy_import_row t")).isEqualTo(rowsBefore);
				assertThat(snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t) order by id),'[]'::jsonb)::text from energy_session_revision t")).isEqualTo(revisionsBefore);
				assertThat(snapshot(sql, "select coalesce(jsonb_agg(to_jsonb(t) order by id),'[]'::jsonb)::text from energy_session_review t")).isEqualTo(reviewsBefore);
				assertThat(snapshot(sql, """
						select jsonb_agg(to_jsonb(t) order by equipment_id nulls last)::text from
						(select equipment_id,count(*) as sessions,coalesce(sum(energy_kwh),0) as kwh
						from energy_session where state='VALIDATED' and deleted_at is null group by equipment_id) t
						""")).isEqualTo(totalsBefore);
				assertThat(totalsBefore).contains("20.000", "30.000");
				try (var rows = sql.executeQuery("select source_scope, external_session_id, state from energy_session where id='" + session + "'")) {
					assertThat(rows.next()).isTrue();
					assertThat(rows.getString(1)).isEmpty();
					assertThat(rows.getString(2)).isEqualTo("8362");
					assertThat(rows.getString(3)).isEqualTo("PENDING_LINK");
				}
				String identity = """
						insert into asset_enerlink_portal_identity(id,portal,equipment_id,asset_name,charger_name,
						normalized_asset,normalized_charger,state,verified_by,verified_at,verification_reason,created_at,updated_at)
						values(gen_random_uuid(),'%s','%s','Plaza','Cargador','PLAZA','CARGADOR','VERIFIED',gen_random_uuid(),now(),%s,now(),now())
						""";
				sql.executeUpdate(identity.formatted("AUTOEASTERN", first, "'Comprobado'"));
				sql.executeUpdate(identity.formatted("JAC_ECUADOR", second, "'Comprobado'"));
				assertThatThrownBy(() -> sql.executeUpdate(identity.formatted("AUTOEASTERN", second, "'Comprobado'")))
						.isInstanceOf(SQLException.class).hasMessageContaining("uq_enerlink_portal_identity_verified");
				assertThatThrownBy(() -> sql.executeUpdate(identity.formatted("KIA_ECUADOR", second, "null")))
						.isInstanceOf(SQLException.class);
				UUID successor = UUID.randomUUID();
				UUID anotherSuccessor = UUID.randomUUID();
				for (UUID id : new UUID[] { successor, anotherSuccessor }) {
					sql.executeUpdate("""
							insert into energy_import_batch(id,source,source_scope,origin,checksum,original_ref,status,created_at,updated_at,version)
							values ('%s','ENERLINK','AUTOEASTERN','FILE','before','private','PARSING',now(),now(),0)
							""".formatted(id));
				}
				String edge = """
						insert into energy_import_succession(successor_id,root_id,predecessor_id,reason,
						predecessor_version,portal,created_by,created_at)
						values('%s','%s','%s','LEGACY_CONTINUATION',0,'AUTOEASTERN',gen_random_uuid(),now())
						""";
				sql.executeUpdate(edge.formatted(successor, batch, batch));
				assertThatThrownBy(() -> sql.executeUpdate(edge.formatted(anotherSuccessor, batch, batch)))
						.isInstanceOf(SQLException.class);
			}
		}
	}

	private static String snapshot(java.sql.Statement sql, String query) throws SQLException {
		try (var result = sql.executeQuery(query)) {
			if (!result.next()) throw new SQLException("La comparación no devolvió resultados");
			return result.getString(1);
		}
	}
}
