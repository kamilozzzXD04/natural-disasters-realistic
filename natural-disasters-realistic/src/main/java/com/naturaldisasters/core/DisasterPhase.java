package com.naturaldisasters.core;

public enum DisasterPhase {
    FORMATION("Formacion"),
    INTENSIFICATION("Intensificacion"),
    DISSIPATION("Disipacion");

    private final String displayName;

    DisasterPhase(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
