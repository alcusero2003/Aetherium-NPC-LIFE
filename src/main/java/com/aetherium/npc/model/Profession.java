package com.aetherium.npc.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum Profession {
    NONE("Sin profesión"),
    BLACKSMITH("Herrero"),
    MINER("Minero"),
    FARMER("Agricultor"),
    ALCHEMIST("Alquimista"),
    MERCHANT("Comerciante"),
    BUILDER("Constructor"),
    COOK("Cocinero"),
    HEALER("Sanador"),
    TAMER("Domador"),
    EXPLORER("Explorador"),
    SOLDIER("Soldado"),
    ADVENTURER("Aventurero"),
    MERCENARY("Mercenario"),
    SERVANT("Sirviente"),
    MOUNT_TRAINER("Entrenador de monturas");

    private final String displayName;

    Profession(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static Optional<Profession> parse(String input) {
        String normalized = input.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(value -> value.name().equals(normalized)
                        || value.displayName.equalsIgnoreCase(input.trim()))
                .findFirst();
    }
}
