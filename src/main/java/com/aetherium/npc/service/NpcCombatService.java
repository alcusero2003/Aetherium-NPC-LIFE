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

/** Lightweight unit combat AI. Automatic target selection is restricted to hostile monsters. */
public final class NpcCombatService {
    private static final double DETECTION_RANGE = 18.0;
    private static final double MELEE_RANGE_SQUARED = 3.2 * 3.2;
    private static final double RANGED_MIN_SQUARED = 7.0 * 7.0;
    private static final double RANGED_MAX_SQUARED = 16.0 * 16.0;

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
        var hierarchy = military.hierarchy(unitId);
        if (hierarchy.isEmpty()) return 0;
        for (MilitaryUnit unit : hierarchy) {
            unit.setCombatEnabled(enabled);
            if (enabled) unit.setBattleOrder(MilitaryBattleOrder.ASSAULT);
        }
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
        var hierarchy = military.hierarchy(unitId);
        if (hierarchy.isEmpty() || order == null) return false;
        boolean enabled = order != MilitaryBattleOrder.RETREAT;
        for (MilitaryUnit unit : hierarchy) {
            unit.setBattleOrder(order);
            unit.setCombatEnabled(enabled);
        }
        for (UUID npcId : military.allMembers(unitId)) {
            NpcProfile profile = npcs.find(npcId).orElse(null);
            if (profile != null) profile.setCombatEnabled(enabled);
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

            if (unit.getBattleOrder() == MilitaryBattleOrder.RETREAT) {
                retreat(mob, findTarget(mob, DETECTION_RANGE));
                continue;
            }
            if (!profile.isCombatEnabled() || !unit.isCombatEnabled()) continue;

            MilitaryRole role = profile.getMilitaryRole();
            Monster target = coordinatedTargets.computeIfAbsent(unit.getId(), ignored -> findUnitTarget(unit, mob));
            double holdRange = role == MilitaryRole.SIEGE_OPERATOR ? 24.0 : isRanged(role) ? 16.0 : 7.0;
            if (unit.getBattleOrder() == MilitaryBattleOrder.HOLD && target != null
                    && (target.getWorld() != mob.getWorld()
                    || mob.getLocation().distanceSquared(target.getLocation()) > holdRange * holdRange)) {
                target = null;
            }

            if (role == MilitaryRole.HEALER) {
                supportWounded(unit, mob, now);
            } else if (isSupportRole(role)) {
                supportCommander(unit, mob, role, target, now);
            } else if (isBodyguard(role)) {
                protectCommander(unit, mob, profile, target, now);
            } else if (role == MilitaryRole.CAVALRY) {
                fightFromFlank(profile, mob, target, now);
            } else if (isRanged(role)) {
                fightAtRange(profile, mob, target, now);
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

    private void protectCommander(MilitaryUnit unit, Mob guard, NpcProfile profile, Monster sharedTarget, long now) {
        Entity leaderEntity = unit.getLeaderId() == null ? null
                : npcs.find(unit.getLeaderId()).flatMap(entities::findEntity).orElse(null);
        if (!(leaderEntity instanceof Mob leader) || !leader.isValid() || leader.getWorld() != guard.getWorld()) {
            fightIndividually(profile, guard, sharedTarget, now);
            return;
        }

        Monster threat = findTarget(leader, 10.0);
        if (threat != null) {
            fightIndividually(profile, guard, threat, now);
            return;
        }

        if (guard.getLocation().distanceSquared(leader.getLocation()) > 4.0 * 4.0) {
            guard.getPathfinder().moveTo(leader.getLocation(), 1.05);
        } else {
            guard.getPathfinder().stopPathfinding();
        }
    }

    private boolean isSupportRole(MilitaryRole role) {
        return role == MilitaryRole.ENGINEER || role == MilitaryRole.QUARTERMASTER
                || role == MilitaryRole.BEAST_HANDLER;
    }

    /** Keeps logistics, engineering and beast-handling personnel near their command element. */
    private void supportCommander(MilitaryUnit unit, Mob supporter, MilitaryRole role, Monster sharedTarget, long now) {
        Entity leaderEntity = unit.getLeaderId() == null ? null
                : npcs.find(unit.getLeaderId()).flatMap(entities::findEntity).orElse(null);
        if (!(leaderEntity instanceof Mob leader) || !leader.isValid() || leader.getWorld() != supporter.getWorld()) {
            Monster nearby = findTarget(supporter, role == MilitaryRole.ENGINEER ? 8.0 : 5.0);
            if (nearby != null && supporter.getLocation().distanceSquared(nearby.getLocation()) <= MELEE_RANGE_SQUARED) {
                supporter.getPathfinder().stopPathfinding();
                if (ready(supporter.getUniqueId(), now, 1400L)) nearby.damage(2.5, supporter);
            } else if (nearby != null && role != MilitaryRole.QUARTERMASTER) {
                supporter.getPathfinder().moveTo(nearby.getLocation(), 0.9);
            } else {
                supporter.getPathfinder().stopPathfinding();
            }
            return;
        }

        double followDistance = role == MilitaryRole.ENGINEER ? 7.0 : role == MilitaryRole.QUARTERMASTER ? 5.0 : 6.0;
        double threatRange = role == MilitaryRole.ENGINEER ? 9.0 : 5.0;
        Monster threat = findTarget(leader, threatRange);
        if (threat != null) {
            if (supporter.getLocation().distanceSquared(threat.getLocation()) <= MELEE_RANGE_SQUARED) {
                supporter.getPathfinder().stopPathfinding();
                if (ready(supporter.getUniqueId(), now, 1400L)) threat.damage(role == MilitaryRole.ENGINEER ? 2.0 : 3.0, supporter);
            } else if (role != MilitaryRole.QUARTERMASTER) {
                supporter.getPathfinder().moveTo(threat.getLocation(), 0.9);
            } else if (supporter.getLocation().distanceSquared(leader.getLocation()) > followDistance * followDistance) {
                supporter.getPathfinder().moveTo(leader.getLocation(), 0.95);
            }
            return;
        }

        if (supporter.getLocation().distanceSquared(leader.getLocation()) > followDistance * followDistance) {
            supporter.getPathfinder().moveTo(leader.getLocation(), role == MilitaryRole.BEAST_HANDLER ? 1.05 : 0.95);
        } else {
            supporter.getPathfinder().stopPathfinding();
        }
    }

    private boolean isBodyguard(MilitaryRole role) {
        return role == MilitaryRole.GUARD || role == MilitaryRole.ROYAL_GUARD
                || role == MilitaryRole.SHIELD_BEARER || role == MilitaryRole.KNIGHT;
    }

    private void fightAtRange(NpcProfile profile, Mob attacker, Monster target, long now) {
        if (target == null || target.isDead() || !target.isValid() || target.getWorld() != attacker.getWorld()) {
            attacker.getPathfinder().stopPathfinding();
            return;
        }

        Location attackerLocation = attacker.getLocation();
        Location targetLocation = target.getLocation();
        double distance = attackerLocation.distanceSquared(targetLocation);
        double maxRange = profile.getMilitaryRole() == MilitaryRole.SIEGE_OPERATOR ? 24.0 : 16.0;
        double maxRangeSquared = maxRange * maxRange;

        if (distance < RANGED_MIN_SQUARED) {
            Vector away = attackerLocation.toVector().subtract(targetLocation.toVector());
            away.setY(0);
            if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
            Location retreatPoint = attackerLocation.clone().add(away.normalize().multiply(6.0));
            attacker.getPathfinder().moveTo(retreatPoint, 1.0);
        } else if (distance > maxRangeSquared) {
            Vector away = attackerLocation.toVector().subtract(targetLocation.toVector());
            away.setY(0);
            if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
            Location firingPoint = targetLocation.clone().add(away.normalize().multiply(11.0));
            attacker.getPathfinder().moveTo(firingPoint, 1.0);
        } else {
            attacker.getPathfinder().stopPathfinding();
        }

        if (distance <= maxRangeSquared) attackRanged(profile, attacker, target, now);
    }

    private void fightFromFlank(NpcProfile profile, Mob attacker, Monster target, long now) {
        if (target == null || target.isDead() || !target.isValid() || target.getWorld() != attacker.getWorld()) {
            attacker.getPathfinder().stopPathfinding();
            return;
        }

        double distance = attacker.getLocation().distanceSquared(target.getLocation());
        if (distance <= 4.0 * 4.0) {
            attacker.getPathfinder().stopPathfinding();
            attackMelee(profile, attacker, target, now);
            return;
        }

        Vector toward = target.getLocation().toVector().subtract(attacker.getLocation().toVector());
        toward.setY(0);
        if (toward.lengthSquared() < 0.01) toward = new Vector(1, 0, 0);
        toward.normalize();
        Vector side = new Vector(-toward.getZ(), 0, toward.getX());
        double sideSign = (profile.getId().getLeastSignificantBits() & 1L) == 0L ? 1.0 : -1.0;
        Location flankPoint = target.getLocation().clone()
                .add(side.multiply(4.0 * sideSign))
                .add(toward.multiply(1.5));
        attacker.getPathfinder().moveTo(flankPoint, 1.25);
    }

    private void fightIndividually(NpcProfile profile, Mob attacker, Monster target, long now) {
        if (target == null || target.isDead() || !target.isValid() || target.getWorld() != attacker.getWorld()) {
            attacker.getPathfinder().stopPathfinding();
            return;
        }
        double distance = attacker.getLocation().distanceSquared(target.getLocation());
        if (distance > MELEE_RANGE_SQUARED) {
            attacker.getPathfinder().moveTo(target.getLocation(), profile.getMilitaryRole() == MilitaryRole.SCOUT ? 1.15 : 1.0);
        } else {
            attacker.getPathfinder().stopPathfinding();
            attackMelee(profile, attacker, target, now);
        }
    }

    private Monster findTarget(Mob mob, double range) {
        Monster nearest = null;
        double best = range * range;
        for (Entity nearby : mob.getNearbyEntities(range, 8.0, range)) {
            if (!(nearby instanceof Monster monster) || monster.isDead() || !monster.isValid()) continue;
            double distance = mob.getLocation().distanceSquared(monster.getLocation());
            if (distance < best) {
                best = distance;
                nearest = monster;
            }
        }
        return nearest;
    }

    private void retreat(Mob mob, Monster threat) {
        if (threat == null || threat.getWorld() != mob.getWorld()) {
            mob.getPathfinder().stopPathfinding();
            return;
        }
        Vector away = mob.getLocation().toVector().subtract(threat.getLocation().toVector());
        away.setY(0);
        if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
        Location safe = mob.getLocation().clone().add(away.normalize().multiply(9.0));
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
            if (!(entity instanceof LivingEntity living) || living.isDead() || !living.isValid()
                    || living.getWorld() != healer.getWorld()) continue;
            if (living.getHealth() >= living.getMaxHealth() * 0.70) continue;
            double distance = healer.getLocation().distanceSquared(living.getLocation());
            if (distance < best) {
                best = distance;
                wounded = living;
            }
        }
        if (wounded != null) wounded.setHealth(Math.min(wounded.getMaxHealth(), wounded.getHealth() + 2.0));
    }

    private boolean isRanged(MilitaryRole role) {
        return role == MilitaryRole.ARCHER || role == MilitaryRole.CROSSBOWMAN
                || role == MilitaryRole.BATTLE_MAGE || role == MilitaryRole.SIEGE_OPERATOR;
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
        long cooldown = profile.getMilitaryRole() == MilitaryRole.SIEGE_OPERATOR ? 2600L
                : profile.getMilitaryRole() == MilitaryRole.CROSSBOWMAN ? 1800L : 1400L;
        if (!ready(profile.getId(), now, cooldown)) return;
        Location origin = attacker.getLocation().add(0, Math.max(1.0, attacker.getHeight() * 0.8), 0);
        Location aim = target.getLocation().add(0, target.getHeight() * 0.55, 0);
        Vector velocity = aim.toVector().subtract(origin.toVector()).normalize()
                .multiply(profile.getMilitaryRole() == MilitaryRole.SIEGE_OPERATOR ? 2.8
                        : profile.getMilitaryRole() == MilitaryRole.CROSSBOWMAN ? 2.6 : 2.1);
        Arrow arrow = attacker.getWorld().spawnArrow(origin, velocity, 1.6f, 4.0f);
        arrow.setShooter(attacker);
        arrow.setDamage(profile.getMilitaryRole() == MilitaryRole.SIEGE_OPERATOR ? 6.0
                : profile.getMilitaryRole() == MilitaryRole.BATTLE_MAGE ? 3.5 : 4.0);
        arrow.setCritical(profile.getMilitaryRole() == MilitaryRole.ARCHER);
    }

    private boolean ready(UUID id, long now, long cooldown) {
        long allowed = nextAttack.getOrDefault(id, 0L);
        if (now < allowed) return false;
        nextAttack.put(id, now + cooldown);
        return true;
    }
}
