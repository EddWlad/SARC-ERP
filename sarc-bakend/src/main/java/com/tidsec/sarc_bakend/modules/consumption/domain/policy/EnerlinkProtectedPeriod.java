package com.tidsec.sarc_bakend.modules.consumption.domain.policy;

import java.time.LocalDate;

public final class EnerlinkProtectedPeriod {

	public static final LocalDate FROM_INCLUSIVE = LocalDate.of(2026, 7, 1);
	public static final LocalDate TO_EXCLUSIVE = LocalDate.of(2026, 12, 1);

	private EnerlinkProtectedPeriod() {
	}

	public static boolean contains(LocalDate declaredStartDate) {
		return declaredStartDate != null && !declaredStartDate.isBefore(FROM_INCLUSIVE)
				&& declaredStartDate.isBefore(TO_EXCLUSIVE);
	}
}
