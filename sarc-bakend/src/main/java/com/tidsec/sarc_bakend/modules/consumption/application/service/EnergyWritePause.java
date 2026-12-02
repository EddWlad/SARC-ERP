package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.shared.error.ServiceUnavailableException;

/** Indicador persistente e independiente de la pagina general de mantenimiento. */
@Component
public class EnergyWritePause {
	private final Path flag;
	public EnergyWritePause(@Value("${sarc.energy.write-pause-file:/var/lib/sarc/energy-write-pause.flag}") String flag) {
		this.flag = Path.of(flag);
	}
	public void requireAllowed() {
		// Solo se abre cuando el sistema puede afirmar que el indicador no existe.
		if (!Files.notExists(flag)) throw new ServiceUnavailableException("ENERGY_WRITES_PAUSED",
				"Las escrituras de Consumo están pausadas temporalmente; vuelva a intentarlo más tarde");
	}
}
