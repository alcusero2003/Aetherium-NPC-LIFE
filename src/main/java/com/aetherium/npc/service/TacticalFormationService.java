package com.aetherium.npc.service;

import com.aetherium.npc.model.BattleFormation;
import com.aetherium.npc.model.MilitaryUnit;
import com.aetherium.npc.model.MilitaryRole;
import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Assigns persistent guard destinations to each member so Paper's pathfinder
 * can arrange the unit into a tactical shape. This is positioning, not combat AI.
 */
public final class TacticalFormationService {
    private final MilitaryUnitService military;
    private final NpcRepository npcs;
    private final NpcOrderService orders;

    public TacticalFormationService(MilitaryUnitService military, NpcRepository npcs, NpcOrderService orders) {
        this.military = military;
        this.npcs = npcs;
        this.orders = orders;
    }

    public int deploy(UUID unitId, BattleFormation formation, Location anchor) {
        MilitaryUnit unit = military.find(unitId).orElse(null);
        if (unit == null || anchor == null || anchor.getWorld() == null) return 0;
        unit.setBattleFormation(formation);

        List<UUID> members = new ArrayList<>(military.allMembers(unitId));
        members.sort(Comparator.comparing(UUID::toString));
        if (members.isEmpty()) return 0;

        Vector forward = anchor.getDirection().setY(0).normalize();
        if (forward.lengthSquared() < 0.001) forward = new Vector(0, 0, 1);
        Vector right = new Vector(-forward.getZ(), 0, forward.getX());
        int assigned = 0;

        for (int i = 0; i < members.size(); i++) {
            NpcProfile npc = npcs.find(members.get(i)).orElse(null);
            if (npc == null) continue;
            Vector offset = slot(formation, i, members.size(), forward, right);
            offset = applyRolePosition(npc.getMilitaryRole(), offset, forward, right);
            Location destination = anchor.clone().add(offset);
            orders.issue(npc, NpcOrderType.GUARD, destination);
            assigned++;
        }
        return assigned;
    }

    private Vector slot(BattleFormation formation, int index, int total, Vector forward, Vector right) {
        return switch (formation) {
            case LINE -> {
                int row = index / 7;
                int column = index % 7;
                double lateral = (column - Math.min(6, total - row * 7 - 1) / 2.0) * 1.45;
                yield right.clone().multiply(lateral).subtract(forward.clone().multiply(row * 1.7));
            }
            case COLUMN -> forward.clone().multiply(-index * 1.55);
            case WEDGE -> {
                int row = (int)Math.ceil((Math.sqrt(8.0 * index + 1) - 1) / 2.0);
                int first = row * (row + 1) / 2;
                int position = index - first;
                double lateral = (position - row / 2.0) * 1.5;
                yield right.clone().multiply(lateral).subtract(forward.clone().multiply(row * 1.45));
            }
            case DEFENSIVE_CIRCLE -> {
                double angle = (Math.PI * 2.0 * index) / total;
                double radius = Math.max(2.0, total * 0.42);
                Vector side = right.clone().multiply(Math.cos(angle) * radius);
                Vector depth = forward.clone().multiply(Math.sin(angle) * radius);
                yield side.add(depth);
            }
        };
    }

    private Vector applyRolePosition(MilitaryRole role, Vector base, Vector forward, Vector right) {
        if (role == null) return base;
        return switch (role) {
            case ARCHER, CROSSBOWMAN, BATTLE_MAGE -> base.clone().subtract(forward.clone().multiply(2.2));
            case HEALER, QUARTERMASTER -> base.clone().subtract(forward.clone().multiply(3.2));
            case CAVALRY, KNIGHT -> base.clone().add(right.clone().multiply(base.getX() >= 0 ? 2.0 : -2.0));
            case SCOUT -> base.clone().add(forward.clone().multiply(2.0));
            default -> base;
        };
    }
}