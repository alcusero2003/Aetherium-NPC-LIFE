package com.aetherium.npc.storage;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.Profession;
import com.aetherium.npc.model.NpcOrderType;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class NpcRepository {
    private final AetheriumNpcPlugin plugin;
    private final Map<UUID, NpcProfile> profiles = new LinkedHashMap<>();
    private final File folder;

    public NpcRepository(AetheriumNpcPlugin plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "npcs");
    }

    public void load() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        }
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return;

        for (File file : files) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            try {
                UUID id = UUID.fromString(yaml.getString("id", file.getName().replace(".yml", "")));
                Profession profession = Profession.parse(yaml.getString("profession", "NONE"))
                        .orElse(Profession.NONE);
                NpcProfile profile = new NpcProfile(id, yaml.getString("name", "NPC"), profession);
                profile.setProfessionalRank(yaml.getString("professional-rank", "APRENDIZ"));
                profile.setMilitaryRank(yaml.getString("military-rank", "SIN_RANGO"));
                profile.setQualityRank(yaml.getString("quality-rank", "F"));
                profile.setSocialStatus(yaml.getString("social-status", "LIBRE"));
                profile.setFaction(yaml.getString("faction", "NINGUNA"));
                profile.setUnit(yaml.getString("unit", "NINGUNA"));
                String owner = yaml.getString("owner-id");
                if (owner != null && !owner.isBlank()) profile.setOwnerId(UUID.fromString(owner));
                profile.setLoyalty(yaml.getDouble("loyalty", 50.0));
                profile.setProfessionExperience(yaml.getLong("profession-experience", 0L));
                profile.setMilitaryExperience(yaml.getLong("military-experience", 0L));
                profile.setReleased(yaml.getBoolean("released", true));
                profile.setCreatedAt(yaml.getLong("created-at", System.currentTimeMillis()));
                String entityId = yaml.getString("entity-id");
                if (entityId != null && !entityId.isBlank()) profile.setEntityId(UUID.fromString(entityId));
                profile.setWorldName(yaml.getString("world"));
                profile.setX(yaml.getDouble("x"));
                profile.setY(yaml.getDouble("y"));
                profile.setZ(yaml.getDouble("z"));
                profile.setOrderType(NpcOrderType.valueOf(yaml.getString("order.type", "IDLE")));
                profile.setOrderWorld(yaml.getString("order.world"));
                profile.setOrderX(yaml.getDouble("order.x"));
                profile.setOrderY(yaml.getDouble("order.y"));
                profile.setOrderZ(yaml.getDouble("order.z"));
                profiles.put(id, profile);
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Se omitió el archivo NPC inválido: " + file.getName());
            }
        }
    }

    public void save() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        }
        for (NpcProfile profile : profiles.values()) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("id", profile.getId().toString());
            yaml.set("name", profile.getName());
            yaml.set("profession", profile.getProfession().name());
            yaml.set("professional-rank", profile.getProfessionalRank());
            yaml.set("military-rank", profile.getMilitaryRank());
            yaml.set("quality-rank", profile.getQualityRank());
            yaml.set("social-status", profile.getSocialStatus());
            yaml.set("faction", profile.getFaction());
            yaml.set("unit", profile.getUnit());
            yaml.set("owner-id", profile.getOwnerId() == null ? null : profile.getOwnerId().toString());
            yaml.set("loyalty", profile.getLoyalty());
            yaml.set("profession-experience", profile.getProfessionExperience());
            yaml.set("military-experience", profile.getMilitaryExperience());
            yaml.set("released", profile.isReleased());
            yaml.set("created-at", profile.getCreatedAt());
            yaml.set("entity-id", profile.getEntityId() == null ? null : profile.getEntityId().toString());
            yaml.set("world", profile.getWorldName());
            yaml.set("x", profile.getX());
            yaml.set("y", profile.getY());
            yaml.set("z", profile.getZ());
            yaml.set("order.type", profile.getOrderType().name());
            yaml.set("order.world", profile.getOrderWorld());
            yaml.set("order.x", profile.getOrderX());
            yaml.set("order.y", profile.getOrderY());
            yaml.set("order.z", profile.getOrderZ());
            yaml.save(new File(folder, profile.getId() + ".yml"));
        }
    }

    public void add(NpcProfile profile) {
        profiles.put(profile.getId(), profile);
    }

    public Optional<NpcProfile> find(UUID id) {
        return Optional.ofNullable(profiles.get(id));
    }

    public Collection<NpcProfile> all() {
        return profiles.values();
    }

    public int size() {
        return profiles.size();
    }
}
