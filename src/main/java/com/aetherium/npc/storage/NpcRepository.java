package com.aetherium.npc.storage;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.MilitaryRole;
import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.NpcRoutePoint;
import com.aetherium.npc.model.Profession;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class NpcRepository {
    private final AetheriumNpcPlugin plugin;
    private final Map<UUID,NpcProfile> profiles = new LinkedHashMap<>();
    private final File folder;
    public NpcRepository(AetheriumNpcPlugin plugin){this.plugin=plugin;folder=new File(plugin.getDataFolder(),"npcs");}

    public void load() throws IOException {
        if(!folder.exists()&&!folder.mkdirs())throw new IOException("No se pudo crear "+folder.getAbsolutePath());
        File[] files=folder.listFiles((dir,name)->name.endsWith(".yml"));
        if(files==null)return;
        for(File file:files){
            YamlConfiguration y=YamlConfiguration.loadConfiguration(file);
            try{
                UUID id=UUID.fromString(y.getString("id",file.getName().replace(".yml","")));
                Profession profession=Profession.parse(y.getString("profession","NONE")).orElse(Profession.NONE);
                NpcProfile p=new NpcProfile(id,y.getString("name","NPC"),profession);
                p.setProfessionalRank(y.getString("professional-rank","APRENDIZ"));
                p.setMilitaryRank(y.getString("military-rank","SIN_RANGO"));p.setMilitaryRole(MilitaryRole.parse(y.getString("military-role","SIN_ASIGNAR")).orElse(MilitaryRole.UNASSIGNED));p.setQualityRank(y.getString("quality-rank","F"));
                p.setSocialStatus(y.getString("social-status","LIBRE"));p.setFaction(y.getString("faction","NINGUNA"));p.setUnit(y.getString("unit","NINGUNA"));
                String owner=y.getString("owner-id");if(owner!=null&&!owner.isBlank())p.setOwnerId(UUID.fromString(owner));
                p.setLoyalty(y.getDouble("loyalty",50));p.setProfessionExperience(y.getLong("profession-experience",0));
                p.setMilitaryExperience(y.getLong("military-experience",0));p.setQualityExperience(y.getLong("quality-experience",0));p.setReleased(y.getBoolean("released",true));p.setCombatEnabled(y.getBoolean("combat-enabled",false));
                p.setCreatedAt(y.getLong("created-at",System.currentTimeMillis()));
                String entity=y.getString("entity-id");if(entity!=null&&!entity.isBlank())p.setEntityId(UUID.fromString(entity));
                p.setWorldName(y.getString("world"));p.setX(y.getDouble("x"));p.setY(y.getDouble("y"));p.setZ(y.getDouble("z"));
                p.setMerchantShopId(y.getString("merchant-shop-id"));
                p.setOrderType(NpcOrderType.valueOf(y.getString("order.type","IDLE")));
                p.setOrderWorld(y.getString("order.world"));p.setOrderX(y.getDouble("order.x"));p.setOrderY(y.getDouble("order.y"));p.setOrderZ(y.getDouble("order.z"));
                List<NpcRoutePoint> points=new ArrayList<>();
                for(Map<?,?> point:y.getMapList("route.points")){
                    Object w=point.get("world"),x=point.get("x"),yy=point.get("y"),z=point.get("z");
                    if(w instanceof String world&&x instanceof Number nx&&yy instanceof Number ny&&z instanceof Number nz)
                        points.add(new NpcRoutePoint(world,nx.doubleValue(),ny.doubleValue(),nz.doubleValue()));
                }
                p.setRoutePoints(points);p.setRouteIndex(y.getInt("route.index",0));profiles.put(id,p);
            }catch(IllegalArgumentException ex){plugin.getLogger().warning("Se omitió el archivo NPC inválido: "+file.getName());}
        }
    }

    public void save() throws IOException {
        if(!folder.exists()&&!folder.mkdirs())throw new IOException("No se pudo crear "+folder.getAbsolutePath());
        for(NpcProfile p:profiles.values()){
            YamlConfiguration y=new YamlConfiguration();
            y.set("id",p.getId().toString());y.set("name",p.getName());y.set("profession",p.getProfession().name());
            y.set("professional-rank",p.getProfessionalRank());y.set("military-rank",p.getMilitaryRank());y.set("military-role",p.getMilitaryRole().name());y.set("quality-rank",p.getQualityRank());
            y.set("social-status",p.getSocialStatus());y.set("faction",p.getFaction());y.set("unit",p.getUnit());
            y.set("owner-id",p.getOwnerId()==null?null:p.getOwnerId().toString());y.set("loyalty",p.getLoyalty());
            y.set("profession-experience",p.getProfessionExperience());y.set("military-experience",p.getMilitaryExperience());y.set("quality-experience",p.getQualityExperience());
            y.set("released",p.isReleased());y.set("combat-enabled",p.isCombatEnabled());y.set("created-at",p.getCreatedAt());y.set("entity-id",p.getEntityId()==null?null:p.getEntityId().toString());
            y.set("world",p.getWorldName());y.set("x",p.getX());y.set("y",p.getY());y.set("z",p.getZ());
            y.set("merchant-shop-id",p.getMerchantShopId());
            y.set("order.type",p.getOrderType().name());y.set("order.world",p.getOrderWorld());
            y.set("order.x",p.getOrderX());y.set("order.y",p.getOrderY());y.set("order.z",p.getOrderZ());
            List<Map<String,Object>> points=new ArrayList<>();
            for(NpcRoutePoint point:p.getRoutePoints()){
                Map<String,Object> data=new LinkedHashMap<>();data.put("world",point.world());data.put("x",point.x());
                data.put("y",point.y());data.put("z",point.z());points.add(data);
            }
            y.set("route.points",points);y.set("route.index",p.getRouteIndex());
            y.save(new File(folder,p.getId()+".yml"));
        }
    }
    public void add(NpcProfile p){profiles.put(p.getId(),p);}
    public void remove(UUID id){profiles.remove(id);new File(folder,id+".yml").delete();}
    public Optional<NpcProfile> find(UUID id){return Optional.ofNullable(profiles.get(id));}
    public Optional<NpcProfile> findByEntityId(UUID entityId){return profiles.values().stream().filter(p->entityId.equals(p.getEntityId())).findFirst();}
    public Collection<NpcProfile> all(){return profiles.values();}
    public int size(){return profiles.size();}
}