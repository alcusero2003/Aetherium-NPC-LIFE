package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.PlayerMemory;
import com.aetherium.npc.storage.PlayerMemoryRepository;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;

import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

public final class AelyraInteractionListener implements Listener {
    private final AetheriumNpcPlugin plugin;
    private final PlayerMemoryRepository memories;
    private final NamespacedKey npcProfileKey;
    private final String creatorName;
    private final String aelyraName;

    public AelyraInteractionListener(AetheriumNpcPlugin plugin, PlayerMemoryRepository memories) {
        this.plugin = plugin;
        this.memories = memories;
        this.npcProfileKey = new NamespacedKey(plugin, "aetherium_npc_profile");
        this.creatorName = plugin.getConfig().getString("aelyra.creator-name", "aevian")
                .toLowerCase(Locale.ROOT);
        this.aelyraName = plugin.getConfig().getString("aelyra.npc-name", "Aelyra")
                .toLowerCase(Locale.ROOT);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        PlayerMemory memory = memories.getOrCreate(player.getUniqueId(), player.getName());
        boolean returning = memory.getVisits() > 0;
        memory.recordVisit(player.getName(), System.currentTimeMillis());
        saveSafely();

        if (player.getName().equalsIgnoreCase(creatorName)) {
            player.sendMessage("§6✦ Aelyra §7ha reconocido la presencia de su creador.");
        } else if (returning) {
            player.sendMessage("§d✦ Aelyra §7recuerda tu regreso a Aetherium, §f" + player.getName() + "§7.");
        } else {
            player.sendMessage("§d✦ Aelyra §7te da la bienvenida por primera vez a Aetherium, §f" + player.getName() + "§7.");
        }
    }

    @EventHandler
    public void onNpcInteract(PlayerInteractEntityEvent event) {
        Entity clicked = event.getRightClicked();
        String profileId = clicked.getPersistentDataContainer()
                .get(npcProfileKey, PersistentDataType.STRING);
        if (profileId == null) return;

        NpcProfile profile;
        try {
            UUID id = UUID.fromString(profileId);
            profile = plugin.getNpcRepository().find(id).orElse(null);
        } catch (IllegalArgumentException exception) {
            return;
        }
        if (profile == null || !profile.getName().toLowerCase(Locale.ROOT).equals(aelyraName)) return;

        Player player = event.getPlayer();
        PlayerMemory memory = memories.getOrCreate(player.getUniqueId(), player.getName());
        memory.recordAelyraInteraction(player.getName(), System.currentTimeMillis());
        saveSafely();

        player.sendMessage(" ");
        if (player.getName().equalsIgnoreCase(creatorName)) {
            player.sendMessage("§6✦ Aelyra §f— Mi creador... qué alegría tenerte aquí.");
            player.sendMessage("§7He estado cuidando de Aetherium y de sus habitantes.");
        } else if (memory.getAelyraInteractions() == 1) {
            player.sendMessage("§d✦ Aelyra §f— ¡Hola, " + player.getName() + "! Soy Aelyra, guardiana de Aetherium.");
            player.sendMessage("§7Es un placer conocerte. ¿Es tu primera visita a nuestro mundo?");
        } else {
            player.sendMessage("§d✦ Aelyra §f— Me alegra volver a verte, " + player.getName() + ".");
            player.sendMessage("§7Cuéntame, ¿cómo te ha ido desde nuestro último encuentro?");
        }
        player.sendMessage("§8[La conversación avanzada y las respuestas dinámicas se añadirán en una siguiente etapa.]");
        player.sendMessage(" ");
    }

    private void saveSafely() {
        try {
            memories.save();
        } catch (IOException exception) {
            plugin.getLogger().severe("No se pudo guardar la memoria de jugadores: " + exception.getMessage());
        }
    }
}
