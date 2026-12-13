package com.aetherium.npc.command;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.*;
import com.aetherium.npc.service.NpcEntityService;
import com.aetherium.npc.service.MilitaryUnitService;
import com.aetherium.npc.service.NpcProgressionService;
import com.aetherium.npc.service.NpcOrderService;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

public final class NpcCommand implements CommandExecutor {
    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private final NpcEntityService entities;
    private final NpcProgressionService progression;
    private final NpcOrderService orders;
    private final MilitaryUnitService military;

    public NpcCommand(AetheriumNpcPlugin plugin,NpcRepository repository,NpcEntityService entities,
                      NpcProgressionService progression,NpcOrderService orders,MilitaryUnitService military){
        this.plugin=plugin;this.repository=repository;this.entities=entities;this.progression=progression;this.orders=orders;this.military=military;
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!sender.hasPermission("aetherium.npc.admin")){sender.sendMessage(ChatColor.RED+"No tienes permiso para administrar NPC.");return true;}
        if(args.length==0||args[0].equalsIgnoreCase("help")){help(sender);return true;}
        switch(args[0].toLowerCase()){
            case "create"->create(sender,args);case "list"->list(sender);case "info"->info(sender,args);
            case "spawn"->spawn(sender,args);case "despawn"->despawn(sender,args);
            case "profession"->setRank(sender,args,"profession");case "military"->setRank(sender,args,"military");
            case "quality"->setRank(sender,args,"quality");case "faction"->setText(sender,args,true);
            case "unit"->setText(sender,args,false);case "order"->order(sender,args);case "route"->route(sender,args);case "formation"->formation(sender,args);
            default->help(sender);
        }return true;
    }

    private void create(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc create <nombre> <profesion>");return;}
        Profession prof=Profession.parse(a[a.length-1]).orElse(null);
        if(prof==null){s.sendMessage(ChatColor.RED+"Profesión desconocida.");return;}
        String name=String.join(" ",Arrays.copyOfRange(a,1,a.length-1)).trim();
        if(name.isBlank()){s.sendMessage(ChatColor.RED+"Nombre vacío.");return;}
        NpcProfile p=new NpcProfile(UUID.randomUUID(),name,prof);repository.add(p);save(s);
        s.sendMessage(ChatColor.GREEN+"Perfil creado: "+name+" | ID: "+p.getId());
    }
    private void spawn(CommandSender s,String[] a){
        if(!(s instanceof Player player)){s.sendMessage(ChatColor.RED+"Solo puede ejecutarlo un jugador.");return;}
        NpcProfile p=find(s,a);if(p==null)return;
        if(entities.findEntity(p).isPresent()){s.sendMessage(ChatColor.YELLOW+"Este NPC ya tiene una entidad activa.");return;}
        entities.spawn(p,player.getLocation()).ifPresentOrElse(e->{save(s);s.sendMessage(ChatColor.GREEN+"NPC materializado: "+p.getName()+" ("+e.getUniqueId()+")");},
                ()->s.sendMessage(ChatColor.RED+"No se pudo generar la entidad."));
    }
    private void despawn(CommandSender s,String[] a){
        NpcProfile p=find(s,a);if(p==null)return;boolean removed=entities.remove(p);save(s);
        s.sendMessage(removed?ChatColor.GREEN+"Entidad retirada; perfil conservado.":ChatColor.YELLOW+"No había entidad activa.");
    }
    private void setRank(CommandSender s,String[] a,String type){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc "+type+" <uuid> <rango>");return;}
        NpcProfile p=find(s,a);if(p==null)return;String v=String.join("_",Arrays.copyOfRange(a,2,a.length));
        String rank=type.equals("profession")?progression.professionalRank(v).orElse(null):
                type.equals("military")?progression.militaryRank(v).orElse(null):progression.qualityRank(v).orElse(null);
        if(rank==null){s.sendMessage(ChatColor.RED+"Rango inválido: "+(type.equals("profession")?ProgressionCatalog.PROFESSIONAL:type.equals("military")?ProgressionCatalog.MILITARY:ProgressionCatalog.QUALITY));return;}
        switch(type){case "profession"->progression.setProfessionalRank(p,rank);case "military"->progression.setMilitaryRank(p,rank);case "quality"->progression.setQualityRank(p,rank);}
        save(s);s.sendMessage(ChatColor.GREEN+"Rango "+type+" actualizado a "+rank+".");
    }
    private void setText(CommandSender s,String[] a,boolean faction){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc "+(faction?"faction":"unit")+" <uuid> <nombre>");return;}
        NpcProfile p=find(s,a);if(p==null)return;String value=String.join(" ",Arrays.copyOfRange(a,2,a.length)).trim();
        if(value.isBlank()){s.sendMessage(ChatColor.RED+"Valor vacío.");return;}
        if(faction)p.setFaction(value);else p.setUnit(value);save(s);s.sendMessage(ChatColor.GREEN+"Actualizado: "+value);
    }
    private void order(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc order <uuid> <seguir|guardar|patrullar|detener>");return;}
        NpcProfile p=find(s,a);if(p==null)return;NpcOrderType order=NpcOrderType.parse(a[2]).orElse(null);
        if(order==null){s.sendMessage(ChatColor.RED+"Orden desconocida.");return;}
        Location point=s instanceof Player player?player.getLocation():null;
        if(order!=NpcOrderType.IDLE&&point==null){s.sendMessage(ChatColor.RED+"Debes estar dentro del juego.");return;}
        if(order==NpcOrderType.FOLLOW&&s instanceof Player player)p.setOwnerId(player.getUniqueId());
        orders.issue(p,order,point);save(s);
        s.sendMessage(ChatColor.GREEN+"Orden "+order+" asignada a "+p.getName()+".");
    }
    private void route(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc route <uuid> <add|list|clear>");return;}
        NpcProfile p=find(s,a);if(p==null)return;
        switch(a[2].toLowerCase()){
            case "add","agregar"->{
                if(!(s instanceof Player player)){s.sendMessage(ChatColor.RED+"Debes estar dentro del juego.");return;}
                Location l=player.getLocation();p.addRoutePoint(new NpcRoutePoint(l.getWorld().getName(),l.getX(),l.getY(),l.getZ()));save(s);
                s.sendMessage(ChatColor.GREEN+"Punto "+p.getRoutePoints().size()+" añadido a la ruta.");
            }
            case "list","listar"->{
                s.sendMessage(ChatColor.GOLD+"Ruta de "+p.getName()+": "+p.getRoutePoints().size()+" puntos.");
                int i=1;for(NpcRoutePoint point:p.getRoutePoints())s.sendMessage(ChatColor.GRAY+"- "+(i++)+": "+point.world()+" "+String.format("%.1f %.1f %.1f",point.x(),point.y(),point.z()));
            }
            case "clear","limpiar"->{p.clearRoutePoints();save(s);s.sendMessage(ChatColor.GREEN+"Ruta limpiada.");}
            default->s.sendMessage(ChatColor.YELLOW+"/aenpc route <uuid> <add|list|clear>");
        }
    }
    private NpcProfile find(CommandSender s,String[] a){
        if(a.length<2){s.sendMessage(ChatColor.YELLOW+"Debes indicar el UUID del NPC.");return null;}
        try{NpcProfile p=repository.find(UUID.fromString(a[1])).orElse(null);if(p==null)s.sendMessage(ChatColor.RED+"NPC no encontrado.");return p;}
        catch(IllegalArgumentException ex){s.sendMessage(ChatColor.RED+"UUID inválido.");return null;}
    }
    private void list(CommandSender s){s.sendMessage(ChatColor.GOLD+"NPC registrados: "+repository.size());repository.all().stream().limit(30).forEach(p->s.sendMessage(ChatColor.GRAY+"- "+p.getName()+" | "+p.getProfession().name()+" | "+p.getId()));}
    private void info(CommandSender s,String[] a){
        NpcProfile p=find(s,a);if(p==null)return;
        s.sendMessage(ChatColor.GOLD+"NPC: "+p.getName()+" ["+p.getId()+"]");
        s.sendMessage(ChatColor.GRAY+"Profesión: "+p.getProfession().displayName()+" | rango: "+p.getProfessionalRank()+" | EXP: "+p.getProfessionExperience());
        s.sendMessage(ChatColor.GRAY+"Militar: "+p.getMilitaryRank()+" | calidad: "+p.getQualityRank()+" | EXP: "+p.getMilitaryExperience());
        s.sendMessage(ChatColor.GRAY+"Facción/unidad: "+p.getFaction()+" / "+p.getUnit());
        s.sendMessage(ChatColor.GRAY+"Estado: "+p.getSocialStatus()+" | lealtad: "+p.getLoyalty());
        s.sendMessage(ChatColor.GRAY+"Orden: "+p.getOrderType()+" | ruta: "+p.getRoutePoints().size()+" puntos");
        s.sendMessage(ChatColor.GRAY+"Entidad: "+(p.getEntityId()==null?"no generada":p.getEntityId()));
    }
    private void save(CommandSender s){try{repository.save();military.save();}catch(IOException ex){s.sendMessage(ChatColor.RED+"Error guardando datos: "+ex.getMessage());plugin.getLogger().severe("Error guardando datos NPC: "+ex.getMessage());}}
    private void help(CommandSender s){
        s.sendMessage(ChatColor.GOLD+"AETHERIUM NPC LIFE v"+plugin.getPluginMeta().getVersion());
        s.sendMessage(ChatColor.YELLOW+"/aenpc create <nombre> <profesion> | list | info <uuid>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc spawn <uuid> | despawn <uuid>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc profession <uuid> <rango> | military <uuid> <rango> | quality <uuid> <rango>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc faction <uuid> <nombre> | unit <uuid> <nombre>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc order <uuid> <seguir|guardar|patrullar|detener>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc route <uuid> <add|list|clear>");
        formationHelp(s);
        s.sendMessage(ChatColor.GRAY+"Profesiones: "+Arrays.stream(Profession.values()).map(Enum::name).collect(Collectors.joining(", ")));
    }
}