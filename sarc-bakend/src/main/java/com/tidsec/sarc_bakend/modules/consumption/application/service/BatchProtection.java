package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.time.LocalDate;

public record BatchProtection(LocalDate fromInclusive, LocalDate toExclusive, String state, int blockedRowCount) { }
