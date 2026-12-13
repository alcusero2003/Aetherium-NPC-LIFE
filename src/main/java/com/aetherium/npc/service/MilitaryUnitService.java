package com.aetherium.npc.service;

import com.aetherium.npc.model.MilitaryUnit;
import com.aetherium.npc.model.MilitaryUnitType;
import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.storage.MilitaryUnitRepository;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Location;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class MilitaryUnitService {
    private final MilitaryUnitRepository units;
    private final NpcRepository npcs;
    private final NpcOrderService orders;

    public MilitaryUnitService(MilitaryUnitRepository units, NpcRepository npcs, NpcOrderService orders) {
        this.units = units; this.npcs = npcs; this.orders = orders;
    }
    public MilitaryUnit create(String name, MilitaryUnitType type, UUID parentId) {
        if (parentId != null) {
            MilitaryUnit parent = units.find(parentId).orElseThrow(() -> new IllegalArgumentException("UNIDAD_PADRE_NO_EXISTE"));
            if (hierarchy(type) >= hierarchy(parent.getType())) throw new IllegalArgumentException("JERARQUIA_INVALIDA");
        }
        MilitaryUnit unit = new MilitaryUnit(UUID.randomUUID(), name, type, parentId);
        units.add(unit);
        return unit;
    }
    public boolean join(UUID unitId, UUID npcId) {
        MilitaryUnit target = units.find(unitId).orElse(null);
        NpcProfile npc = npcs.find(npcId).orElse(null);
        if (target == null || npc == null) return false;
        for (MilitaryUnit unit : units.all()) unit.removeMember(npcId);
        target.addMember(npcId);
        npc.setUnit(target.getName());
        return true;
    }
    public boolean leave(UUID unitId, UUID npcId) {
        MilitaryUnit unit = units.find(unitId).orElse(null);
        NpcProfile npc = npcs.find(npcId).orElse(null);
        if (unit == null || npc == null || !unit.getMembers().contains(npcId)) return false;
        unit.removeMember(npcId);
        npc.setUnit("NINGUNA");
        return true;
    }
    public boolean setLeader(UUID unitId, UUID npcId) {
        MilitaryUnit unit = units.find(unitId).orElse(null);
        NpcProfile npc = npcs.find(npcId).orElse(null);
        if (unit == null || npc == null || !unit.getMembers().contains(npcId)) return false;
        if (rankScore(npc.getMilitaryRank()) < rankScore(unit.getType().minimumLeaderRank())) return false;
        unit.setLeaderId(npcId);
        return true;
    }
    public void issueOrder(UUID unitId, NpcOrderType order, Location point) {
        for (UUID npcId : allMembers(unitId)) {
            NpcProfile npc = npcs.find(npcId).orElse(null);
            if (npc == null) continue;
            orders.issue(npc, order, point);
        }
    }
    public Set<UUID> allMembers(UUID unitId) {
        Set<UUID> result = new HashSet<>();
        collectMembers(unitId, result, new HashSet<>());
        return result;
    }
    public Optional<MilitaryUnit> unitForNpc(UUID npcId) {
        return units.all().stream().filter(unit -> unit.getMembers().contains(npcId)).findFirst();
    }
    public List<MilitaryUnit> hierarchy(UUID unitId) {
        List<MilitaryUnit> result = new ArrayList<>();
        collectUnits(unitId, result, new HashSet<>());
        return result;
    }
    private void collectUnits(UUID unitId, List<MilitaryUnit> result, Set<UUID> visited) {
        if (!visited.add(unitId)) return;
        MilitaryUnit unit = units.find(unitId).orElse(null);
        if (unit == null) return;
        result.add(unit);
        for (MilitaryUnit child : units.all()) {
            if (unitId.equals(child.getParentId())) collectUnits(child.getId(), result, visited);
        }
    }
    private void collectMembers(UUID unitId, Set<UUID> result, Set<UUID> visited) {
        if (!visited.add(unitId)) return;
        MilitaryUnit unit = units.find(unitId).orElse(null);
        if (unit == null) return;
        result.addAll(unit.getMembers());
        for (MilitaryUnit child : units.all()) if (unitId.equals(child.getParentId()))
            collectMembers(child.getId(), result, visited);
    }
    public List<MilitaryUnit> children(UUID parentId) {
        List<MilitaryUnit> result = new ArrayList<>();
        for (MilitaryUnit unit : units.all()) if (parentId.equals(unit.getParentId())) result.add(unit);
        return result;
    }
    public Optional<MilitaryUnit> find(UUID id) { return units.find(id); }
    public java.util.Collection<MilitaryUnit> all() { return units.all(); }
    public void save() throws IOException { units.save(); npcs.save(); }

    private int hierarchy(MilitaryUnitType type) {
        return switch (type) {
            case SQUAD -> 0; case PLATOON -> 1; case COMPANY -> 2; case BATTALION -> 3;
            case REGIMENT -> 4; case DIVISION -> 5; case ARMY -> 6;
        };
    }
    private int rankScore(String rank) {
        return switch (rank == null ? "" : rank.toUpperCase()) {
            case "RECLUTA" -> 0; case "SOLDADO" -> 1; case "VETERANO" -> 2; case "ELITE" -> 3;
            case "SUBOFICIAL" -> 4; case "OFICIAL" -> 5; case "CAPITAN" -> 6;
            case "COMANDANTE" -> 7; case "GENERAL" -> 8; case "ALTO_COMANDANTE" -> 9;
            default -> -1;
        };
    }
}
