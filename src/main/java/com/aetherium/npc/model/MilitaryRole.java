package com.aetherium.npc.model;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

public enum MilitaryRole {
    UNASSIGNED("Sin especialización"),
    INFANTRY("Infantería"),
    SPEARMAN("Lancero"),
    SWORDSMAN("Espadachín"),
    SHIELD_BEARER("Escudero / Portador de escudo"),
    ARCHER("Arquero"),
    CROSSBOWMAN("Ballestero"),
    CAVALRY("Caballería"),
    KNIGHT("Caballero"),
    BATTLE_MAGE("Mago de guerra"),
    HEALER("Sanador de campaña"),
    SCOUT("Explorador"),
    ASSASSIN("Infiltrador"),
    ENGINEER("Ingeniero militar"),
    SIEGE_OPERATOR("Operador de asedio"),
    BEAST_HANDLER("Domador de guerra"),
    GUARD("Guardia"),
    ROYAL_GUARD("Guardia real"),
    COMMANDER("Comandante"),
    QUARTERMASTER("Intendente / Logística");

    private final String displayName;
    MilitaryRole(String displayName){this.displayName=displayName;}
    public String displayName(){return displayName;}
    public static Optional<MilitaryRole> parse(String input){
        if(input==null)return Optional.empty();
        String normalized=Normalizer.normalize(input.trim().toUpperCase(Locale.ROOT),Normalizer.Form.NFD)
                .replaceAll("\\p{M}","").replace(' ','_').replace('-','_');
        return switch(normalized){
            case "NINGUNA","SIN_ASIGNAR","NONE" -> Optional.of(UNASSIGNED);
            case "INFANTE","INFANTERIA" -> Optional.of(INFANTRY);
            case "LANZAS","LANCERO" -> Optional.of(SPEARMAN);
            case "ESPADACHIN","ESPADA" -> Optional.of(SWORDSMAN);
            case "ESCUDERO","PORTADOR_DE_ESCUDO" -> Optional.of(SHIELD_BEARER);
            case "ARQUERO" -> Optional.of(ARCHER);
            case "BALLESTERO" -> Optional.of(CROSSBOWMAN);
            case "JINETE","MONTADO" -> Optional.of(CAVALRY);
            case "CABALLERO" -> Optional.of(KNIGHT);
            case "MAGO","MAGO_DE_GUERRA" -> Optional.of(BATTLE_MAGE);
            case "SANADOR","MEDICO_DE_CAMPAÑA","MEDICO_DE_CAMPANA" -> Optional.of(HEALER);
            case "EXPLORADOR","RASTREADOR" -> Optional.of(SCOUT);
            case "ASESINO","INFILTRADOR" -> Optional.of(ASSASSIN);
            case "INGENIERO" -> Optional.of(ENGINEER);
            case "ASALTO","OPERADOR_DE_ASALTO" -> Optional.of(SIEGE_OPERATOR);
            case "DOMADOR" -> Optional.of(BEAST_HANDLER);
            case "GUARDIA" -> Optional.of(GUARD);
            case "GUARDIA_REAL" -> Optional.of(ROYAL_GUARD);
            case "COMANDANTE" -> Optional.of(COMMANDER);
            case "INTENDENTE","LOGISTICA" -> Optional.of(QUARTERMASTER);
            default -> {
                try { yield Optional.of(valueOf(normalized)); }
                catch(IllegalArgumentException ex){yield Optional.empty();}
            }
        };
    }
}
