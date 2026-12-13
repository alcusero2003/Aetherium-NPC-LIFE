package com.aetherium.npc.service;

import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.NpcRoutePoint;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class NpcOrderService {
    private final JavaPlugin plugin;
    private final NpcRepository repository;
    private BukkitTask task;
    public NpcOrderService(JavaPlugin plugin,NpcRepository repository){this.plugin=plugin;this.repository=repository;}
    public void start(){task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,20L,20L);}
    public void stop(){if(task!=null)task.cancel();}

    public void issue(NpcProfile profile,NpcOrderType order,Location point){
        profile.setOrderType(order);
        if(point!=null&&point.getWorld()!=null){
            profile.setOrderWorld(point.getWorld().getName());profile.setOrderX(point.getX());
            profile.setOrderY(point.getY());profile.setOrderZ(point.getZ());
        }
        if(order==NpcOrderType.PATROL)profile.setRouteIndex(0);
    }

    private void tick(){
        for(NpcProfile profile:repository.all()){
            if(profile.getOrderType()==NpcOrderType.IDLE)continue;
            Entity entity=findLoaded(profile);
            if(!(entity instanceof Mob mob)||entity.isDead())continue;
            if(profile.getOrderType()==NpcOrderType.FOLLOW){
                if(profile.getOwnerId()==null)continue;
                var owner=Bukkit.getPlayer(profile.getOwnerId());
                if(owner==null||!owner.getWorld().equals(entity.getWorld())){mob.getPathfinder().stopPathfinding();continue;}
                if(owner.getLocation().distanceSquared(entity.getLocation())>9.0)mob.getPathfinder().moveTo(owner.getLocation(),1.0);
                else mob.getPathfinder().stopPathfinding();
                continue;
            }
            World world=Bukkit.getWorld(profile.getOrderWorld()==null?"":profile.getOrderWorld());
            if(world==null||!world.equals(entity.getWorld()))continue;
            if(profile.getOrderType()==NpcOrderType.GUARD){
                moveOrStop(mob,entity.getLocation(),new Location(world,profile.getOrderX(),profile.getOrderY(),profile.getOrderZ()),4.0);
            }else if(profile.getOrderType()==NpcOrderType.PATROL){
                if(profile.getRoutePoints().isEmpty()){
                    moveOrStop(mob,entity.getLocation(),new Location(world,profile.getOrderX(),profile.getOrderY(),profile.getOrderZ()),5.0);
                    continue;
                }
                NpcRoutePoint point=profile.getRoutePoints().get(profile.getRouteIndex());
                Location target=point.toLocation();
                if(target==null||!target.getWorld().equals(entity.getWorld())){mob.getPathfinder().stopPathfinding();continue;}
                if(entity.getLocation().distanceSquared(target)<=4.0){mob.getPathfinder().stopPathfinding();profile.advanceRoute();}
                else mob.getPathfinder().moveTo(target,0.9);
            }
        }
    }
    private void moveOrStop(Mob mob,Location current,Location target,double radiusSquared){
        if(current.distanceSquared(target)>radiusSquared)mob.getPathfinder().moveTo(target,0.9);
        else mob.getPathfinder().stopPathfinding();
    }
    private Entity findLoaded(NpcProfile profile){
        if(profile.getEntityId()==null)return null;
        World world=profile.getWorldName()==null?null:Bukkit.getWorld(profile.getWorldName());
        return world==null?null:world.getEntity(profile.getEntityId());
    }
}