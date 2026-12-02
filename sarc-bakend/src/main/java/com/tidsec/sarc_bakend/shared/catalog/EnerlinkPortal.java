package com.tidsec.sarc_bakend.shared.catalog;

/** Instancias de Enerlink admitidas para nuevas importaciones y asociaciones. */
public enum EnerlinkPortal {

	AUTOEASTERN("Autoeastern"),
	JAC_ECUADOR("JAC Ecuador"),
	KIA_ECUADOR("KIA Ecuador");

	private final String label;

	EnerlinkPortal(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
