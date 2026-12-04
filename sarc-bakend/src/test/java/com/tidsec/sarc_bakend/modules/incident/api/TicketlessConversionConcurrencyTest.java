package com.tidsec.sarc_bakend.modules.incident.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.incident.support.IncidentApiSupport;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;

/** FR-113: dos aperturas simultaneas de la misma incidencia dan un solo ticket y consumen un solo numero. */
class TicketlessConversionConcurrencyTest extends IncidentApiSupport {

	private static final int ATTEMPTS = 4;

	@Test
	void simultaneousOpeningsWithDifferentKeysCreateOneTicketAndOneNumber() throws Exception {
		String registered = post(analyst(), "/ticketless", TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()))
				.andReturn().getResponse().getContentAsString();
		UUID incident = UUID.fromString(JsonPath.read(registered, "$.id"));
		long version = JsonPath.<Integer>read(registered, "$.version");
		int before = jdbc.queryForObject("SELECT next_number FROM inc_ticket_numbering WHERE id = 1", Integer.class);

		ExecutorService pool = Executors.newFixedThreadPool(ATTEMPTS);
		List<Integer> statuses = new ArrayList<>();
		try {
			CountDownLatch gate = new CountDownLatch(1);
			List<Future<Integer>> futures = new ArrayList<>();
			for (int i = 0; i < ATTEMPTS; i++) {
				String body = "{\"clientRequestId\":\"%s\",\"version\":%d}".formatted(UUID.randomUUID(), version);
				Callable<Integer> job = () -> {
					gate.await();
					return post(analyst(), "/ticketless/" + incident + "/open-ticket", body).andReturn().getResponse()
							.getStatus();
				};
				futures.add(pool.submit(job));
			}
			gate.countDown();
			for (Future<Integer> future : futures) {
				statuses.add(future.get(120, TimeUnit.SECONDS));
			}
		}
		finally {
			pool.shutdownNow();
		}

		assertThat(statuses.stream().filter(status -> status == 201)).hasSize(1);
		assertThat(statuses.stream().filter(status -> status == 409)).hasSize(ATTEMPTS - 1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM inc_ticket WHERE source_ticketless_id = ?", Integer.class,
				incident)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT next_number FROM inc_ticket_numbering WHERE id = 1", Integer.class))
				.isEqualTo(before + 1);
		assertThat(jdbc.queryForObject("SELECT status FROM inc_ticketless_incident WHERE id = ?", String.class, incident))
				.isEqualTo("CONVERTED");
	}
}
