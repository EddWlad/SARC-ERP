package com.tidsec.sarc_bakend.modules.uptime.application.port;

/**
 * Interruptor de la presentacion «Informe semanal oficial» (research R9). Esta habilitada cuando existe una ejecucion
 * {@code COMPLETED} no revocada para la version de politica vigente; antes, el tablero sigue como en 006.
 */
public interface WeeklyRecognitionGate {

	boolean isEnabled();
}
