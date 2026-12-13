package com.aetherium.npc;

import com.aetherium.npc.command.NpcCommand;
import com.aetherium.npc.service.MilitaryUnitService;
import com.aetherium.npc.service.NpcEntityService;
import com.aetherium.npc.service.NpcProgressionService;
import com.aetherium.npc.service.NpcOrderService;
import com.aetherium.npc.storage.MilitaryUnitRepository;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.IOException;
import java.util.Objects;

public final class AetheriumNpcPlugin extends JavaPlugin {
    private NpcRepository npcRepository;
    private MilitaryUnitRepository militaryUnitRepository;
    private NpcEntityService npcEntityService;
    private NpcProgressionService progressionService;
    private NpcOrderService orderService;
    private MilitaryUnitService militaryUnitService;

    @Override public void onEnable() {
        saveDefaultConfig();
        npcRepository = new NpcRepository(this);
        militaryUnitRepository = new MilitaryUnitRepository(this);
        npcEntityService = new NpcEntityService(this);
        progressionService = new NpcProgressionService();
        orderService = new NpcOrderService(this, npcRepository);
        try {
            npcRepository.load();
            militaryUnitRepository.load();
        } catch (IOException exception) {
            getLogger().severe("No se pudieron cargar los datos NPC/militares: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        militaryUnitService = new MilitaryUnitService(militaryUnitRepository, npcRepository, orderService);
        Objects.requireNonNull(getCommand("aenpc")).setExecutor(
                new NpcCommand(this, npcRepository, npcEntityService, progressionService, orderService, militaryUnitService));
        orderService.start();
        getLogger().info("AETHERIUM NPC LIFE v" + getPluginMeta().getVersion()
                + " habilitado. Perfiles: " + npcRepository.size()
                + " | unidades militares: " + militaryUnitRepository.all().size());
    }

    @Override public void onDisable() {
        if (orderService != null) orderService.stop();
        try {
            if (npcRepository != null) npcRepository.save();
            if (militaryUnitRepository != null) militaryUnitRepository.save();
        } catch (IOException exception) {
            getLogger().severe("No se pudieron guardar los datos NPC/militares: " + exception.getMessage());
        }
    }
    public NpcRepository getNpcRepository() { return npcRepository; }
    public NpcEntityService getNpcEntityService() { return npcEntityService; }
}
