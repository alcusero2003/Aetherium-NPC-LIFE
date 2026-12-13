package com.aetherium.npc.model;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class MilitaryUnit {
    private final UUID id;
    private final String name;
    private final MilitaryUnitType type;
    private final UUID parentId;
    private final Set<UUID> members = new LinkedHashSet<>();
    private UUID leaderId;
    private BattleFormation battleFormation = BattleFormation.LINE;
    private MilitaryBattleOrder battleOrder = MilitaryBattleOrder.ASSAULT;
    private boolean combatEnabled;\n    private boolean strategicAiEnabled;

    public MilitaryUnit(UUID id, String name, MilitaryUnitType type, UUID parentId) {
        this.id = id; this.name = name; this.type = type; this.parentId = parentId;
    }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public MilitaryUnitType getType() { return type; }
    public UUID getParentId() { return parentId; }
    public Set<UUID> getMembers() { return Set.copyOf(members); }
    public UUID getLeaderId() { return leaderId; }
    public BattleFormation getBattleFormation() { return battleFormation; }
    public MilitaryBattleOrder getBattleOrder() { return battleOrder; }
    public boolean isCombatEnabled() { return combatEnabled; }\n    public boolean isStrategicAiEnabled() { return strategicAiEnabled; }\n    public void setStrategicAiEnabled(boolean enabled) { this.strategicAiEnabled = enabled; }
    public void setCombatEnabled(boolean enabled) { this.combatEnabled = enabled; }
    public void setBattleFormation(BattleFormation formation) { this.battleFormation = formation == null ? BattleFormation.LINE : formation; }
    public void setBattleOrder(MilitaryBattleOrder order) { this.battleOrder = order == null ? MilitaryBattleOrder.ASSAULT : order; }
    public void addMember(UUID npcId) { members.add(npcId); }
    public void removeMember(UUID npcId) { members.remove(npcId); if (npcId.equals(leaderId)) leaderId = null; }
    public void setLeaderId(UUID leaderId) { this.leaderId = leaderId; }
}
