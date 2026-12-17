package com.aetherium.npc.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class NpcProfile {
    private final UUID id;
    private String name;
    private Profession profession;
    private String professionalRank, militaryRank, qualityRank, socialStatus, faction, unit;
    private MilitaryRole militaryRole = MilitaryRole.UNASSIGNED;
    private UUID ownerId, entityId;
    private String merchantShopId;
    private double loyalty, x, y, z, orderX, orderY, orderZ;
    private long professionExperience, militaryExperience, qualityExperience, createdAt;
    private boolean released, combatEnabled;
    private String worldName, orderWorld;
    private NpcOrderType orderType = NpcOrderType.IDLE;
    private final List<NpcRoutePoint> routePoints = new ArrayList<>();
    private int routeIndex;

    public NpcProfile(UUID id, String name, Profession profession) {
        this.id=id; this.name=name; this.profession=profession;
        professionalRank="APRENDIZ"; militaryRank="SIN_RANGO"; qualityRank="F";
        socialStatus="LIBRE"; faction="NINGUNA"; unit="NINGUNA"; loyalty=50.0;
        professionExperience=0L; militaryExperience=0L; qualityExperience=0L; released=true; createdAt=System.currentTimeMillis();
    }
    public UUID getId(){return id;} public String getName(){return name;} public Profession getProfession(){return profession;}
    public String getProfessionalRank(){return professionalRank;} public String getMilitaryRank(){return militaryRank;}
    public String getQualityRank(){return qualityRank;} public String getSocialStatus(){return socialStatus;}
    public String getFaction(){return faction;} public String getUnit(){return unit;} public UUID getOwnerId(){return ownerId;}
    public MilitaryRole getMilitaryRole(){return militaryRole;}
    public double getLoyalty(){return loyalty;} public long getProfessionExperience(){return professionExperience;}
    public long getMilitaryExperience(){return militaryExperience;} public long getQualityExperience(){return qualityExperience;} public boolean isReleased(){return released;} public boolean isCombatEnabled(){return combatEnabled;}
    public long getCreatedAt(){return createdAt;} public UUID getEntityId(){return entityId;} public String getWorldName(){return worldName;}
    public String getMerchantShopId(){return merchantShopId;} public void setMerchantShopId(String v){merchantShopId=v;}
    public double getX(){return x;} public double getY(){return y;} public double getZ(){return z;}
    public NpcOrderType getOrderType(){return orderType;} public String getOrderWorld(){return orderWorld;}
    public double getOrderX(){return orderX;} public double getOrderY(){return orderY;} public double getOrderZ(){return orderZ;}
    public List<NpcRoutePoint> getRoutePoints(){return List.copyOf(routePoints);} public int getRouteIndex(){return routeIndex;}
    public void addRoutePoint(NpcRoutePoint point){routePoints.add(point);}
    public void clearRoutePoints(){routePoints.clear();routeIndex=0;}
    public void setRoutePoints(List<NpcRoutePoint> points){routePoints.clear();routePoints.addAll(points);routeIndex=0;}
    public void setRouteIndex(int index){routeIndex=routePoints.isEmpty()?0:Math.floorMod(index,routePoints.size());}
    public void advanceRoute(){if(!routePoints.isEmpty())routeIndex=(routeIndex+1)%routePoints.size();}
    public void setName(String v){name=v;} public void setProfession(Profession v){profession=v;}
    public void setProfessionalRank(String v){professionalRank=v;} public void setMilitaryRank(String v){militaryRank=v;}
    public void setQualityRank(String v){qualityRank=v;} public void setSocialStatus(String v){socialStatus=v;}
    public void setFaction(String v){faction=v;} public void setUnit(String v){unit=v;} public void setOwnerId(UUID v){ownerId=v;}
    public void setMilitaryRole(MilitaryRole v){militaryRole=v==null?MilitaryRole.UNASSIGNED:v;}
    public void setLoyalty(double v){loyalty=Math.max(0.0,Math.min(100.0,v));}
    public void setProfessionExperience(long v){professionExperience=Math.max(0L,v);}
    public void setMilitaryExperience(long v){militaryExperience=Math.max(0L,v);} public void setQualityExperience(long v){qualityExperience=Math.max(0L,v);}
    public void setReleased(boolean v){released=v;} public void setCombatEnabled(boolean v){combatEnabled=v;} public void setCreatedAt(long v){createdAt=v;}
    public void setEntityId(UUID v){entityId=v;} public void setWorldName(String v){worldName=v;}
    public void setX(double v){x=v;} public void setY(double v){y=v;} public void setZ(double v){z=v;}
    public void setOrderType(NpcOrderType v){orderType=v;} public void setOrderWorld(String v){orderWorld=v;}
    public void setOrderX(double v){orderX=v;} public void setOrderY(double v){orderY=v;} public void setOrderZ(double v){orderZ=v;}
}