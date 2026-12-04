package com.tidsec.sarc_bakend.modules.uptime.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/** Rango legible de una semana en el selector (FR-151). */
class UptimeWeekLabelTest {

	@Test
	void aWeekInsideOneYearShowsTheYearOnce() {
		assertThat(UptimeWeeksQuery.label(LocalDate.parse("2026-11-23"))).isEqualTo("23 nov – 29 nov 2026");
		assertThat(UptimeWeeksQuery.label(LocalDate.parse("2026-10-26"))).isEqualTo("26 oct – 1 nov 2026");
	}

	@Test
	void aWeekThatCrossesTheYearShowsBothYears() {
		assertThat(UptimeWeeksQuery.label(LocalDate.parse("2026-12-28"))).isEqualTo("28 dic 2026 – 3 ene 2027");
	}
}
