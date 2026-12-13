package com.aetherium.npc.service;

import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.ProgressionCatalog;

import java.util.Optional;

public final class NpcProgressionService {
    public Optional<String> professionalRank(String value) {
        return ProgressionCatalog.normalize(ProgressionCatalog.PROFESSIONAL, value);
    }
    public Optional<String> militaryRank(String value) {
        return ProgressionCatalog.normalize(ProgressionCatalog.MILITARY, value);
    }
    public Optional<String> qualityRank(String value) {
        return ProgressionCatalog.normalize(ProgressionCatalog.QUALITY, value);
    }
    public void setProfessionalRank(NpcProfile profile, String rank) {
        profile.setProfessionalRank(rank);
    }
    public void setMilitaryRank(NpcProfile profile, String rank) {
        profile.setMilitaryRank(rank);
    }
    public void setQualityRank(NpcProfile profile, String rank) {
        profile.setQualityRank(rank);
    }
}
