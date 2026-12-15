package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ElyndraNpcService implements Listener {
    private static final String ELYNDRA_ID = "elyndra_first_existence";
    private final AetheriumNpcPlugin plugin;
    private final NamespacedKey identityKey;
    private final File file;
    private final Map<UUID, Integer> dialoguePages = new HashMap<>();
    private YamlConfiguration data;

    public ElyndraNpcService(AetheriumNpcPlugin plugin) {
        this.plugin = plugin;
        this.identityKey = new NamespacedKey(plugin, "unique_npc_identity");
        this.file = new File(plugin.getDataFolder(), "elyndra.yml");
        File legacyFile = new File(plugin.getDataFolder(), "architect.yml");
        this.data = YamlConfiguration.loadConfiguration(file.exists() ? file : legacyFile);
        if (!file.exists() && legacyFile.exists()) {
            save();
            plugin.getLogger().info("Se migró la ubicación del antiguo NPC a Elyndra.");
        }
    }

    public boolean isConfigured() {
        return data.getBoolean("enabled", false);
    }

    public boolean createAt(Location location) {
        if (location.getWorld() == null) return false;
        removeEntity();
        data.set("enabled", true);
        data.set("location.world", location.getWorld().getName());
        data.set("location.x", location.getX());
        data.set("location.y", location.getY());
        data.set("location.z", location.getZ());
        data.set("location.yaw", location.getYaw());
        data.set("location.pitch", location.getPitch());
        return spawnAndSave();
    }

    public boolean spawnConfigured() {
        if (!isConfigured()) return false;
        String worldName = data.getString("location.world");
        World world = worldName == null ? null : Bukkit.getWorld(worldName);
        if (world == null) return false;

        String storedId = data.getString("entity-id");
        if (storedId != null) {
            try {
                Entity existing = Bukkit.getEntity(UUID.fromString(storedId));
                if (existing instanceof Villager villager && !villager.isDead()) {
                    markIdentity(villager);
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
                // A corrupt or stale entity UUID is replaced below.
            }
        }
        Location location = new Location(world,
                data.getDouble("location.x"), data.getDouble("location.y"),
                data.getDouble("location.z"), (float) data.getDouble("location.yaw"),
                (float) data.getDouble("location.pitch"));
        return spawnAt(location);
    }

    private boolean spawnAndSave() {
        String worldName = data.getString("location.world");
        World world = worldName == null ? null : Bukkit.getWorld(worldName);
        if (world == null) return false;
        Location location = new Location(world, data.getDouble("location.x"),
                data.getDouble("location.y"), data.getDouble("location.z"),
                (float) data.getDouble("location.yaw"), (float) data.getDouble("location.pitch"));
        return spawnAt(location);
    }

    private boolean spawnAt(Location location) {
        if (location.getWorld() == null) return false;
        Villager villager = location.getWorld().spawn(location, Villager.class, npc -> {
            npc.setCustomName(ChatColor.LIGHT_PURPLE + "✦ " + ChatColor.WHITE
                    + "Elyndra" + ChatColor.LIGHT_PURPLE + " ✦");
            npc.setCustomNameVisible(true);
            npc.setPersistent(true);
            npc.setRemoveWhenFarAway(false);
            npc.setInvulnerable(true);
            npc.setSilent(true);
            npc.setAI(false);
            npc.setAware(false);
            npc.setCollidable(false);
            npc.setCanPickupItems(false);
            npc.setProfession(Villager.Profession.LIBRARIAN);
            npc.setVillagerLevel(5);
            npc.setVillagerExperience(0);
            markIdentity(npc);
        });
        data.set("entity-id", villager.getUniqueId().toString());
        save();
        return true;
    }

    private void markIdentity(Villager villager) {
        villager.getPersistentDataContainer().set(identityKey, PersistentDataType.STRING, ELYNDRA_ID);
        villager.setCustomName(ChatColor.LIGHT_PURPLE + "✦ " + ChatColor.WHITE
                + "Elyndra" + ChatColor.LIGHT_PURPLE + " ✦");
        villager.setCustomNameVisible(true);
        villager.setPersistent(true);
        villager.setRemoveWhenFarAway(false);
        villager.setInvulnerable(true);
        villager.setSilent(true);
        villager.setAI(false);
        villager.setAware(false);
        villager.setCollidable(false);
        villager.setCanPickupItems(false);
    }

    public boolean remove() {
        boolean existed = removeEntity();
        data.set("enabled", false);
        data.set("entity-id", null);
        save();
        return existed;
    }

    private boolean removeEntity() {
        String storedId = data.getString("entity-id");
        if (storedId == null) return false;
        try {
            Entity entity = Bukkit.getEntity(UUID.fromString(storedId));
            if (entity != null) {
                entity.remove();
                return true;
            }
        } catch (IllegalArgumentException ignored) {
            // Stale UUID; clear it when saving.
        }
        return false;
    }

    public String status() {
        if (!isConfigured()) return ChatColor.YELLOW + "Elyndra todavía no está configurada.";
        return ChatColor.GREEN + "Elyndra está configurada en "
                + data.getString("location.world") + " "
                + String.format("%.1f %.1f %.1f", data.getDouble("location.x"),
                data.getDouble("location.y"), data.getDouble("location.z"))
                + ". Entidad: " + (Bukkit.getEntity(parseEntityId()) == null ? "pendiente de generar" : "activa");
    }

    private UUID parseEntityId() {
        try {
            String id = data.getString("entity-id");
            return id == null ? new UUID(0L, 0L) : UUID.fromString(id);
        } catch (IllegalArgumentException ex) {
            return new UUID(0L, 0L);
        }
    }

    @EventHandler
    public void onElyndraInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager villager)) return;
        if (!ELYNDRA_ID.equals(villager.getPersistentDataContainer()
                .get(identityKey, PersistentDataType.STRING))) return;
        event.setCancelled(true);
        showDialogue(event.getPlayer());
    }

    private void showDialogue(Player player) {
        int page = dialoguePages.getOrDefault(player.getUniqueId(), 0);
        player.sendMessage("");
        player.sendMessage(ChatColor.DARK_PURPLE + "✦━━━━━━━━ " + ChatColor.LIGHT_PURPLE
                + "ELYNDRA, LA PRIMERA EXISTENCIA" + ChatColor.DARK_PURPLE + " ━━━━━━━━✦");
        switch (page) {
            case 0 -> {
                player.sendMessage(ChatColor.WHITE + "Bienvenido, viajero. Has llegado a AETHERIUM.");
                player.sendMessage(ChatColor.GRAY + "Soy Elyndra, la Primera Existencia y Santa del Arquitecto.");
                player.sendMessage(ChatColor.YELLOW + "Estoy aquí para guiarte y transmitir la voluntad de mi creador.");
            }
            case 1 -> {
                player.sendMessage(ChatColor.WHITE + "Antes de los dioses, demonios y mundos, solo existía el Arquitecto.");
                player.sendMessage(ChatColor.GRAY + "Él me concedió la primera conciencia y contemplé el inicio de AETHERIUM.");
                player.sendMessage(ChatColor.YELLOW + "Soy su servidora, nunca su igual.");
            }
            case 2 -> {
                player.sendMessage(ChatColor.WHITE + "El Arquitecto no ha escrito tu destino.");
                player.sendMessage(ChatColor.WHITE + "Podrás ser aventurero, gobernante, mercader, campesino o villano.");
                player.sendMessage(ChatColor.GRAY + "Tus decisiones darán forma a tu propia leyenda.");
            }
            case 3 -> {
                player.sendMessage(ChatColor.WHITE + "Explora los caminos que conducen a los mundos Celestial y Dracónico.");
                player.sendMessage(ChatColor.GRAY + "Descubre sus secretos y decide qué lugar ocuparás.");
            }
            default -> {
                player.sendMessage(ChatColor.LIGHT_PURPLE + "Recuerda las palabras del Arquitecto:");
                player.sendMessage(ChatColor.GOLD + "«El mundo decidirá qué hacer contigo».");
                player.sendMessage(ChatColor.GRAY + "Camina bajo su creación. Yo velaré por este santuario.");
            }
        }
        player.sendMessage(ChatColor.DARK_PURPLE + "✦━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━✦");
        dialoguePages.put(player.getUniqueId(), (page + 1) % 5);
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException exception) {
            plugin.getLogger().severe("No se pudo guardar elyndra.yml: " + exception.getMessage());
        }
    }
}
