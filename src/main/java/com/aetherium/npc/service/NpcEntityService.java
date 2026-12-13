package com.aetherium.npc.service;

import com.aetherium.npc.model.NpcProfile;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

import java.util.Optional;
import java.util.UUID;

public final class NpcEntityService {
    private final Plugin plugin;
    private final NamespacedKey profileKey;

    public NpcEntityService(Plugin plugin) {
        this.plugin = plugin;
        this.profileKey = new NamespacedKey(plugin, "aetherium_npc_profile");
    }

    public Optional<Villager> spawn(NpcProfile profile, Location location) {
        if (location.getWorld() == null) return Optional.empty();
        Villager villager = (Villager) location.getWorld().spawnEntity(location, EntityType.VILLAGER);
        villager.setCustomName(profile.getName());
        villager.setCustomNameVisible(true);
        villager.setPersistent(true);
        villager.setRemoveWhenFarAway(false);
        villager.getPersistentDataContainer().set(profileKey, PersistentDataType.STRING, profile.getId().toString());
        profile.setEntityId(villager.getUniqueId());
        profile.setWorldName(location.getWorld().getName());
        profile.setX(location.getX());
        profile.setY(location.getY());
        profile.setZ(location.getZ());
        return Optional.of(villager);
    }

    public Optional<Entity> findEntity(NpcProfile profile) {
        if (profile.getEntityId() == null) return Optional.empty();
        for (var world : plugin.getServer().getWorlds()) {
            Entity entity = world.getEntity(profile.getEntityId());
            if (entity != null && !entity.isDead()) return Optional.of(entity);
        }
        return Optional.empty();
    }

    public boolean remove(NpcProfile profile) {
        Optional<Entity> entity = findEntity(profile);
        entity.ifPresent(Entity::remove);
        profile.setEntityId(null);
        return entity.isPresent();
    }
}
