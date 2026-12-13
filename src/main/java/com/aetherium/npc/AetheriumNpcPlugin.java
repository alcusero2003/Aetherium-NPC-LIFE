package com.aetherium.npc;

import com.aetherium.npc.command.NpcCommand;
import com.aetherium.npc.service.NpcEntityService;
import com.aetherium.npc.service.NpcProgressionService;
import com.aetherium.npc.service.NpcOrderService;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Objects;

public final class AetheriumNpcPlugin extends JavaPlugin {
    private NpcRepository npcRepository;
    private NpcEntityService npcEntityService;
    private NpcProgressionService progressionService;
    private NpcOrderService orderService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        npcRepository = new NpcRepository(this);
        npcEntityService = new NpcEntityService(this);
        progressionService = new NpcProgressionService();
        orderService = new NpcOrderService(this, npcRepository);
        try {
            npcRepository.load();
        } catch (IOException exception) {
            getLogger().severe("No se pudieron cargar los datos NPC: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Objects.requireNonNull(getCommand("aenpc")).setExecutor(
                new NpcCommand(this, npcRepository, npcEntityService, progressionService, orderService));
        orderService.start();
        getLogger().info("AETHERIUM NPC LIFE v" + getPluginMeta().getVersion()
                + " habilitado. Perfiles: " + npcRepository.size());
    }

    @Override
    public void onDisable() {
        if (orderService != null) orderService.stop();
        if (npcRepository != null) {
            try {
                npcRepository.save();
            } catch (IOException exception) {
                getLogger().severe("No se pudieron guardar los datos NPC: " + exception.getMessage());
            }
        }
    }

    public NpcRepository getNpcRepository() { return npcRepository; }
    public NpcEntityService getNpcEntityService() { return npcEntityService; }
}
