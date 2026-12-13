package com.aetherium.npc.service;

import com.aetherium.npc.model.CampaignStatus;
import com.aetherium.npc.model.MilitaryCampaign;
import com.aetherium.npc.model.MilitaryUnit;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.WarObjective;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Dedicated territorial intelligence for campaign garrisons.
 * It runs only on the server thread and only considers loaded AETHERIUM NPC entities.
 */
public final class TerritoryAiService {
    private final JavaPlugin plugin;
    private final MilitaryCampaignService campaigns;
    private final MilitaryUnitService military;
    private final NpcRepository npcs;
    private final NpcEntityService entities;
    private final Map<String, Long> uncontestedSince = new HashMap<>();
    private BukkitTask task;
    private int cursor;

    public TerritoryAiService(JavaPlugin plugin, MilitaryCampaignService campaigns,
                              MilitaryUnitService military, NpcRepository npcs,
                              NpcEntityService entities) {
        this.plugin = plugin;
        this.campaigns = campaigns;
        this.military = military;
        this.npcs = npcs;
        this.entities = entities;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("territory-ai.enabled", true)) return;
        long interval = Math.max(20L, plugin.getConfig().getLong("territory-ai.tick-interval", 40L));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        uncontestedSince.clear();
    }

    private void tick() {
        int maxObjectives = Math.max(1, plugin.getConfig().getInt("territory-ai.max-objectives-per-cycle", 12));
        int processed = 0;
        for (MilitaryCampaign campaign : campaigns.all()) {
            if (campaign.getStatus() != CampaignStatus.ACTIVE) continue;
            for (WarObjective objective : campaign.getObjectives()) {
                if (processed++ < cursor) continue;
                processObjective(campaign, objective);
                if (processed - cursor >= maxObjectives) {
                    cursor = processed;
                    return;
                }
            }
        }
        cursor = 0;
    }

    private void processObjective(MilitaryCampaign campaign, WarObjective objective) {
        World world = Bukkit.getWorld(objective.getWorld());
        if (world == null) return;
        Location center = new Location(world, objective.getX(), objective.getY(), objective.getZ());
        double radius = objective.getRadius();
        double radiusSquared = radius * radius;

        Map<UUID, NpcProfile> loadedProfiles = new HashMap<>();
        int attackerCount = 0;
        int defenderCount = 0;
        for (NpcProfile profile : npcs.all()) {
            if (profile.getEntityId() == null || !campaign.isParticipant(profile.getFaction())) continue;
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()
                    || living.getWorld() != world) continue;
            if (living.getLocation().distanceSquared(center) > radiusSquared) continue;
            loadedProfiles.put(entity.getUniqueId(), profile);
            if (profile.getFaction().equalsIgnoreCase(campaign.getAttackingFaction())) attackerCount++;
            else if (profile.getFaction().equalsIgnoreCase(campaign.getDefendingFaction())) defenderCount++;
        }

        defendWithGarrison(objective, center, radius, loadedProfiles);

        String key = campaign.getId() + ":" + objective.getId();
        if (attackerCount > 0 && defenderCount == 0) {
            captureAfterHold(key, campaign, objective, campaign.getAttackingFaction());
        } else if (defenderCount > 0 && attackerCount == 0) {
            captureAfterHold(key, campaign, objective, campaign.getDefendingFaction());
        } else {
            uncontestedSince.remove(key);
        }
    }

    private void captureAfterHold(String key, MilitaryCampaign campaign, WarObjective objective, String faction) {
        if (objective.getControlledBy().equalsIgnoreCase(faction)) {
            uncontestedSince.remove(key);
            return;
        }
        long now = System.currentTimeMillis();
        long since = uncontestedSince.computeIfAbsent(key, ignored -> now);
        long holdMillis = Math.max(5L, plugin.getConfig().getLong("territory-ai.capture-seconds", 20L)) * 1000L;
        if (now - since < holdMillis) return;
        if (campaigns.setController(campaign.getId(), objective.getId(), faction)) {
            try {
                campaigns.save();
                plugin.getLogger().info("Objetivo territorial " + objective.getName() + " capturado por " + faction);
            } catch (Exception ex) {
                plugin.getLogger().severe("No se pudo guardar la captura territorial: " + ex.getMessage());
            }
        }
        uncontestedSince.remove(key);
    }

    private void defendWithGarrison(WarObjective objective, Location center, double radius,
                                    Map<UUID, NpcProfile> loadedProfiles) {
        UUID unitId = objective.getGarrisonUnitId();
        if (unitId == null) return;
        MilitaryUnit unit = military.find(unitId).orElse(null);
        if (unit == null) return;

        int index = 0;
        for (UUID memberId : military.allMembers(unitId)) {
            NpcProfile profile = npcs.find(memberId).orElse(null);
            if (profile == null || profile.getEntityId() == null) continue;
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof Mob guard) || !guard.isValid() || guard.isDead()
                    || guard.getWorld() != center.getWorld()) continue;

            NpcProfile targetProfile = nearestEnemy(profile, guard, radius);
            if (targetProfile != null) {
                Entity targetEntity = entities.findEntity(targetProfile).orElse(null);
                if (targetEntity instanceof LivingEntity target && target.isValid() && !target.isDead()) {
                    double distance = guard.getLocation().distanceSquared(target.getLocation());
                    if (distance > 2.8 * 2.8) {
                        guard.getPathfinder().moveTo(target.getLocation(), 1.05);
                    } else {
                        guard.getPathfinder().stopPathfinding();
                        target.damage(3.0, guard);
                    }
                    continue;
                }
            }

            Location post = guardPost(center, radius, index++);
            if (guard.getLocation().distanceSquared(post) > 3.0 * 3.0) {
                guard.getPathfinder().moveTo(post, 0.9);
            } else {
                guard.getPathfinder().stopPathfinding();
            }
        }
    }

    private NpcProfile nearestEnemy(NpcProfile guardProfile, Mob guard, double territoryRadius) {
        NpcProfile nearest = null;
        double best = Math.min(territoryRadius * territoryRadius, 18.0 * 18.0);
        Location origin = guard.getLocation();
        for (NpcProfile candidate : npcs.all()) {
            if (candidate.getId().equals(guardProfile.getId())
                    || candidate.getFaction().equalsIgnoreCase(guardProfile.getFaction())
                    || candidate.getFaction().equalsIgnoreCase("NINGUNA")
                    || candidate.getEntityId() == null) continue;
            Entity entity = entities.findEntity(candidate).orElse(null);
            if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()
                    || living.getWorld() != guard.getWorld()) continue;
            double distance = origin.distanceSquared(living.getLocation());
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private Location guardPost(Location center, double territoryRadius, int index) {
        int slot = index % 8;
        double angle = (Math.PI * 2.0 * slot) / 8.0;
        double ring = Math.min(territoryRadius * 0.55, 10.0 + (index / 8) * 3.0);
        Vector offset = new Vector(Math.cos(angle) * ring, 0, Math.sin(angle) * ring);
        Location post = center.clone().add(offset);
        post.setY(center.getWorld().getHighestBlockYAt(post) + 1.0);
        return post;
    }
}
