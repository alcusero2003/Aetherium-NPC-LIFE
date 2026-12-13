package com.aetherium.npc.model;

import java.util.Locale;
import java.util.Optional;

public enum NpcOrderType {
    IDLE, FOLLOW, GUARD, PATROL;

    public static Optional<NpcOrderType> parse(String input) {
        String value = input.toUpperCase(Locale.ROOT);
        return switch (value) {
            case "SEGUIR", "FOLLOW" -> Optional.of(FOLLOW);
            case "GUARDAR", "DEFENDER", "GUARD" -> Optional.of(GUARD);
            case "PATRULLAR", "PATROL" -> Optional.of(PATROL);
            case "DETENER", "PARAR", "STOP", "IDLE" -> Optional.of(IDLE);
            default -> Optional.empty();
        };
    }
}