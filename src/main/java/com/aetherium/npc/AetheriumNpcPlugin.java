package com.aetherium.npc;

import com.aetherium.npc.command.NpcCommand;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Objects;

public final class AetheriumNpcPlugin extends JavaPlugin {
    private NpcRepository npcRepository;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.npcRepository = new NpcRepository(this);
        try {
            npcRepository.load();
        } catch (IOException exception) {
            getLogger().severe("No se pudieron cargar los datos NPC: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        Objects.requireNonNull(getCommand("aenpc")).setExecutor(new NpcCommand(this, npcRepository));
        getLogger().info("AETHERIUM NPC LIFE v" + getPluginMeta().getVersion() + " habilitado. NPC cargados: "
                + npcRepository.size());
    }

    @Override
    public void onDisable() {
        if (npcRepository != null) {
            try {
                npcRepository.save();
            } catch (IOException exception) {
                getLogger().severe("No se pudieron guardar los datos NPC: " + exception.getMessage());
            }
        }
    }

    public NpcRepository getNpcRepository() {
        return npcRepository;
    }
}
