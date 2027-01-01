package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.UUID;

/** Amistad de cada jugador con cada NPC (0 a 100), guardada en amistad.yml. */
final class NpcFriendship {
    static final int FRIEND = 50;

    private final AetheriumNpcPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    NpcFriendship(AetheriumNpcPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "amistad.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    int points(UUID player, UUID npc) {
        return Math.max(0, Math.min(100, data.getInt(path(player, npc) + ".puntos", 0)));
    }

    static String level(int points) {
        if (points >= 80) return "Inseparables";
        if (points >= FRIEND) return "Amigos";
        if (points >= 20) return "Conocidos";
        return "Desconocidos";
    }

    /** La primera charla de cada día suma un punto. */
    void talked(UUID player, UUID npc) {
        String today = LocalDate.now().toString();
        String key = path(player, npc) + ".ultima-charla";
        if (today.equals(data.getString(key))) return;
        data.set(key, today);
        add(player, npc, 1);
    }

    /** Minutos que faltan para poder regalar otra vez; 0 si ya se puede. */
    long giftWait(UUID player, UUID npc, int minutes) {
        long last = data.getLong(path(player, npc) + ".ultimo-regalo", 0L);
        long left = last + minutes * 60_000L - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 59_999L) / 60_000L;
    }

    void gift(UUID player, UUID npc, int value) {
        data.set(path(player, npc) + ".ultimo-regalo", System.currentTimeMillis());
        add(player, npc, value);
    }

    private void add(UUID player, UUID npc, int value) {
        data.set(path(player, npc) + ".puntos", Math.min(100, points(player, npc) + value));
        try {
            data.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo guardar amistad.yml: " + exception.getMessage());
        }
    }

    private static String path(UUID player, UUID npc) {
        return npc + "." + player;
    }
}
