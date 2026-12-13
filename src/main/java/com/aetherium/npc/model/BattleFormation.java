package com.aetherium.npc.model;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

public enum BattleFormation {
    LINE("Línea"), COLUMN("Columna"), WEDGE("Cuña"), DEFENSIVE_CIRCLE("Círculo defensivo");

    private final String displayName;
    BattleFormation(String displayName){this.displayName=displayName;}
    public String displayName(){return displayName;}

    public static Optional<BattleFormation> parse(String input){
        if(input==null)return Optional.empty();
        String value=Normalizer.normalize(input.trim().toUpperCase(Locale.ROOT),Normalizer.Form.NFD)
                .replaceAll("\\p{M}","").replace(' ','_').replace('-','_');
        return switch(value){
            case "LINEA","LINE" -> Optional.of(LINE);
            case "COLUMNA","COLUMN" -> Optional.of(COLUMN);
            case "CUÑA","CUNA","WEDGE" -> Optional.of(WEDGE);
            case "CIRCULO","CIRCULO_DEFENSIVO","DEFENSIVE_CIRCLE" -> Optional.of(DEFENSIVE_CIRCLE);
            default -> Optional.empty();
        };
    }
}