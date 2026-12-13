package com.aetherium.npc.model;

import java.util.UUID;

public final class NpcProfile {
    private final UUID id;
    private String name;
    private Profession profession;
    private String professionalRank;
    private String militaryRank;
    private String qualityRank;
    private String socialStatus;
    private String faction;
    private String unit;
    private UUID ownerId;
    private double loyalty;
    private long professionExperience;
    private long militaryExperience;
    private boolean released;
    private long createdAt;
    private UUID entityId;
    private String worldName;
    private double x, y, z;
    private NpcOrderType orderType = NpcOrderType.IDLE;
    private String orderWorld;
    private double orderX, orderY, orderZ;

    public NpcProfile(UUID id, String name, Profession profession) {
        this.id = id;
        this.name = name;
        this.profession = profession;
        this.professionalRank = "APRENDIZ";
        this.militaryRank = "SIN_RANGO";
        this.qualityRank = "F";
        this.socialStatus = "LIBRE";
        this.faction = "NINGUNA";
        this.unit = "NINGUNA";
        this.loyalty = 50.0;
        this.professionExperience = 0L;
        this.militaryExperience = 0L;
        this.released = true;
        this.createdAt = System.currentTimeMillis();
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public Profession getProfession() { return profession; }
    public String getProfessionalRank() { return professionalRank; }
    public String getMilitaryRank() { return militaryRank; }
    public String getQualityRank() { return qualityRank; }
    public String getSocialStatus() { return socialStatus; }
    public String getFaction() { return faction; }
    public String getUnit() { return unit; }
    public UUID getOwnerId() { return ownerId; }
    public double getLoyalty() { return loyalty; }
    public long getProfessionExperience() { return professionExperience; }
    public long getMilitaryExperience() { return militaryExperience; }
    public boolean isReleased() { return released; }
    public long getCreatedAt() { return createdAt; }
    public UUID getEntityId() { return entityId; }
    public String getWorldName() { return worldName; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public NpcOrderType getOrderType() { return orderType; }
    public String getOrderWorld() { return orderWorld; }
    public double getOrderX() { return orderX; }
    public double getOrderY() { return orderY; }
    public double getOrderZ() { return orderZ; }

    public void setName(String name) { this.name = name; }
    public void setProfession(Profession profession) { this.profession = profession; }
    public void setProfessionalRank(String rank) { this.professionalRank = rank; }
    public void setMilitaryRank(String rank) { this.militaryRank = rank; }
    public void setQualityRank(String rank) { this.qualityRank = rank; }
    public void setSocialStatus(String status) { this.socialStatus = status; }
    public void setFaction(String faction) { this.faction = faction; }
    public void setUnit(String unit) { this.unit = unit; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public void setLoyalty(double loyalty) { this.loyalty = Math.max(0.0, Math.min(100.0, loyalty)); }
    public void setProfessionExperience(long value) { this.professionExperience = Math.max(0L, value); }
    public void setMilitaryExperience(long value) { this.militaryExperience = Math.max(0L, value); }
    public void setReleased(boolean released) { this.released = released; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
    public void setEntityId(UUID entityId) { this.entityId = entityId; }
    public void setWorldName(String worldName) { this.worldName = worldName; }
    public void setX(double x) { this.x = x; }
    public void setY(double y) { this.y = y; }
    public void setZ(double z) { this.z = z; }
    public void setOrderType(NpcOrderType orderType) { this.orderType = orderType; }
    public void setOrderWorld(String orderWorld) { this.orderWorld = orderWorld; }
    public void setOrderX(double orderX) { this.orderX = orderX; }
    public void setOrderY(double orderY) { this.orderY = orderY; }
    public void setOrderZ(double orderZ) { this.orderZ = orderZ; }
}
