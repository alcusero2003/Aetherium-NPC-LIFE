package com.aetherium.npc.model;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

public enum MilitaryBattleOrder {
    ASSAULT("Asalto"),
    HOLD("Mantener posición"),
    RETREAT("Retirada");

    private final String displayName;
    MilitaryBattleOrder(String displayName) { this.displayName = displayName; }
    public String displayName() { return displayName; }

    public static Optional<MilitaryBattleOrder> parse(String input) {
        if (input == null) return Optional.empty();
        String value = Normalizer.normalize(input.trim().toUpperCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace(' ', '_').replace('-', '_');
        return switch (value) {
            case "ASALTO", "ATACAR", "ASSAULT" -> Optional.of(ASSAULT);
            case "MANTENER", "MANTENER_POSICION", "DEFENDER", "HOLD" -> Optional.of(HOLD);
            case "RETIRADA", "RETIRARSE", "REPLEGAR", "RETREAT" -> Optional.of(RETREAT);
            default -> Optional.empty();
        };
    }
}
