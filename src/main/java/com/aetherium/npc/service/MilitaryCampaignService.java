package com.aetherium.npc.service;

import com.aetherium.npc.model.CampaignStatus;
import com.aetherium.npc.model.MilitaryCampaign;
import com.aetherium.npc.model.WarObjective;
import com.aetherium.npc.storage.MilitaryCampaignRepository;
import org.bukkit.Location;

import java.io.IOException;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public final class MilitaryCampaignService {
    private final MilitaryCampaignRepository repository;

    public MilitaryCampaignService(MilitaryCampaignRepository repository) {
        this.repository = repository;
    }

    public MilitaryCampaign create(String name, String attacker, String defender) {
        if (name == null || name.isBlank() || attacker == null || attacker.isBlank()
                || defender == null || defender.isBlank()) throw new IllegalArgumentException("DATOS_INVALIDOS");
        if (attacker.equalsIgnoreCase(defender)) throw new IllegalArgumentException("FACCIÓN_IGUAL");
        MilitaryCampaign campaign = new MilitaryCampaign(UUID.randomUUID(), name.trim(), attacker.trim(), defender.trim());
        repository.add(campaign);
        return campaign;
    }

    public boolean addObjective(UUID campaignId, String id, String name, Location location) {
        MilitaryCampaign campaign = repository.find(campaignId).orElse(null);
        if (campaign == null || campaign.getStatus() == CampaignStatus.ENDED || location == null
                || id == null || id.isBlank() || name == null || name.isBlank()
                || campaign.objective(id) != null) return false;
        campaign.addObjective(new WarObjective(id.trim(), name.trim(), location.getWorld().getName(),
                location.getX(), location.getY(), location.getZ(), ""));
        return true;
    }

    public boolean setRadius(UUID campaignId, String objectiveId, double radius) {
        MilitaryCampaign campaign = repository.find(campaignId).orElse(null);
        if (campaign == null || campaign.getStatus() == CampaignStatus.ENDED
                || !Double.isFinite(radius) || radius < 8.0 || radius > 256.0) return false;
        WarObjective objective = campaign.objective(objectiveId);
        if (objective == null) return false;
        objective.setRadius(radius);
        return true;
    }

    public boolean assignGarrison(UUID campaignId, String objectiveId, UUID unitId) {
        MilitaryCampaign campaign = repository.find(campaignId).orElse(null);
        if (campaign == null || campaign.getStatus() == CampaignStatus.ENDED) return false;
        WarObjective objective = campaign.objective(objectiveId);
        if (objective == null) return false;
        objective.setGarrisonUnitId(unitId);
        return true;
    }

    public boolean setController(UUID campaignId, String objectiveId, String faction) {
        MilitaryCampaign campaign = repository.find(campaignId).orElse(null);
        if (campaign == null || campaign.getStatus() != CampaignStatus.ACTIVE
                || !campaign.isParticipant(faction)) return false;
        WarObjective objective = campaign.objective(objectiveId);
        if (objective == null) return false;
        objective.setControlledBy(faction);
        return true;
    }

    public boolean setStatus(UUID campaignId, CampaignStatus status) {
        MilitaryCampaign campaign = repository.find(campaignId).orElse(null);
        if (campaign == null || status == null) return false;
        if (campaign.getStatus() == CampaignStatus.ENDED) return false;
        campaign.setStatus(status);
        return true;
    }

    public Optional<MilitaryCampaign> find(UUID id) { return repository.find(id); }
    public Collection<MilitaryCampaign> all() { return repository.all(); }
    public void save() throws IOException { repository.save(); }
}
