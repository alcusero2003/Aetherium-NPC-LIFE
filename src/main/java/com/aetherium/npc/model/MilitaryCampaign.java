package com.aetherium.npc.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class MilitaryCampaign {
    private final UUID id;
    private final String name;
    private final String attackingFaction;
    private final String defendingFaction;
    private CampaignStatus status = CampaignStatus.ACTIVE;
    private final Map<String, WarObjective> objectives = new LinkedHashMap<>();

    public MilitaryCampaign(UUID id, String name, String attackingFaction, String defendingFaction) {
        this.id = id;
        this.name = name;
        this.attackingFaction = attackingFaction;
        this.defendingFaction = defendingFaction;
    }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getAttackingFaction() { return attackingFaction; }
    public String getDefendingFaction() { return defendingFaction; }
    public CampaignStatus getStatus() { return status; }
    public void setStatus(CampaignStatus status) { this.status = status == null ? CampaignStatus.ACTIVE : status; }
    public Collection<WarObjective> getObjectives() { return objectives.values(); }
    public WarObjective objective(String id) { return objectives.get(id.toLowerCase(java.util.Locale.ROOT)); }
    public void addObjective(WarObjective objective) { objectives.put(objective.getId().toLowerCase(java.util.Locale.ROOT), objective); }
    public boolean isParticipant(String faction) {
        return faction != null && (attackingFaction.equalsIgnoreCase(faction) || defendingFaction.equalsIgnoreCase(faction));
    }
}
