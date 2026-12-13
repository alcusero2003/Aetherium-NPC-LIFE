package com.aetherium.npc.model;

import java.util.Locale;
import java.util.Optional;

public enum MilitaryUnitType {
    SQUAD("Escuadra", "SUBOFICIAL"),
    PLATOON("Pelotón", "OFICIAL"),
    COMPANY("Compañía", "CAPITAN"),
    BATTALION("Batallón", "COMANDANTE"),
    REGIMENT("Regimiento", "GENERAL"),
    DIVISION("División", "GENERAL"),
    ARMY("Ejército", "ALTO_COMANDANTE");

    private final String displayName;
    private final String minimumLeaderRank;
    MilitaryUnitType(String displayName, String minimumLeaderRank) {
        this.displayName = displayName;
        this.minimumLeaderRank = minimumLeaderRank;
    }
    public String displayName() { return displayName; }
    public String minimumLeaderRank() { return minimumLeaderRank; }
    public static Optional<MilitaryUnitType> parse(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        return switch (normalized) {
            case "ESCUADRA" -> Optional.of(SQUAD);
            case "PELOTON" -> Optional.of(PLATOON);
            case "COMPANIA" -> Optional.of(COMPANY);
            case "BATALLON" -> Optional.of(BATTALION);
            case "REGIMIENTO" -> Optional.of(REGIMENT);
            case "DIVISION" -> Optional.of(DIVISION);
            case "EJERCITO" -> Optional.of(ARMY);
            default -> {
                try { yield Optional.of(valueOf(normalized)); }
                catch (IllegalArgumentException ex) { yield Optional.empty(); }
            }
        };
    }
}
