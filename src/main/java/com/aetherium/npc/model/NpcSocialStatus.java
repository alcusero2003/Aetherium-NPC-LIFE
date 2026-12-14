package com.aetherium.npc.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Administrative social states for NPC profiles; economic release mechanics are handled by future modules. */
public enum NpcSocialStatus {
    LIBRE("Libre"),
    ESCLAVIZADO("Esclavizado"),
    LIBERADO("Liberado"),
    FUGADO("Fugado"),
    REBELDE("Rebelde");

    private final String displayName;

    NpcSocialStatus(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static Optional<NpcSocialStatus> parse(String input) {
        if (input == null || input.isBlank()) return Optional.empty();
        String normalized = input.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(status -> status.name().equals(normalized)
                        || status.displayName.equalsIgnoreCase(input.trim()))
                .findFirst();
    }
}
