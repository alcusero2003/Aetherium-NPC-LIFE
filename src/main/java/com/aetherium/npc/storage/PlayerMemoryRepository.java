package com.aetherium.npc.storage;

import com.aetherium.npc.model.PlayerMemory;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class PlayerMemoryRepository {
    private final File folder;
    private final Map<UUID, PlayerMemory> memories = new HashMap<>();

    public PlayerMemoryRepository(JavaPlugin plugin) {
        this.folder = new File(plugin.getDataFolder(), "players");
    }

    public void load() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        }
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return;
        for (File file : files) {
            try {
                UUID id = UUID.fromString(file.getName().replace(".yml", ""));
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                long first = yaml.getLong("first-seen", System.currentTimeMillis());
                PlayerMemory memory = new PlayerMemory(id, yaml.getString("last-known-name", "Jugador"), first);
                memory.restore(first, yaml.getLong("last-seen", first),
                        yaml.getLong("last-aelyra-interaction", 0L),
                        yaml.getInt("visits", 0), yaml.getInt("aelyra-interactions", 0));
                memories.put(id, memory);
            } catch (IllegalArgumentException ignored) {
                // Ignore files whose names are not valid UUIDs.
            }
        }
    }

    public PlayerMemory getOrCreate(UUID id, String name) {
        return memories.computeIfAbsent(id, key -> new PlayerMemory(key, name, System.currentTimeMillis()));
    }

    public Optional<PlayerMemory> find(UUID id) {
        return Optional.ofNullable(memories.get(id));
    }

    public void save() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        }
        for (PlayerMemory memory : memories.values()) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("uuid", memory.getPlayerId().toString());
            yaml.set("last-known-name", memory.getLastKnownName());
            yaml.set("first-seen", memory.getFirstSeen());
            yaml.set("last-seen", memory.getLastSeen());
            yaml.set("last-aelyra-interaction", memory.getLastAelyraInteraction());
            yaml.set("visits", memory.getVisits());
            yaml.set("aelyra-interactions", memory.getAelyraInteractions());
            yaml.save(new File(folder, memory.getPlayerId() + ".yml"));
        }
    }
}
