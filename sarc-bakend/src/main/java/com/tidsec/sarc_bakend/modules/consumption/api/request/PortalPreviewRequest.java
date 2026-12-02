package com.tidsec.sarc_bakend.modules.consumption.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PortalPreviewRequest(@Size(max = 100) String scope, @NotNull Long version) { }
