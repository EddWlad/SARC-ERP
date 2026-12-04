package com.tidsec.sarc_bakend.modules.incident.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.incident.domain.repository.IncidentRegistryRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketListQuery;

/**
 * Registro unificado con SQL nativo (feature 012, research R5): un {@code UNION ALL} de los tickets y de las
 * incidencias sin ticket que siguen registradas o anuladas (las convertidas aparecen solo como su ticket), con las
 * mismas columnas en ambos lados. Todos los valores van como parametros; el unico texto que se concatena al SQL sale
 * de enumeraciones del dominio, nunca del cliente. Solo devuelve las identidades de la pagina y el total.
 */
@Component
class IncidentRegistryRepositoryAdapter implements IncidentRegistryRepository {

	private static final String PRIORITY_RANK = "CASE t.priority WHEN 'CRITICAL' THEN 3 WHEN 'HIGH' THEN 2 ELSE 1 END";

	/** Los dos lados con las mismas columnas y el mismo orden. */
	private static final String UNION = """
			SELECT 'TICKET' AS kind, t.id AS id, t.ticket_number AS number, t.state AS state,
			       t.element_class AS element_class, t.incident_type AS incident_type, t.network_at_t0 AS network,
			       t.equipment_id AS equipment_id, t.reference_equipment_id AS reference_equipment_id,
			       (SELECT m.occurred_at FROM inc_episode e JOIN inc_milestone m ON m.episode_id = e.id AND m.kind = 'T0'
			         WHERE e.ticket_id = t.id AND e.ordinal = 1) AS reported_at,
			       t.last_activity_at AS last_activity, %s AS priority_rank, t.priority AS priority,
			       t.current_responsible_id AS responsible_id, lower(t.current_responsible_name) AS responsible,
			       lower(coalesce(t.ticket_code, '') || ' ' || t.description || ' ' || coalesce(t.equipment_label_at_t0, '')
			         || ' ' || coalesce(t.site_label_at_t0, '') || ' ' || coalesce(t.element_name, '')) AS haystack
			  FROM inc_ticket t
			UNION ALL
			SELECT 'TICKETLESS', i.id, NULL::integer,
			       CASE WHEN i.status = 'ANNULLED' THEN 'ANNULLED'
			            WHEN i.outcome = 'RESOLVED' THEN 'TICKETLESS_RESOLVED' ELSE 'TICKETLESS_NO_ACTION' END,
			       i.element_class, i.incident_type, i.network_at_report, i.equipment_id, i.reference_equipment_id,
			       i.reported_at, i.updated_at, NULL::integer, NULL::varchar, NULL::uuid, NULL::text,
			       lower(i.description || ' ' || coalesce(i.equipment_label_at_report, '') || ' '
			         || coalesce(i.site_label_at_report, '') || ' ' || coalesce(i.element_name, '') || ' '
			         || coalesce(i.action_taken, '') || ' ' || coalesce(i.no_action_reason, ''))
			  FROM inc_ticketless_incident i
			 WHERE i.status <> 'CONVERTED'
			""".formatted(PRIORITY_RANK);

	private final JdbcTemplate jdbc;

	IncidentRegistryRepositoryAdapter(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	@Transactional(readOnly = true)
	public Page find(RegistryQuery query) {
		List<Object> params = new ArrayList<>();
		String where = where(query, params);
		String from = " FROM (" + UNION + ") r" + where;
		Long total = jdbc.queryForObject("SELECT count(*)" + from, Long.class, params.toArray());
		List<Object> pageParams = new ArrayList<>(params);
		pageParams.add(query.size());
		pageParams.add((long) query.page() * query.size());
		List<Row> rows = jdbc.query("SELECT r.kind, r.id" + from + orderBy(query.sort()) + " LIMIT ? OFFSET ?",
				(rs, row) -> new Row(Kind.valueOf(rs.getString(1)), rs.getObject(2, UUID.class)),
				pageParams.toArray());
		return new Page(rows, total == null ? 0 : total);
	}

	private static String where(RegistryQuery query, List<Object> params) {
		List<String> clauses = new ArrayList<>();
		if (query.record() == RegistryQuery.RecordFilter.TICKETLESS && query.ticketOnlyFilter()) {
			// Prioridad, responsable y condicion no existen sin ticket: no hay nada que listar.
			clauses.add("1 = 0");
		}
		else if (query.record() == RegistryQuery.RecordFilter.TICKET || query.ticketOnlyFilter()) {
			clauses.add("r.kind = 'TICKET'");
		}
		else if (query.record() == RegistryQuery.RecordFilter.TICKETLESS) {
			clauses.add("r.kind = 'TICKETLESS'");
		}
		if (!query.includeAnnulled()) {
			clauses.add("r.state <> 'ANNULLED'");
		}
		if (query.states() != null && !query.states().isEmpty()) {
			clauses.add("r.state IN (" + query.states().stream().map(state -> "?").collect(Collectors.joining(", "))
					+ ")");
			query.states().forEach(state -> params.add(state.name()));
		}
		if (query.elementClass() != null) {
			clauses.add("r.element_class = ?");
			params.add(query.elementClass().name());
		}
		if (query.incidentType() != null) {
			clauses.add("r.incident_type = ?");
			params.add(query.incidentType().name());
		}
		if (query.network() != null) {
			if (TicketListQuery.NO_NETWORK.equals(query.network())) {
				clauses.add("r.network IS NULL");
			}
			else {
				clauses.add("r.network = ?");
				params.add(query.network());
			}
		}
		if (query.equipmentId() != null) {
			clauses.add("(r.equipment_id = ? OR r.reference_equipment_id = ?)");
			params.add(query.equipmentId());
			params.add(query.equipmentId());
		}
		if (query.priority() != null) {
			clauses.add("r.priority = ?");
			params.add(query.priority().name());
		}
		if (query.responsibleId() != null) {
			clauses.add("r.responsible_id = ?");
			params.add(query.responsibleId());
		}
		if (query.condition() != null) {
			clauses.add("r.id IN (SELECT t.id FROM inc_ticket t WHERE " + TicketListRepositoryAdapter.condition(query.condition())
					+ ")");
		}
		if (query.from() != null) {
			clauses.add("r.reported_at >= ?");
			params.add(OffsetDateTime.ofInstant(query.from(), ZoneOffset.UTC));
		}
		if (query.to() != null) {
			clauses.add("r.reported_at < ?");
			params.add(OffsetDateTime.ofInstant(query.to(), ZoneOffset.UTC));
		}
		if (query.search() != null && !query.search().isBlank()) {
			clauses.add("r.haystack LIKE ? ESCAPE '\\'");
			params.add("%" + escapeLike(query.search().strip().toLowerCase(Locale.ROOT)) + "%");
		}
		return clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
	}

	/** Las incidencias sin ticket no tienen numero, prioridad ni responsable: quedan al final en cualquier sentido. */
	private static String orderBy(RegistryQuery.Sort sort) {
		String direction = sort.descending() ? " DESC" : " ASC";
		String expression = switch (sort.field()) {
			case REPORTED_AT -> "r.reported_at";
			case CODE -> "r.number";
			case STATE -> "r.state";
			case TYPE -> TicketListRepositoryAdapter.typeLabelExpression("r.incident_type");
			case NETWORK -> "coalesce(r.network, 'ZZZ')";
			case PRIORITY -> "r.priority_rank";
			case RESPONSIBLE -> "r.responsible";
			case LAST_ACTIVITY -> "r.last_activity";
		};
		return " ORDER BY " + expression + direction + " NULLS LAST, r.reported_at DESC, r.id";
	}

	private static String escapeLike(String text) {
		return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
