package com.tidsec.sarc_bakend.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Orden de migraciones de la Feature 012 sobre la version publicada (2026-12-04): la base de produccion
 * ya tiene la V023 de Enerlink (Feature 014). Una base en V023 con datos sinteticos se migra a V024
 * a V027 de la 012, la aplicacion arranca con {@code ddl-auto=validate} y ninguna tabla previa cambia
 * (conteo y huella md5 de las columnas previas). Contenedor propio y desechable.
 */
@SpringBootTest
class Feature012MigrationOrderTest {

	private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
	private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000012");
	private static final Map<String, String> BEFORE;

	static {
		POSTGRES.start();
		Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
				.locations("classpath:db/migration").target("023").load().migrate();
		try (Connection connection = connect()) {
			seed(connection);
			BEFORE = fingerprints(connection);
		}
		catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	@DynamicPropertySource
	static void datasource(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRES::getUsername);
		registry.add("spring.datasource.password", POSTGRES::getPassword);
	}

	@Autowired JdbcTemplate jdbc;

	@Test
	void appliesTheFeature012MigrationsAfterTheEnerlinkV023() {
		List<Map<String, Object>> history = jdbc.queryForList("""
				SELECT version, description, success FROM flyway_schema_history
				WHERE version IN ('023', '024', '025', '026', '027') ORDER BY installed_rank""");
		assertThat(history).extracting(row -> row.get("version") + " " + row.get("description") + " "
				+ row.get("success")).containsExactly(
						"023 consumo enerlink instancias true",
						"024 incidencias sin ticket true",
						"025 uptime informe semanal oficial true",
						"026 incidencias sin ticket con hitos true",
						"027 retirar tablas sin ticket v024 true");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE NOT success",
				Integer.class)).isZero();
	}

	@Test
	void theSeparateTicketlessTablesOfV024AreGone() {
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM information_schema.tables
				WHERE table_schema = 'public' AND table_name LIKE 'inc\\_ticketless%'""", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM information_schema.columns
				WHERE table_schema = 'public' AND table_name = 'inc_ticket' AND column_name = 'source_ticketless_id'""",
				Integer.class)).isZero();
	}

	@Test
	void keepsEveryPreviousTableUnchanged() throws SQLException {
		try (Connection connection = connect()) {
			Map<String, String> after = fingerprints(connection, BEFORE.keySet());
			assertThat(after).isEqualTo(BEFORE);
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM auth_user WHERE id = ?", Integer.class, USER_ID))
				.isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM asset_enerlink_portal_identity", Integer.class))
				.isZero();
	}

	private static Connection connect() throws SQLException {
		return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
	}

	private static void seed(Connection connection) throws SQLException {
		try (PreparedStatement user = connection.prepareStatement("""
				INSERT INTO auth_user (id, email, full_name, password_hash, status, must_change_password,
				    failed_login_attempts, created_at, updated_at, version)
				VALUES (?, 'orden-012@example.invalid', 'Usuario sintetico 012', 'hash-sintetico', 'ACTIVE',
				    false, 0, now(), now(), 0)""")) {
			user.setObject(1, USER_ID);
			user.executeUpdate();
		}
	}

	private static Map<String, String> fingerprints(Connection connection) throws SQLException {
		return fingerprints(connection, null);
	}

	/** Conteo y md5 de cada tabla, solo con las columnas que existian en V023 (las nuevas no cuentan). */
	private static Map<String, String> fingerprints(Connection connection, java.util.Set<String> only)
			throws SQLException {
		Map<String, List<String>> columns = new LinkedHashMap<>();
		try (PreparedStatement query = connection.prepareStatement("""
				SELECT table_name, column_name FROM information_schema.columns
				WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
				ORDER BY table_name, ordinal_position""");
				ResultSet rows = query.executeQuery()) {
			while (rows.next()) {
				columns.computeIfAbsent(rows.getString(1), k -> new java.util.ArrayList<>()).add(rows.getString(2));
			}
		}
		Map<String, String> result = new LinkedHashMap<>();
		for (var entry : columns.entrySet()) {
			String table = entry.getKey();
			if (only != null && !only.contains(table.split("\\|")[0])) {
				continue;
			}
			List<String> cols = BEFORE == null ? entry.getValue() : previousColumns(table, entry.getValue());
			String list = String.join(", ", cols.stream().map(c -> "\"" + c + "\"").toList());
			String sql = "SELECT count(*) || ':' || coalesce(md5(string_agg(t::text, '|' ORDER BY t::text)), '-') "
					+ "FROM (SELECT " + list + " FROM \"" + table + "\") t";
			try (PreparedStatement query = connection.prepareStatement(sql); ResultSet rows = query.executeQuery()) {
				rows.next();
				result.put(table, String.join(",", cols) + "|" + rows.getString(1));
			}
		}
		return result;
	}

	private static List<String> previousColumns(String table, List<String> current) {
		String before = BEFORE.get(table);
		if (before == null) {
			return current;
		}
		return List.of(before.substring(0, before.indexOf('|')).split(","));
	}
}
