package com.aetherium.npc.model;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class ProgressionCatalog {
    public static final List<String> PROFESSIONAL = List.of("APRENDIZ", "OFICIAL", "EXPERTO", "MAESTRO", "GRAN_MAESTRO");
    public static final List<String> MILITARY = List.of("RECLUTA", "SOLDADO", "VETERANO", "ELITE", "SUBOFICIAL",
            "OFICIAL", "CAPITAN", "COMANDANTE", "GENERAL", "ALTO_COMANDANTE");
    public static final List<String> QUALITY = List.of("F", "E", "D", "C", "B", "A", "S", "SS", "SSS", "SSS+",
            "LEGENDARIO", "MITICO");

    private ProgressionCatalog() {}

    public static Optional<String> normalize(List<String> catalog, String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return catalog.stream().filter(rank -> rank.equalsIgnoreCase(normalized)).findFirst();
    }
}
