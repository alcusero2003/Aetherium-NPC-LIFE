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

import java.io.IOException;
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

    private void saveCampaignsSafely() {
        try {
            campaigns.save();
        } catch (IOException exception) {
            plugin.getLogger().severe("No se pudieron guardar los cambios territoriales: " + exception.getMessage());
        }
    }

    private void processObjective(MilitaryCampaign campaign, WarObjective objective) {
        World world = Bukkit.getWorld(objective.getWorld());
        if (world == null) return;
        Location center = new Location(world, objective.getX(), objective.getY(), objective.getZ());
        double radius = objective.getRadius();
        int attackers = 0;
        int defenders = 0;
        for (NpcProfile profile : npcs.all()) {
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof LivingEntity living) || !entity.getWorld().equals(world)) continue;
            if (living.getLocation().distanceSquared(center) > radius * radius) continue;
            if (profile.getFaction().equalsIgnoreCase(campaign.getAttackingFaction())) attackers++;
            else if (profile.getFaction().equalsIgnoreCase(campaign.getDefendingFaction())) defenders++;
        }

        if (attackers > 0 && defenders == 0) {
            long now = System.currentTimeMillis();
            String key = campaign.getId() + ":" + objective.getId();
            long since = uncontestedSince.computeIfAbsent(key, ignored -> now);
            long captureMillis = Math.max(1L, plugin.getConfig().getLong("territory-ai.capture-seconds", 20L)) * 1000L;
            if (now - since >= captureMillis && !campaign.getAttackingFaction().equalsIgnoreCase(objective.getControlledBy())) {
                campaigns.setController(campaign.getId(), objective.getId(), campaign.getAttackingFaction());
                saveCampaignsSafely();
                uncontestedSince.remove(key);
            }
        } else if (defenders > 0 && attackers == 0) {
            long now = System.currentTimeMillis();
            String key = campaign.getId() + ":" + objective.getId();
            long since = uncontestedSince.computeIfAbsent(key, ignored -> now);
            long captureMillis = Math.max(1L, plugin.getConfig().getLong("territory-ai.capture-seconds", 20L)) * 1000L;
            if (now - since >= captureMillis && !campaign.getDefendingFaction().equalsIgnoreCase(objective.getControlledBy())) {
                campaigns.setController(campaign.getId(), objective.getId(), campaign.getDefendingFaction());
                saveCampaignsSafely();
                uncontestedSince.remove(key);
            }
        } else {
            uncontestedSince.remove(campaign.getId() + ":" + objective.getId());
        }

        UUID garrisonId = objective.getGarrisonUnitId();
        if (garrisonId == null) return;
        MilitaryUnit garrison = military.find(garrisonId).orElse(null);
        if (garrison == null) return;
        defendGarrison(garrison, center, radius, campaign);
    }

    private void defendGarrison(MilitaryUnit unit, Location center, double radius, MilitaryCampaign campaign) {
        int index = 0;
        int size = Math.max(1, unit.getMembers().size());
        for (UUID npcId : unit.getMembers()) {
            NpcProfile profile = npcs.find(npcId).orElse(null);
            if (profile == null || !profile.getFaction().equalsIgnoreCase(campaign.getDefendingFaction())) continue;
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof Mob mob)) continue;
            LivingEntity enemy = nearestEnemy(mob, campaign, radius + 24.0);
            if (enemy != null) {
                mob.getPathfinder().moveTo(enemy, 1.15);
                if (mob.getLocation().distanceSquared(enemy.getLocation()) <= 3.5 * 3.5) mob.attack(enemy);
            } else {
                double angle = (Math.PI * 2.0 * index) / size;
                double ring = Math.min( Math.max(4.0, radius * 0.55), 18.0);
                Location post = center.clone().add(Math.cos(angle) * ring, 0, Math.sin(angle) * ring);
                post.setY(center.getWorld().getHighestBlockYAt(post) + 1);
                if (mob.getLocation().distanceSquared(post) > 2.25) mob.getPathfinder().moveTo(post, 0.9);
                else mob.getPathfinder().stopPathfinding();
            }
            index++;
        }
    }

    private LivingEntity nearestEnemy(Mob mob, MilitaryCampaign campaign, double range) {
        double best = range * range;
        LivingEntity selected = null;
        for (NpcProfile profile : npcs.all()) {
            if (!profile.getFaction().equalsIgnoreCase(campaign.getAttackingFaction())) continue;
            Entity entity = entities.findEntity(profile).orElse(null);
            if (!(entity instanceof LivingEntity living) || living.equals(mob) || !living.getWorld().equals(mob.getWorld())) continue;
            double distance = living.getLocation().distanceSquared(mob.getLocation());
            if (distance < best) {
                best = distance;
                selected = living;
            }
        }
        return selected;
    }
}
