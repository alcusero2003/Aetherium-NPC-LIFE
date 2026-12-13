package com.aetherium.npc.storage;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.CampaignStatus;
import com.aetherium.npc.model.MilitaryCampaign;
import com.aetherium.npc.model.WarObjective;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class MilitaryCampaignRepository {
    private final AetheriumNpcPlugin plugin;
    private final File folder;
    private final Map<UUID, MilitaryCampaign> campaigns = new LinkedHashMap<>();

    public MilitaryCampaignRepository(AetheriumNpcPlugin plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "military-campaigns");
    }

    public void load() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return;
        for (File file : files) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            try {
                UUID id = UUID.fromString(y.getString("id", file.getName().replace(".yml", "")));
                MilitaryCampaign campaign = new MilitaryCampaign(id, y.getString("name", "Campaña"),
                        y.getString("attacking-faction", "Desconocida"),
                        y.getString("defending-faction", "Desconocida"));
                campaign.setStatus(CampaignStatus.valueOf(y.getString("status", "ACTIVE")));
                for (Map<?, ?> row : y.getMapList("objectives")) {
                    Object oid = row.get("id"), name = row.get("name"), world = row.get("world");
                    Object x = row.get("x"), z = row.get("z"), yy = row.get("y"), owner = row.get("controlled-by");
                    if (oid instanceof String objectiveId && name instanceof String objectiveName
                            && world instanceof String worldName && x instanceof Number nx
                            && yy instanceof Number ny && z instanceof Number nz) {
                        WarObjective objective = new WarObjective(objectiveId, objectiveName, worldName,
                                nx.doubleValue(), ny.doubleValue(), nz.doubleValue(),
                                owner instanceof String faction ? faction : "");
                        Object radius = row.get("radius");
                        if (radius instanceof Number number) objective.setRadius(number.doubleValue());
                        Object garrison = row.get("garrison-unit");
                        if (garrison instanceof String unitId) {
                            try { objective.setGarrisonUnitId(UUID.fromString(unitId)); }
                            catch (IllegalArgumentException ignored) { plugin.getLogger().warning("Guarnición inválida en objetivo " + objectiveId); }
                        }
                        campaign.addObjective(objective);
                    }
                }
                campaigns.put(id, campaign);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Se omitió una campaña militar inválida: " + file.getName());
            }
        }
    }

    public void save() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        for (MilitaryCampaign campaign : campaigns.values()) {
            YamlConfiguration y = new YamlConfiguration();
            y.set("id", campaign.getId().toString());
            y.set("name", campaign.getName());
            y.set("attacking-faction", campaign.getAttackingFaction());
            y.set("defending-faction", campaign.getDefendingFaction());
            y.set("status", campaign.getStatus().name());
            java.util.List<Map<String, Object>> rows = new java.util.ArrayList<>();
            for (WarObjective objective : campaign.getObjectives()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", objective.getId());
                row.put("name", objective.getName());
                row.put("world", objective.getWorld());
                row.put("x", objective.getX());
                row.put("y", objective.getY());
                row.put("z", objective.getZ());
                row.put("controlled-by", objective.getControlledBy());
                row.put("radius", objective.getRadius());
                row.put("garrison-unit", objective.getGarrisonUnitId() == null ? null : objective.getGarrisonUnitId().toString());
                rows.add(row);
            }
            y.set("objectives", rows);
            y.save(new File(folder, campaign.getId() + ".yml"));
        }
    }

    public void add(MilitaryCampaign campaign) { campaigns.put(campaign.getId(), campaign); }
    public Optional<MilitaryCampaign> find(UUID id) { return Optional.ofNullable(campaigns.get(id)); }
    public Collection<MilitaryCampaign> all() { return campaigns.values(); }
}
