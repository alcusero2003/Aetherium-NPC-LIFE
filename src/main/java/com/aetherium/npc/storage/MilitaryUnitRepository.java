package com.aetherium.npc.storage;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.MilitaryBattleOrder;
import com.aetherium.npc.model.MilitaryUnit;
import com.aetherium.npc.model.MilitaryUnitType;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class MilitaryUnitRepository {
    private final AetheriumNpcPlugin plugin;
    private final File folder;
    private final Map<UUID, MilitaryUnit> units = new LinkedHashMap<>();

    public MilitaryUnitRepository(AetheriumNpcPlugin plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "military-units");
    }
    public void load() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return;
        for (File file : files) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            try {
                UUID id = UUID.fromString(y.getString("id", file.getName().replace(".yml", "")));
                MilitaryUnitType type = MilitaryUnitType.valueOf(y.getString("type", "SQUAD"));
                String parentText = y.getString("parent-id");
                UUID parent = parentText == null || parentText.isBlank() ? null : UUID.fromString(parentText);
                MilitaryUnit unit = new MilitaryUnit(id, y.getString("name", "Unidad"), type, parent);
                for (String member : y.getStringList("members")) unit.addMember(UUID.fromString(member));
                unit.setBattleFormation(com.aetherium.npc.model.BattleFormation.valueOf(y.getString("battle-formation", "LINE")));
                unit.setBattleOrder(MilitaryBattleOrder.valueOf(y.getString("battle-order", "ASSAULT")));
                unit.setCombatEnabled(y.getBoolean("combat-enabled", false));
                unit.setStrategicAiEnabled(y.getBoolean("strategic-ai-enabled", false));
                String leader = y.getString("leader-id");
                if (leader != null && !leader.isBlank()) unit.setLeaderId(UUID.fromString(leader));
                units.put(id, unit);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Se omitió una unidad militar inválida: " + file.getName());
            }
        }
    }
    public void save() throws IOException {
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("No se pudo crear " + folder.getAbsolutePath());
        for (MilitaryUnit unit : units.values()) {
            YamlConfiguration y = new YamlConfiguration();
            y.set("id", unit.getId().toString());
            y.set("name", unit.getName());
            y.set("type", unit.getType().name());
            y.set("parent-id", unit.getParentId() == null ? null : unit.getParentId().toString());
            y.set("members", unit.getMembers().stream().map(UUID::toString).toList());
            y.set("leader-id", unit.getLeaderId() == null ? null : unit.getLeaderId().toString());
            y.set("battle-formation", unit.getBattleFormation().name());
            y.set("battle-order", unit.getBattleOrder().name());
            y.set("combat-enabled", unit.isCombatEnabled());
            y.set("strategic-ai-enabled", unit.isStrategicAiEnabled());
            y.save(new File(folder, unit.getId() + ".yml"));
        }
    }
    public void add(MilitaryUnit unit) { units.put(unit.getId(), unit); }
    public Optional<MilitaryUnit> find(UUID id) { return Optional.ofNullable(units.get(id)); }
    public Collection<MilitaryUnit> all() { return units.values(); }
}
