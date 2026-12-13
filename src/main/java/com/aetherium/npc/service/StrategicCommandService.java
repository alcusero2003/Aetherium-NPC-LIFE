package com.aetherium.npc.service;

import com.aetherium.npc.model.MilitaryBattleOrder;
import com.aetherium.npc.model.MilitaryUnit;
import com.aetherium.npc.model.NpcProfile;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Rule-based strategic command AI. It only evaluates explicitly enabled units,
 * loaded NPC entities and vanilla hostile monsters. It never targets players.
 */
public final class StrategicCommandService {
    public record Assessment(int friendlyCount, int hostileCount, MilitaryBattleOrder order,
                             String reason, UUID reinforcementUnit, long evaluatedAt) {}

    private final JavaPlugin plugin;
    private final MilitaryUnitService military;
    private final NpcRepositoryView profiles;
    private final NpcEntityService entities;
    private final NpcCombatService combat;
    private final Map<UUID, Assessment> assessments = new HashMap<>();
    private final Map<UUID, Long> nextEvaluation = new HashMap<>();
    private BukkitTask task;

    public StrategicCommandService(JavaPlugin plugin, MilitaryUnitService military,
                                    com.aetherium.npc.storage.NpcRepository npcs,
                                    NpcEntityService entities, NpcCombatService combat) {
        this.plugin = plugin;
        this.military = military;
        this.profiles = npcs::find;
        this.entities = entities;
        this.combat = combat;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("strategic-ai.enabled", true)) return;
        long interval = Math.max(40L, plugin.getConfig().getLong("strategic-ai.tick-interval", 100L));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    public boolean setEnabled(UUID unitId, boolean enabled) {
        MilitaryUnit unit = military.find(unitId).orElse(null);
        if (unit == null) return false;
        unit.setStrategicAiEnabled(enabled);
        if (!enabled) {
            assessments.remove(unitId);
            nextEvaluation.remove(unitId);
        }
        return true;
    }

    public Assessment assessment(UUID unitId) {
        return assessments.get(unitId);
    }

    public List<String> recentLog(int limit) {
        Path log = plugin.getDataFolder().toPath().resolve("strategic-decisions.log");
        try {
            if (!Files.exists(log)) return List.of();
            List<String> lines = Files.readAllLines(log);
            return lines.stream().skip(Math.max(0, lines.size() - Math.max(1, limit))).toList();
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo leer el registro estratégico: " + exception.getMessage());
            return List.of();
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (MilitaryUnit unit : military.all()) {
            if (!unit.isStrategicAiEnabled() || now < nextEvaluation.getOrDefault(unit.getId(), 0L)) continue;
            long cooldown = Math.max(2000L, plugin.getConfig().getLong("strategic-ai.evaluation-cooldown-ms", 10000L));
            nextEvaluation.put(unit.getId(), now + cooldown);
            evaluate(unit, now);
        }
    }

    private void evaluate(MilitaryUnit unit, long now) {
        if (unit.getLeaderId() == null) return;
        NpcProfile leaderProfile = profiles.find(unit.getLeaderId()).orElse(null);
        if (leaderProfile == null) return;
        Entity leaderEntity = entities.findEntity(leaderProfile).orElse(null);
        if (!(leaderEntity instanceof Mob leader) || !leader.isValid() || leader.isDead()) return;

        Set<UUID> memberIds = military.allMembers(unit.getId());
        Set<UUID> counted = new HashSet<>();
        int friendly = 0;
        int hostile = 0;
        Location anchor = leader.getLocation();

        for (UUID memberId : memberIds) {
            NpcProfile profile = profiles.find(memberId).orElse(null);
            if (profile == null || !profile.getFaction().equalsIgnoreCase(leaderProfile.getFaction())) continue;
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()
                    || living.getWorld() != anchor.getWorld()) continue;
            double detectionRange = Math.max(8.0, plugin.getConfig().getDouble("strategic-ai.detection-range", 24.0));
            if (living.getLocation().distanceSquared(anchor) > detectionRange * detectionRange) continue;
            if (counted.add(memberId)) friendly++;
            if (living instanceof Mob mob) {
                for (Entity nearby : mob.getNearbyEntities(detectionRange, Math.max(8.0, detectionRange / 2.0), detectionRange)) {
                    if (nearby instanceof Monster monster && monster.isValid() && !monster.isDead()
                            && counted.add(monster.getUniqueId())) hostile++;
                }
            }
        }

        if (friendly == 0) return;
        MilitaryBattleOrder decision;
        String reason;
        if (hostile == 0) {
            decision = MilitaryBattleOrder.HOLD;
            reason = "Sin amenazas hostiles detectadas; conservar la posición.";
        } else if (hostile >= Math.max(2, friendly * 2)) {
            decision = MilitaryBattleOrder.RETREAT;
            reason = "Superioridad enemiga crítica (" + hostile + " amenazas frente a " + friendly + " aliados); replegarse.";
        } else if (hostile > friendly) {
            decision = MilitaryBattleOrder.HOLD;
            reason = "Amenazas superiores a la fuerza local; mantener posición y solicitar refuerzos.";
        } else {
            decision = MilitaryBattleOrder.ASSAULT;
            reason = "Fuerza local suficiente (" + friendly + " aliados frente a " + hostile + " amenazas); avanzar.";
        }

        MilitaryBattleOrder previous = unit.getBattleOrder();
        UUID reinforcement = null;
        if (hostile > friendly) reinforcement = requestNearbyReinforcement(unit, leaderProfile, anchor);
        if (previous != decision || (decision != MilitaryBattleOrder.RETREAT && !unit.isCombatEnabled())) combat.setBattleOrder(unit.getId(), decision);
        Assessment assessment = new Assessment(friendly, hostile, decision, reason, reinforcement, now);
        assessments.put(unit.getId(), assessment);
        if (previous != decision || reinforcement != null) appendDecision(unit, assessment);
    }

    private UUID requestNearbyReinforcement(MilitaryUnit unit, NpcProfile commander, Location anchor) {
        UUID parentId = unit.getParentId();
        for (MilitaryUnit candidate : military.all()) {
            if (candidate.getId().equals(unit.getId()) || candidate.isCombatEnabled()) continue;
            if (!Objects.equals(parentId, candidate.getParentId()) || candidate.getLeaderId() == null) continue;
            NpcProfile candidateLeader = profiles.find(candidate.getLeaderId()).orElse(null);
            if (candidateLeader == null || !candidateLeader.getFaction().equalsIgnoreCase(commander.getFaction())) continue;
            Set<UUID> candidateMembers = military.allMembers(candidate.getId());
            boolean sameFaction = !candidateMembers.isEmpty() && candidateMembers.stream()
                    .map(profiles::find).flatMap(java.util.Optional::stream)
                    .allMatch(member -> member.getFaction().equalsIgnoreCase(commander.getFaction()));
            if (!sameFaction) continue;
            Entity candidateEntity = entities.findEntity(candidateLeader).orElse(null);
            if (!(candidateEntity instanceof Mob mob) || !mob.isValid() || mob.isDead()
                    || mob.getWorld() != anchor.getWorld()) continue;
            double reinforcementRange = Math.max(8.0, plugin.getConfig().getDouble("strategic-ai.reinforcement-range", 32.0));
            if (mob.getLocation().distanceSquared(anchor) > reinforcementRange * reinforcementRange) continue;
            combat.setBattleOrder(candidate.getId(), MilitaryBattleOrder.HOLD);
            return candidate.getId();
        }
        return null;
    }

    private void appendDecision(MilitaryUnit unit, Assessment assessment) {
        Path log = plugin.getDataFolder().toPath().resolve("strategic-decisions.log");
        String line = Instant.ofEpochMilli(assessment.evaluatedAt()) + " | unit=" + unit.getId()
                + " | order=" + assessment.order() + " | allies=" + assessment.friendlyCount()
                + " | threats=" + assessment.hostileCount() + " | reason=" + assessment.reason()
                + (assessment.reinforcementUnit() == null ? "" : " | reinforcement=" + assessment.reinforcementUnit())
                + System.lineSeparator();
        try {
            Files.createDirectories(log.getParent());
            Files.writeString(log, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo registrar una decisión estratégica: " + exception.getMessage());
        }
    }

    @FunctionalInterface
    private interface NpcRepositoryView {
        java.util.Optional<NpcProfile> find(UUID id);
    }
}
