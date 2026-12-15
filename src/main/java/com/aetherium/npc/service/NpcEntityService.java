package com.aetherium.npc.service;

import com.aetherium.npc.model.NpcProfile;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.SkinTrait;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

import java.util.Optional;
import java.util.UUID;

/**
 * Materializa los NPC normales como aldeanos y los personajes especiales como NPC de jugador
 * administrados por Citizens. El UUID del perfil AETHERIUM guarda el UUID estable del NPC.
 */
public final class NpcEntityService {
    private static final String AELYRA_NAME = "Aelyra";

    private final Plugin plugin;
    private final NamespacedKey profileKey;

    public NpcEntityService(Plugin plugin) {
        this.plugin = plugin;
        this.profileKey = new NamespacedKey(plugin, "aetherium_npc_profile");
    }

    public Optional<Entity> spawn(NpcProfile profile, Location location) {
        if (location.getWorld() == null) return Optional.empty();

        if (isAelyra(profile)) {
            if (!citizensEnabled()) {
                plugin.getLogger().severe("Aelyra necesita Citizens instalado y habilitado para aparecer como personaje de jugador.");
                return Optional.empty();
            }

            NPC npc = CitizensAPI.getNPCRegistry().createNPC(EntityType.PLAYER, profile.getName());
            applyAelyraSkin(npc);
            if (!npc.spawn(location)) {
                CitizensAPI.getNPCRegistry().deregister(npc);
                return Optional.empty();
            }

            profile.setEntityId(npc.getUniqueId());
            profile.setWorldName(location.getWorld().getName());
            profile.setX(location.getX());
            profile.setY(location.getY());
            profile.setZ(location.getZ());
            CitizensAPI.getNPCRegistry().saveToStore();
            return Optional.ofNullable(npc.getEntity());
        }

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

    private void applyAelyraSkin(NPC npc) {
        SkinTrait skin = npc.getOrAddTrait(SkinTrait.class);
        skin.setFetchDefaultSkin(false);
        skin.setShouldUpdateSkins(false);

        String texture = plugin.getConfig().getString("aelyra.skin.texture", "").trim();
        String signature = plugin.getConfig().getString("aelyra.skin.signature", "").trim();
        String sourcePlayer = plugin.getConfig().getString("aelyra.skin.source-player-name", "").trim();

        if (!texture.isEmpty() && !signature.isEmpty()) {
            skin.setSkinPersistent("Aelyra", signature, texture);
        } else if (!sourcePlayer.isEmpty()) {
            skin.setSkinName(sourcePlayer, true);
        } else {
            plugin.getLogger().warning("Aelyra ya usa modelo de jugador, pero falta configurar su textura firmada en aelyra.skin o un source-player-name.");
        }
    }

    public Optional<Entity> findEntity(NpcProfile profile) {
        if (profile.getEntityId() == null) return Optional.empty();

        if (isAelyra(profile) && citizensEnabled()) {
            NPC npc = CitizensAPI.getNPCRegistry().getByUniqueIdGlobal(profile.getEntityId());
            if (npc != null && npc.isSpawned() && npc.getEntity() != null) {
                return Optional.of(npc.getEntity());
            }
        }

        for (var world : plugin.getServer().getWorlds()) {
            Entity entity = world.getEntity(profile.getEntityId());
            if (entity != null && !entity.isDead()) return Optional.of(entity);
        }
        return Optional.empty();
    }

    public boolean remove(NpcProfile profile) {
        if (profile.getEntityId() == null) return false;

        if (isAelyra(profile) && citizensEnabled()) {
            NPC npc = CitizensAPI.getNPCRegistry().getByUniqueIdGlobal(profile.getEntityId());
            if (npc != null) {
                npc.getOwningRegistry().deregister(npc);
                CitizensAPI.getNPCRegistry().saveToStore();
                profile.setEntityId(null);
                return true;
            }
        }

        Optional<Entity> entity = findEntity(profile);
        entity.ifPresent(Entity::remove);
        profile.setEntityId(null);
        return entity.isPresent();
    }

    private boolean isAelyra(NpcProfile profile) {
        return AELYRA_NAME.equalsIgnoreCase(profile.getName());
    }

    private boolean citizensEnabled() {
        var citizens = plugin.getServer().getPluginManager().getPlugin("Citizens");
        return citizens != null && citizens.isEnabled();
    }
}
