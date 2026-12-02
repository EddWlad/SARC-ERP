package com.tidsec.sarc_bakend.shared.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;

import jakarta.persistence.EntityManager;

/**
 * Bloqueos consultivos de PostgreSQL de alcance de transaccion: serializan las escrituras concurrentes sobre lo
 * mismo y se liberan solos al confirmar o revertir. Cada uso pone su propio prefijo para que dos tipos de
 * recurso nunca compartan clave.
 */
public final class AdvisoryLocks {

	private AdvisoryLocks() {
	}

	/**
	 * Toma el bloqueo de {@code prefix + key}; espera si otra transaccion lo tiene. Debe llamarse dentro de una
	 * transaccion. El subselect evita leer el valor void que devuelve {@code pg_advisory_xact_lock}.
	 */
	public static void lock(EntityManager entityManager, String prefix, String key) {
		entityManager.createNativeQuery(
				"SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(?1 || CAST(?2 AS text)))) AS locked")
				.setParameter(1, prefix).setParameter(2, key).getResultList();
	}

	/** Orden global de familias, independiente de los hashes calculados por PostgreSQL. */
	public enum Kind {
		BATCH_LINEAGE(1401), PORTAL_PAIR(1402), SESSION(1403);
		private final int namespace;
		Kind(int namespace) { this.namespace = namespace; }
	}

	/** Recurso de la Feature 014. El valor debe codificar de forma inequivoca sus componentes. */
	public record Key(Kind kind, String value) {
		public Key {
			Objects.requireNonNull(kind);
			Objects.requireNonNull(value);
		}
	}

	/** Forma compartida por alta, decision, importacion y vinculacion del mismo par. */
	public static Key portalPair(EnerlinkPortal portal, ExternalKey pair) {
		Objects.requireNonNull(portal);
		Objects.requireNonNull(pair);
		if (!pair.isComplete()) throw new IllegalArgumentException("El par debe estar completo");
		String asset = ExternalKey.normalizeComponent(pair.scope());
		String charger = ExternalKey.normalizeComponent(pair.externalId());
		return new Key(Kind.PORTAL_PAIR, portal.name() + ":" + asset.length() + ":" + asset + charger);
	}

	public static Key externalSession(String scope, String externalId) {
		Objects.requireNonNull(scope);
		Objects.requireNonNull(externalId);
		return new Key(Kind.SESSION, "external:" + scope.length() + ":" + scope + externalId);
	}

	public static Key physicalSession(UUID equipmentId, Instant start) {
		Objects.requireNonNull(equipmentId);
		Objects.requireNonNull(start);
		return new Key(Kind.SESSION, "physical:" + equipmentId + ":" + start.getEpochSecond() + ":" + start.getNano());
	}

	/**
	 * Primero bloquea lote/linaje, luego pares y por ultimo claves de sesion. Dentro de cada familia
	 * ordena y deduplica los hashes reales. El espacio de dos enteros de PostgreSQL separa familias
	 * aun si sus hashes coinciden y no interfiere con el espacio de entero largo de {@link #lock}.
	 * Todos los participantes deben reunir las claves de cada familia antes de adquirirla.
	 */
	public static void lockOrdered(EntityManager entityManager, Collection<Key> keys) {
		List<Key> unique = keys.stream().distinct().toList();
		if (unique.isEmpty()) return;
		StringBuilder sql = new StringBuilder("SELECT 1 FROM (SELECT pg_advisory_xact_lock(namespace, lock_id) FROM ("
				+ "SELECT DISTINCT namespace, hashtext(value) AS lock_id FROM (VALUES ");
		for (int i = 0; i < unique.size(); i++) {
			if (i > 0) sql.append(',');
			sql.append("(CAST(?").append(i * 2 + 1).append(" AS integer),CAST(?")
					.append(i * 2 + 2).append(" AS text))");
		}
		sql.append(") AS requested(namespace,value) ORDER BY namespace,lock_id) AS ordered) AS locked");
		var query = entityManager.createNativeQuery(sql.toString());
		for (int i = 0; i < unique.size(); i++) {
			query.setParameter(i * 2 + 1, unique.get(i).kind().namespace);
			query.setParameter(i * 2 + 2, unique.get(i).value());
		}
		query.getResultList();
	}

	/**
	 * Ejecuta y reintenta solamente un tramo, siempre en una transaccion nueva. El llamador avanza
	 * el cursor y los contadores despues del retorno, nunca dentro de una transaccion envolvente.
	 */
	public static <T> T runChunk(PlatformTransactionManager manager, int maxAttempts, Supplier<T> work) {
		if (maxAttempts < 1) throw new IllegalArgumentException("Se requiere al menos un intento");
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("Los tramos no admiten una transaccion envolvente");
		}
		TransactionTemplate template = new TransactionTemplate(manager);
		template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		template.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
		for (int attempt = 1; ; attempt++) {
			try {
				return template.execute(status -> work.get());
			} catch (TransientDataAccessException ex) {
				if (attempt >= maxAttempts) throw ex;
			}
		}
	}
}
