package com.aetherium.npc;

import com.aetherium.integration.AetheriumCoreLink;

import com.aetherium.npc.command.NpcCommand;
import com.aetherium.npc.service.AelyraWelcomeService;
import com.aetherium.npc.service.MilitaryUnitService;
import com.aetherium.npc.service.NpcEntityService;
import com.aetherium.npc.service.NpcProgressionService;
import com.aetherium.npc.service.NpcOrderService;
import com.aetherium.npc.storage.MilitaryUnitRepository;
import com.aetherium.npc.storage.MilitaryCampaignRepository;
import com.aetherium.npc.service.MilitaryCampaignService;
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
    private com.aetherium.npc.service.NpcCombatService combatService;
    private MilitaryCampaignRepository campaignRepository;
    private MilitaryCampaignService campaignService;
    private com.aetherium.npc.service.TerritoryAiService territoryAiService;
    private com.aetherium.npc.service.StrategicCommandService strategicCommandService;
    private AelyraWelcomeService aelyraWelcomeService;
    private com.aetherium.npc.service.NpcMerchantService merchantService;
    private AetheriumCoreLink coreLink;
    private com.aetherium.npc.service.NpcDialogueService dialogueService;

    @Override public void onEnable() {
        saveDefaultConfig();
        npcRepository = new NpcRepository(this);
        militaryUnitRepository = new MilitaryUnitRepository(this);
        campaignRepository = new MilitaryCampaignRepository(this);
        npcEntityService = new NpcEntityService(this);
        progressionService = new NpcProgressionService();
        orderService = new NpcOrderService(this, npcRepository);
        try {
            npcRepository.load();
            militaryUnitRepository.load();
            campaignRepository.load();
        } catch (IOException exception) {
            getLogger().severe("No se pudieron cargar los datos NPC/militares: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        militaryUnitService = new MilitaryUnitService(militaryUnitRepository, npcRepository, orderService);
        combatService = new com.aetherium.npc.service.NpcCombatService(this, militaryUnitService, npcRepository, npcEntityService);
        campaignService = new MilitaryCampaignService(campaignRepository);
        territoryAiService = new com.aetherium.npc.service.TerritoryAiService(this, campaignService, militaryUnitService, npcRepository, npcEntityService);
        strategicCommandService = new com.aetherium.npc.service.StrategicCommandService(this, militaryUnitService, npcRepository, npcEntityService, combatService);
        Objects.requireNonNull(getCommand("aenpc")).setExecutor(
                new NpcCommand(this, npcRepository, npcEntityService, progressionService, orderService, militaryUnitService, combatService, campaignService, strategicCommandService));
        merchantService = new com.aetherium.npc.service.NpcMerchantService(this, npcRepository);
        getServer().getPluginManager().registerEvents(merchantService, this);
        dialogueService = new com.aetherium.npc.service.NpcDialogueService(this, npcRepository, orderService, merchantService);
        merchantService.setDialogue(dialogueService::handles);
        getServer().getPluginManager().registerEvents(dialogueService, this);
        aelyraWelcomeService = new AelyraWelcomeService(this, npcRepository);
        getServer().getPluginManager().registerEvents(aelyraWelcomeService, this);
        orderService.start();
        combatService.start();
        territoryAiService.start();
        strategicCommandService.start();
        coreLink = AetheriumCoreLink.connect(this, "aetherium:npc-life");
        getLogger().info("AETHERIUM NPC LIFE v" + getPluginMeta().getVersion()
                + " habilitado. Perfiles: " + npcRepository.size()
                + " | unidades militares: " + militaryUnitRepository.all().size()
                + " | campañas: " + campaignService.all().size());
    }

    @Override public void onDisable() {
        if (dialogueService != null) dialogueService.shutdown();
        if (orderService != null) orderService.stop();
        if (combatService != null) combatService.stop();
        if (territoryAiService != null) territoryAiService.stop();
        if (strategicCommandService != null) strategicCommandService.stop();
        try {
            if (npcRepository != null) npcRepository.save();
            if (militaryUnitRepository != null) militaryUnitRepository.save();
            if (campaignService != null) campaignService.save();
        } catch (IOException exception) {
            getLogger().severe("No se pudieron guardar los datos NPC/militares: " + exception.getMessage());
        }
        if (coreLink != null) coreLink.close();
    }
    public com.aetherium.npc.service.NpcDialogueService getDialogueService() { return dialogueService; }
    public NpcRepository getNpcRepository() { return npcRepository; }
    public NpcEntityService getNpcEntityService() { return npcEntityService; }
}
