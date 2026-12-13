package com.aetherium.npc.service;

import com.aetherium.npc.model.MilitaryBattleOrder;
import com.aetherium.npc.model.MilitaryRole;
import com.aetherium.npc.model.MilitaryUnit;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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

/** Coordinated, lightweight combat AI. Automatic targeting is restricted to hostile monsters. */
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
        this.plugin = plugin; this.military = military; this.npcs = npcs; this.entities = entities;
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
        military.find(unitId).ifPresent(unit -> {
            unit.setCombatEnabled(enabled);
            if (enabled) unit.setBattleOrder(MilitaryBattleOrder.ASSAULT);
        });
        int changed = 0;
        for (UUID npcId : military.allMembers(unitId)) {
            NpcProfile profile = npcs.find(npcId).orElse(null);
            if (profile == null) continue;
            profile.setCombatEnabled(enabled);
            changed++;
        }
        return changed;
    }
    public boolean setBattleOrder(UUID unitId, MilitaryBattleOrder order) {
        MilitaryUnit unit = military.find(unitId).orElse(null);
        if (unit == null || order == null) return false;
        unit.setBattleOrder(order);
        if (order == MilitaryBattleOrder.ASSAULT || order == MilitaryBattleOrder.HOLD) unit.setCombatEnabled(true);
        if (order == MilitaryBattleOrder.RETREAT) unit.setCombatEnabled(false);
        for (UUID npcId : military.allMembers(unitId)) {
            NpcProfile profile = npcs.find(npcId).orElse(null);
            if (profile != null && order == MilitaryBattleOrder.RETREAT) profile.setCombatEnabled(false);
            if (profile != null && order == MilitaryBattleOrder.ASSAULT && unit.isCombatEnabled()) profile.setCombatEnabled(true);
        }
        return true;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        Map<UUID, Monster> coordinatedTargets = new HashMap<>();
        for (NpcProfile profile : npcs.all()) {
            if (profile.getEntityId() == null) continue;
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof Mob mob) || entity.isDead() || !entity.isValid()) continue;

            MilitaryUnit unit = military.unitForNpc(profile.getId()).orElse(null);
            if (unit == null) {
                if (profile.isCombatEnabled()) fightIndividually(profile, mob, findTarget(mob, DETECTION_RANGE), now);
                continue;
            }
            if (!profile.isCombatEnabled() && unit.getBattleOrder() != MilitaryBattleOrder.RETREAT) continue;
            if (unit.getBattleOrder() == MilitaryBattleOrder.RETREAT) {
                retreat(profile, mob, findTarget(mob, DETECTION_RANGE));
                continue;
            }
            if (!unit.isCombatEnabled()) continue;

            Monster target = coordinatedTargets.computeIfAbsent(unit.getId(), ignored -> findUnitTarget(unit, mob));
            if (unit.getBattleOrder() == MilitaryBattleOrder.HOLD && target != null
                    && mob.getLocation().distanceSquared(target.getLocation()) > 7.0 * 7.0) target = null;
            if (profile.getMilitaryRole() == MilitaryRole.HEALER) {
                supportWounded(unit, mob, now);
            } else {
                fightIndividually(profile, mob, target, now);
            }
        }
        nextAttack.entrySet().removeIf(entry -> entry.getValue() < now - 30000L);
    }

    private Monster findUnitTarget(MilitaryUnit unit, Mob fallback) {
        Entity commander = unit.getLeaderId() == null ? null
                : npcs.find(unit.getLeaderId()).flatMap(entities::findEntity).orElse(null);
        Mob anchor = commander instanceof Mob mob && mob.isValid() ? mob : fallback;
        return findTarget(anchor, DETECTION_RANGE);
    }

    private void fightIndividually(NpcProfile profile, Mob attacker, Monster target, long now) {
        if (target == null || target.isDead() || !target.isValid()) {
            attacker.getPathfinder().stopPathfinding();
            return;
        }
        double distance = attacker.getLocation().distanceSquared(target.getLocation());
        if (distance > MELEE_RANGE_SQUARED) {
            attacker.getPathfinder().moveTo(target.getLocation(), profile.getMilitaryRole() == MilitaryRole.SCOUT ? 1.15 : 1.0);
            if (isRanged(profile.getMilitaryRole()) && distance <= 14.0 * 14.0) attackRanged(profile, attacker, target, now);
        } else {
            attacker.getPathfinder().stopPathfinding();
            if (!isRanged(profile.getMilitaryRole())) attackMelee(profile, attacker, target, now);
        }
    }

    private Monster findTarget(Mob mob, double range) {
        Monster nearest = null;
        double best = range * range;
        for (Entity nearby : mob.getNearbyEntities(range, 8.0, range)) {
            if (!(nearby instanceof Monster monster) || monster.isDead() || !monster.isValid()) continue;
            double distance = mob.getLocation().distanceSquared(monster.getLocation());
            if (distance < best) { best = distance; nearest = monster; }
        }
        return nearest;
    }

    private void retreat(NpcProfile profile, Mob mob, Monster threat) {
        if (threat == null) { mob.getPathfinder().stopPathfinding(); return; }
        Vector away = mob.getLocation().toVector().subtract(threat.getLocation().toVector());
        away.setY(0);
        if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
        Location safe = mob.getLocation().add(away.normalize().multiply(9.0));
        mob.getPathfinder().moveTo(safe, 1.15);
    }

    private void supportWounded(MilitaryUnit unit, Mob healer, long now) {
        if (!ready(unit.getId(), now, 2200L)) return;
        LivingEntity wounded = null;
        double best = 8.0 * 8.0;
        for (UUID memberId : military.allMembers(unit.getId())) {
            NpcProfile ally = npcs.find(memberId).orElse(null);
            if (ally == null || ally.getEntityId() == null) continue;
            Entity entity = entities.findEntity(ally).orElse(null);
            if (!(entity instanceof LivingEntity living) || living.isDead() || !living.isValid()) continue;
            if (living.getHealth() >= living.getMaxHealth() * 0.70) continue;
            double distance = healer.getLocation().distanceSquared(living.getLocation());
            if (distance < best) { best = distance; wounded = living; }
        }
        if (wounded != null) wounded.setHealth(Math.min(wounded.getMaxHealth(), wounded.getHealth() + 2.0));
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
