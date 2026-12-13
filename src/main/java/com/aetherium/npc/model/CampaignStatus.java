package com.aetherium.npc.model;

public enum CampaignStatus {
    ACTIVE("En curso"),
    TRUCE("Tregua"),
    ENDED("Finalizada");

    private final String displayName;
    CampaignStatus(String displayName) { this.displayName = displayName; }
    public String displayName() { return displayName; }
}
