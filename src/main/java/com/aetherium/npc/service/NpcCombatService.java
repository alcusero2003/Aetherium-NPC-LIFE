package com.aetherium.npc.service;

import com.aetherium.npc.model.MilitaryRole;
import com.aetherium.npc.model.MilitaryUnit;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lightweight server-side combat controller. Units engage hostile monsters only;
 * player combat is deliberately excluded. Work is limited to loaded NPCs/chunks.
 */
public final class NpcCombatService {
    private static final double DETECTION_RANGE = 18.0;
    private static final double MELEE_RANGE_SQUARED = 3.2 * 3.2;
    private final JavaPlugin plugin;
    private final MilitaryUnitService military;
    private final NpcRepository npcs;
    private final NpcEntityService entities;
    private final Map<UUID, Long> nextAttack = new HashMap<>();
    private BukkitTask task;

    public NpcCombatService(JavaPlugin plugin, MilitaryUnitService military, NpcRepository npcs, NpcEntityService entities) {
        this.plugin = plugin;
        this.military = military;
        this.npcs = npcs;
        this.entities = entities;
    }

    public void start() {
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        nextAttack.clear();
    }

    public int engage(UUID unitId, boolean enabled) {
        int changed = 0;\n        military.find(unitId).ifPresent(unit -> unit.setCombatEnabled(enabled));
        for (UUID npcId : military.allMembers(unitId)) {
            NpcProfile profile = npcs.find(npcId).orElse(null);
            if (profile == null) continue;
            profile.setCombatEnabled(enabled);
            changed++;
        }
        return changed;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (NpcProfile profile : npcs.all()) {
            if (!profile.isCombatEnabled() || profile.getEntityId() == null) continue;
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof Mob mob) || entity.isDead() || !entity.isValid()) continue;
            Monster target = findTarget(mob);
            if (target == null) {
                mob.getPathfinder().stopPathfinding();
                continue;
            }
            double distance = mob.getLocation().distanceSquared(target.getLocation());
            if (distance > MELEE_RANGE_SQUARED) {
                mob.getPathfinder().moveTo(target.getLocation(), profile.getMilitaryRole() == MilitaryRole.SCOUT ? 1.15 : 1.0);
                if (isRanged(profile.getMilitaryRole()) && distance <= 14.0 * 14.0) {
                    attackRanged(profile, mob, target, now);
                }
            } else {
                mob.getPathfinder().stopPathfinding();
                if (!isRanged(profile.getMilitaryRole())) attackMelee(profile, mob, target, now);
            }
        }
        nextAttack.entrySet().removeIf(entry -> entry.getValue() < now - 30000L);
    }

    private Monster findTarget(Mob mob) {
        Monster nearest = null;
        double best = DETECTION_RANGE * DETECTION_RANGE;
        for (Entity nearby : mob.getNearbyEntities(DETECTION_RANGE, 8.0, DETECTION_RANGE)) {
            if (!(nearby instanceof Monster monster) || monster.isDead() || !monster.isValid()) continue;
            double distance = mob.getLocation().distanceSquared(monster.getLocation());
            if (distance < best) { best = distance; nearest = monster; }
        }
        return nearest;
    }

    private boolean isRanged(MilitaryRole role) {
        return role == MilitaryRole.ARCHER || role == MilitaryRole.CROSSBOWMAN || role == MilitaryRole.BATTLE_MAGE;
    }

    private void attackMelee(NpcProfile profile, Mob attacker, LivingEntity target, long now) {
        if (!ready(profile.getId(), now, 1100L)) return;
        double damage = switch (profile.getMilitaryRole()) {
            case SPEARMAN, SWORDSMAN, KNIGHT -> 4.0;
            case CAVALRY -> 5.0;
            case ASSASSIN -> 5.5;
            case SHIELD_BEARER, INFANTRY, GUARD, ROYAL_GUARD -> 3.0;
            default -> 2.0;
        };
        target.damage(damage, attacker);
    }

    private void attackRanged(NpcProfile profile, Mob attacker, LivingEntity target, long now) {
        long cooldown = profile.getMilitaryRole() == MilitaryRole.CROSSBOWMAN ? 1800L : 1400L;
        if (!ready(profile.getId(), now, cooldown)) return;
        Location origin = attacker.getLocation().add(0, Math.max(1.0, attacker.getHeight() * 0.8), 0);
        Location aim = target.getLocation().add(0, target.getHeight() * 0.55, 0);
        Vector velocity = aim.toVector().subtract(origin.toVector()).normalize()
                .multiply(profile.getMilitaryRole() == MilitaryRole.CROSSBOWMAN ? 2.6 : 2.1);
        Arrow arrow = attacker.getWorld().spawnArrow(origin, velocity, 1.6f, 4.0f);
        arrow.setShooter(attacker);
        arrow.setDamage(profile.getMilitaryRole() == MilitaryRole.BATTLE_MAGE ? 3.5 : 4.0);
        arrow.setCritical(profile.getMilitaryRole() == MilitaryRole.ARCHER);
    }

    private boolean ready(UUID id, long now, long cooldown) {
        long allowed = nextAttack.getOrDefault(id, 0L);
        if (now < allowed) return false;
        nextAttack.put(id, now + cooldown);
        return true;
    }
}
