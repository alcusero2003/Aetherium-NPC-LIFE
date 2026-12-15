package com.aetherium.npc.command;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.*;
import com.aetherium.npc.service.NpcEntityService;
import com.aetherium.npc.service.ArchitectNpcService;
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
    private final com.aetherium.npc.service.TacticalFormationService tactics;
    private final com.aetherium.npc.service.NpcCombatService combat;
    private final com.aetherium.npc.service.MilitaryCampaignService campaigns;
    private final com.aetherium.npc.service.StrategicCommandService strategic;
    private final ArchitectNpcService architect;

    public NpcCommand(AetheriumNpcPlugin plugin,NpcRepository repository,NpcEntityService entities,
                      NpcProgressionService progression,NpcOrderService orders,MilitaryUnitService military, com.aetherium.npc.service.NpcCombatService combat, com.aetherium.npc.service.MilitaryCampaignService campaigns, com.aetherium.npc.service.StrategicCommandService strategic, ArchitectNpcService architect){
        this.plugin=plugin;this.repository=repository;this.entities=entities;this.progression=progression;this.orders=orders;this.military=military;this.combat=combat;this.campaigns=campaigns;this.strategic=strategic;this.architect=architect;this.tactics=new com.aetherium.npc.service.TacticalFormationService(military,repository,orders);
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!sender.hasPermission("aetherium.npc.admin")){sender.sendMessage(ChatColor.RED+"No tienes permiso para administrar NPC.");return true;}
        if(args.length==0||args[0].equalsIgnoreCase("help")){help(sender);return true;}
        switch(args[0].toLowerCase()){
            case "architect"->architect(sender,args);
            case "create"->create(sender,args);case "list"->list(sender);case "info"->info(sender,args);
            case "spawn"->spawn(sender,args);case "despawn"->despawn(sender,args);
            case "profession"->setRank(sender,args,"profession");case "military"->setRank(sender,args,"military");case "social"->setSocialStatus(sender,args);
            case "role-list"->roleList(sender);
            case "quality"->setRank(sender,args,"quality");case "ranks"->ranks(sender,args);case "role"->setRole(sender,args);case "faction"->setText(sender,args,true);
            case "unit"->setText(sender,args,false);case "campaign"->campaign(sender,args);case "order"->order(sender,args);case "route"->route(sender,args);case "formation"->formation(sender,args);case "tactics"->tactics(sender,args);case "combat"->combat(sender,args);case "battle"->battle(sender,args);case "strategy"->strategy(sender,args);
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

    private void ranks(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc ranks <info|xp|assign|promote> <uuid_npc> [valor]");return;}
        String action=a[1].toLowerCase(java.util.Locale.ROOT);
        NpcProfile p=find(s,new String[]{a[0],a[2]});
        if(p==null)return;
        long threshold=Math.max(1L,plugin.getConfig().getLong("progression.quality-xp-per-rank",100L));
        switch(action){
            case "info"->{
                s.sendMessage(ChatColor.GOLD+"Progresión de calidad: "+p.getName());
                s.sendMessage(ChatColor.GRAY+"Rango: "+p.getQualityRank()+" | EXP de mérito: "+p.getQualityExperience()+"/"+threshold);
                int index=ProgressionCatalog.QUALITY.indexOf(p.getQualityRank());
                String next=index>=0&&index<ProgressionCatalog.QUALITY.size()-1?ProgressionCatalog.QUALITY.get(index+1):"MÁXIMO";
                s.sendMessage(ChatColor.GRAY+"Siguiente rango: "+next);
            }
            case "xp"->{
                if(a.length<4){s.sendMessage(ChatColor.YELLOW+"/aenpc ranks xp <uuid_npc> <cantidad>");return;}
                long amount;
                try{amount=Long.parseLong(a[3]);}catch(NumberFormatException ex){s.sendMessage(ChatColor.RED+"Cantidad de mérito inválida.");return;}
                if(amount<1||amount>1_000_000L){s.sendMessage(ChatColor.RED+"La cantidad debe estar entre 1 y 1000000.");return;}
                p.setQualityExperience(Math.addExact(p.getQualityExperience(),amount));
                save(s);
                s.sendMessage(ChatColor.GREEN+"Se añadieron "+amount+" puntos de mérito a "+p.getName()+".");
                s.sendMessage(ChatColor.GRAY+"Progreso: "+p.getQualityExperience()+"/"+threshold+" para el siguiente rango.");
            }
            case "assign","asignar"->{
                if(a.length<4){s.sendMessage(ChatColor.YELLOW+"/aenpc ranks assign <uuid_npc> <rango>");return;}
                String value=String.join("_",Arrays.copyOfRange(a,3,a.length));
                String rank=progression.qualityRank(value).orElse(null);
                if(rank==null){s.sendMessage(ChatColor.RED+"Rango de calidad inválido: "+ProgressionCatalog.QUALITY);return;}
                p.setQualityRank(rank);save(s);
                s.sendMessage(ChatColor.GREEN+"Rango de calidad actualizado: "+rank+".");
            }
            case "promote","promover"->{
                if(p.getQualityExperience()<threshold){s.sendMessage(ChatColor.RED+"Faltan "+(threshold-p.getQualityExperience())+" puntos de mérito para promover.");return;}
                int index=ProgressionCatalog.QUALITY.indexOf(p.getQualityRank());
                if(index<0||index>=ProgressionCatalog.QUALITY.size()-1){
                    s.sendMessage(ChatColor.YELLOW+"El NPC ya está en el rango de calidad máximo. La autoridad y la jerarquía siguen siendo sistemas independientes.");return;
                }
                p.setQualityRank(ProgressionCatalog.QUALITY.get(index+1));
                p.setQualityExperience(p.getQualityExperience()-threshold);
                save(s);
                s.sendMessage(ChatColor.GOLD+"¡Promoción de calidad! "+p.getName()+" ahora tiene rango "+p.getQualityRank()+".");
                s.sendMessage(ChatColor.GRAY+"El mérito sobrante se conserva: "+p.getQualityExperience()+" puntos.");
            }
            default->s.sendMessage(ChatColor.YELLOW+"/aenpc ranks <info|xp|assign|promote> <uuid_npc> [valor]");
        }
    }

    private void setSocialStatus(CommandSender s,String[] a){
        if(a.length<3){
            s.sendMessage(ChatColor.YELLOW+"/aenpc social <uuid_npc> <libre|esclavizado|liberado|fugado|rebelde>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc ranks <info|xp|assign|promote> <uuid_npc> [valor]");
            return;
        }
        NpcProfile p=find(s,a);if(p==null)return;
        String value=String.join("_",Arrays.copyOfRange(a,2,a.length));
        NpcSocialStatus status=NpcSocialStatus.parse(value).orElse(null);
        if(status==null){
            s.sendMessage(ChatColor.RED+"Estado social inválido. Usa: libre, esclavizado, liberado, fugado o rebelde.");
            return;
        }
        p.setSocialStatus(status.name());
        p.setReleased(status!=NpcSocialStatus.ESCLAVIZADO && status!=NpcSocialStatus.REBELDE);
        save(s);
        s.sendMessage(ChatColor.GREEN+"Estado social de "+p.getName()+" actualizado: "+status.displayName()+".");
        if(status==NpcSocialStatus.ESCLAVIZADO)
            s.sendMessage(ChatColor.GRAY+"El estado queda registrado; contratos, economía y rutas de liberación automáticas aún no están conectados.");
    }

    private void setRole(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc role <uuid_npc> <especializacion>");return;}
        NpcProfile p=find(s,a);if(p==null)return;
        String value=String.join("_",Arrays.copyOfRange(a,2,a.length));
        MilitaryRole role=MilitaryRole.parse(value).orElse(null);
        if(role==null){s.sendMessage(ChatColor.RED+"Especialización inválida. Consulta /aenpc role-list.");return;}
        p.setMilitaryRole(role);save(s);
        s.sendMessage(ChatColor.GREEN+"Especialización militar de "+p.getName()+": "+role.displayName());
    }
    private void roleList(CommandSender s){
        s.sendMessage(ChatColor.GOLD+"Especializaciones militares AETHERIUM:");
        for(MilitaryRole role:MilitaryRole.values())s.sendMessage(ChatColor.GRAY+"- "+role.name().toLowerCase()+" — "+role.displayName());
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
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc route <uuid> <add|list|clear>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc combat <uuid_unidad> <activar|desactivar>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc battle <uuid_unidad> <asalto|mantener|retirada>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc strategy <enable|disable|status|log> <uuid_unidad>");return;}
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

    private void formation(CommandSender s,String[] a){
        if(a.length<2){formationHelp(s);return;}
        switch(a[1].toLowerCase()){
            case "create"->{
                if(a.length<4){s.sendMessage(ChatColor.YELLOW+"/aenpc formation create <nombre> <tipo> [uuid_padre]");return;}
                MilitaryUnitType type=MilitaryUnitType.parse(a[3]).orElse(null);
                if(type==null){s.sendMessage(ChatColor.RED+"Tipo inválido: escuadra, peloton, compania, batallon, regimiento, division o ejercito.");return;}
                UUID parent=null;if(a.length>=5){parent=parseId(s,a[4]);if(parent==null)return;}
                try{MilitaryUnit u=military.create(a[2],type,parent);save(s);
                    s.sendMessage(ChatColor.GREEN+"Unidad creada: "+u.getName()+" | "+type.displayName()+" | ID: "+u.getId());
                    s.sendMessage(ChatColor.GRAY+"Rango mínimo de su líder: "+type.minimumLeaderRank());
                }catch(IllegalArgumentException ex){s.sendMessage(ChatColor.RED+(ex.getMessage().equals("UNIDAD_PADRE_NO_EXISTE")?"La unidad superior no existe.":"La unidad hija debe ser de un nivel inferior al de su unidad superior."));}
            }
            case "list"->{s.sendMessage(ChatColor.GOLD+"Formaciones militares: "+military.all().size());
                for(MilitaryUnit u:military.all())s.sendMessage(ChatColor.GRAY+"- "+u.getName()+" | "+u.getType()+" | "+u.getMembers().size()+" miembros | "+u.getId());}
            case "join"->{
                if(a.length<4){s.sendMessage(ChatColor.YELLOW+"/aenpc formation join <uuid_unidad> <uuid_npc>");return;}
                UUID uid=parseId(s,a[2]),nid=parseId(s,a[3]);if(uid==null||nid==null)return;
                if(military.join(uid,nid)){save(s);s.sendMessage(ChatColor.GREEN+"NPC incorporado a la formación.");}
                else s.sendMessage(ChatColor.RED+"No se encontró la unidad o el NPC.");
            }
            case "leave"->{
                if(a.length<4){s.sendMessage(ChatColor.YELLOW+"/aenpc formation leave <uuid_unidad> <uuid_npc>");return;}
                UUID uid=parseId(s,a[2]),nid=parseId(s,a[3]);if(uid==null||nid==null)return;
                if(military.leave(uid,nid)){save(s);s.sendMessage(ChatColor.GREEN+"NPC retirado de la formación.");}
                else s.sendMessage(ChatColor.RED+"Ese NPC no pertenece a esa unidad.");
            }
            case "leader"->{
                if(a.length<4){s.sendMessage(ChatColor.YELLOW+"/aenpc formation leader <uuid_unidad> <uuid_npc>");return;}
                UUID uid=parseId(s,a[2]),nid=parseId(s,a[3]);if(uid==null||nid==null)return;
                if(military.setLeader(uid,nid)){save(s);s.sendMessage(ChatColor.GREEN+"Líder asignado. Rango mínimo: "+military.find(uid).orElseThrow().getType().minimumLeaderRank());}
                else s.sendMessage(ChatColor.RED+"El NPC debe pertenecer a la unidad y tener el rango mínimo requerido.");
            }
            case "order"->{
                if(a.length<4){s.sendMessage(ChatColor.YELLOW+"/aenpc formation order <uuid_unidad> <guardar|patrullar|detener>");return;}
                UUID uid=parseId(s,a[2]);if(uid==null)return;
                if(military.find(uid).isEmpty()){s.sendMessage(ChatColor.RED+"Unidad no encontrada.");return;}
                NpcOrderType order=NpcOrderType.parse(a[3]).orElse(null);
                if(order==null||order==NpcOrderType.FOLLOW){s.sendMessage(ChatColor.RED+"Orden no válida. Usa guardar, patrullar o detener.");return;}
                Location point=s instanceof Player player?player.getLocation():null;
                if(order!=NpcOrderType.IDLE&&point==null){s.sendMessage(ChatColor.RED+"Debes ejecutar esta orden dentro del juego.");return;}
                int count=military.allMembers(uid).size();military.issueOrder(uid,order,point);save(s);
                s.sendMessage(ChatColor.GREEN+"Orden colectiva "+order+" enviada a "+count+" NPC, incluidas sus unidades subordinadas.");
            }
            case "info"->{
                if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc formation info <uuid_unidad>");return;}
                UUID id=parseId(s,a[2]);if(id==null)return;MilitaryUnit u=military.find(id).orElse(null);
                if(u==null){s.sendMessage(ChatColor.RED+"Unidad no encontrada.");return;}
                s.sendMessage(ChatColor.GOLD+u.getName()+" | "+u.getType().displayName()+" ["+u.getId()+"]");
                s.sendMessage(ChatColor.GRAY+"Superior: "+(u.getParentId()==null?"ninguno":u.getParentId()));
                s.sendMessage(ChatColor.GRAY+"Líder: "+(u.getLeaderId()==null?"sin asignar":repository.find(u.getLeaderId()).map(NpcProfile::getName).orElse("NPC no encontrado")));
                s.sendMessage(ChatColor.GRAY+"Miembros directos: "+u.getMembers().size()+" | total con subordinadas: "+military.allMembers(id).size());
                s.sendMessage(ChatColor.GRAY+"Rango mínimo de líder: "+u.getType().minimumLeaderRank());
            }
            default->formationHelp(s);
        }
    }

    private void campaign(CommandSender s, String[] a) {
        if (a.length < 2) { campaignHelp(s); return; }
        switch (a[1].toLowerCase()) {
            case "create" -> {
                if (a.length < 5) { s.sendMessage(ChatColor.YELLOW + "/aenpc campaign create <nombre> <faccion_atacante> <faccion_defensora>"); return; }
                try {
                    MilitaryCampaign created = campaigns.create(a[2], a[3], a[4]);
                    save(s);
                    s.sendMessage(ChatColor.GREEN + "Campaña creada: " + created.getName() + " | ID: " + created.getId());
                    s.sendMessage(ChatColor.GRAY + created.getAttackingFaction() + " contra " + created.getDefendingFaction());
                } catch (IllegalArgumentException ex) {
                    s.sendMessage(ChatColor.RED + "Las facciones deben ser distintas y los datos no pueden estar vacíos.");
                }
            }
            case "list" -> {
                s.sendMessage(ChatColor.GOLD + "Campañas militares: " + campaigns.all().size());
                for (MilitaryCampaign campaign : campaigns.all()) {
                    s.sendMessage(ChatColor.GRAY + "- " + campaign.getName() + " | "
                            + campaign.getAttackingFaction() + " vs " + campaign.getDefendingFaction()
                            + " | " + campaign.getStatus().displayName() + " | " + campaign.getId());
                }
            }
            case "info" -> {
                if (a.length < 3) { s.sendMessage(ChatColor.YELLOW + "/aenpc campaign info <uuid>"); return; }
                UUID id = parseId(s, a[2]); if (id == null) return;
                MilitaryCampaign campaign = campaigns.find(id).orElse(null);
                if (campaign == null) { s.sendMessage(ChatColor.RED + "Campaña no encontrada."); return; }
                s.sendMessage(ChatColor.GOLD + campaign.getName() + " [" + campaign.getId() + "]");
                s.sendMessage(ChatColor.GRAY + "Atacante: " + campaign.getAttackingFaction()
                        + " | Defensor: " + campaign.getDefendingFaction()
                        + " | Estado: " + campaign.getStatus().displayName());
                s.sendMessage(ChatColor.GRAY + "Objetivos registrados: " + campaign.getObjectives().size());
                for (WarObjective objective : campaign.getObjectives()) {
                    s.sendMessage(ChatColor.GRAY + "- " + objective.getId() + ": " + objective.getName()
                            + " | control: " + (objective.getControlledBy().isBlank() ? "sin determinar" : objective.getControlledBy())
                            + " | radio: " + objective.getRadius() + " | guarnición: " + (objective.getGarrisonUnitId() == null ? "ninguna" : objective.getGarrisonUnitId())
                            + " | " + objective.getWorld() + " "
                            + String.format("%.1f %.1f %.1f", objective.getX(), objective.getY(), objective.getZ()));
                }
            }
            case "objective-add" -> {
                if (a.length < 5) { s.sendMessage(ChatColor.YELLOW + "/aenpc campaign objective-add <uuid> <id_objetivo> <nombre>"); return; }
                if (!(s instanceof Player player)) { s.sendMessage(ChatColor.RED + "Debes ejecutar esto dentro del juego."); return; }
                UUID id = parseId(s, a[2]); if (id == null) return;
                String objectiveName = String.join(" ", Arrays.copyOfRange(a, 4, a.length));
                if (campaigns.addObjective(id, a[3], objectiveName, player.getLocation())) {
                    save(s);
                    s.sendMessage(ChatColor.GREEN + "Objetivo estratégico registrado en tu ubicación: " + objectiveName);
                } else s.sendMessage(ChatColor.RED + "No se pudo añadir. Comprueba la campaña, el ID único y que no esté finalizada.");
            }
            case "radius" -> {
                if (a.length < 5) { s.sendMessage(ChatColor.YELLOW + "/aenpc campaign radius <uuid> <id_objetivo> <8-256>"); return; }
                UUID id = parseId(s, a[2]); if (id == null) return;
                double radius;
                try { radius = Double.parseDouble(a[4]); }
                catch (NumberFormatException ex) { s.sendMessage(ChatColor.RED + "Radio inválido."); return; }
                if (campaigns.setRadius(id, a[3], radius)) {
                    save(s); s.sendMessage(ChatColor.GREEN + "Radio territorial actualizado a " + radius + " bloques.");
                } else s.sendMessage(ChatColor.RED + "No se pudo cambiar. Usa un radio entre 8 y 256 y una campaña no finalizada.");
            }
            case "garrison", "guarnicion" -> {
                if (a.length < 5) { s.sendMessage(ChatColor.YELLOW + "/aenpc campaign garrison <uuid_campaña> <id_objetivo> <uuid_unidad|quitar>"); return; }
                UUID id = parseId(s, a[2]); if (id == null) return;
                UUID unitId = null;
                if (!a[4].equalsIgnoreCase("quitar") && !a[4].equalsIgnoreCase("remove")) {
                    unitId = parseId(s, a[4]); if (unitId == null) return;
                    if (military.find(unitId).isEmpty()) { s.sendMessage(ChatColor.RED + "Unidad militar no encontrada."); return; }
                    MilitaryCampaign campaign = campaigns.find(id).orElse(null);
                    if (campaign == null) { s.sendMessage(ChatColor.RED + "Campaña no encontrada."); return; }
                    java.util.Set<UUID> members = military.allMembers(unitId);
                    if (members.isEmpty()) { s.sendMessage(ChatColor.RED + "La unidad no tiene NPC asignados."); return; }
                    for (UUID npcId : members) {
                        NpcProfile member = repository.find(npcId).orElse(null);
                        if (member == null || !campaign.isParticipant(member.getFaction())) {
                            s.sendMessage(ChatColor.RED + "Todos los NPC de la guarnición deben pertenecer a una de las facciones de la campaña."); return;
                        }
                    }
                }
                if (campaigns.assignGarrison(id, a[3], unitId)) {
                    save(s); s.sendMessage(ChatColor.GREEN + (unitId == null ? "Guarnición retirada del objetivo." : "Guarnición asignada: " + unitId));
                } else s.sendMessage(ChatColor.RED + "No se pudo asignar la guarnición. Comprueba campaña y objetivo.");
            }
            case "control" -> {
                if (a.length < 5) { s.sendMessage(ChatColor.YELLOW + "/aenpc campaign control <uuid> <id_objetivo> <faccion>"); return; }
                UUID id = parseId(s, a[2]); if (id == null) return;
                if (campaigns.setController(id, a[3], a[4])) {
                    save(s);
                    s.sendMessage(ChatColor.GREEN + "Control del objetivo " + a[3] + " actualizado a " + a[4] + ".");
                } else s.sendMessage(ChatColor.RED + "No se pudo cambiar el control: campaña activa, objetivo existente y facción participante son obligatorios.");
            }
            case "truce", "tregua" -> changeCampaignStatus(s, a, CampaignStatus.TRUCE);
            case "resume", "reanudar" -> changeCampaignStatus(s, a, CampaignStatus.ACTIVE);
            case "end", "finalizar" -> changeCampaignStatus(s, a, CampaignStatus.ENDED);
            default -> campaignHelp(s);
        }
    }

    private void changeCampaignStatus(CommandSender s, String[] a, CampaignStatus status) {
        if (a.length < 3) { s.sendMessage(ChatColor.YELLOW + "/aenpc campaign " + status.name().toLowerCase() + " <uuid>"); return; }
        UUID id = parseId(s, a[2]); if (id == null) return;
        if (!campaigns.setStatus(id, status)) {
            s.sendMessage(ChatColor.RED + "No se pudo cambiar el estado. Comprueba el UUID; una campaña finalizada no puede reabrirse.");
            return;
        }
        save(s);
        s.sendMessage(ChatColor.GREEN + "Estado de campaña actualizado: " + status.displayName() + ".");
    }

    private void campaignHelp(CommandSender s) {
        s.sendMessage(ChatColor.GOLD + "Campañas militares AETHERIUM");
        s.sendMessage(ChatColor.YELLOW + "/aenpc campaign create <nombre> <faccion_atacante> <faccion_defensora>");
        s.sendMessage(ChatColor.YELLOW + "/aenpc campaign list | info <uuid>");
        s.sendMessage(ChatColor.YELLOW + "/aenpc campaign objective-add <uuid> <id> <nombre>");
        s.sendMessage(ChatColor.YELLOW + "/aenpc campaign control <uuid> <id_objetivo> <faccion>");
        s.sendMessage(ChatColor.YELLOW + "/aenpc campaign radius <uuid> <id_objetivo> <8-256>");
        s.sendMessage(ChatColor.YELLOW + "/aenpc campaign garrison <uuid> <id_objetivo> <uuid_unidad|quitar>");
        s.sendMessage(ChatColor.YELLOW + "/aenpc campaign truce|resume|end <uuid>");
        s.sendMessage(ChatColor.GRAY + "Los objetivos se registran en tu ubicación; el control se asigna manualmente.");
        s.sendMessage(ChatColor.GRAY + "Las guarniciones deben pertenecer a una facción participante.");
    }

    private void combat(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc combat <uuid_unidad> <activar|desactivar>");return;}
        UUID id=parseId(s,a[1]);if(id==null)return;
        MilitaryUnit unit=military.find(id).orElse(null);
        if(unit==null){s.sendMessage(ChatColor.RED+"Unidad no encontrada.");return;}
        boolean enabled=switch(a[2].toLowerCase()){
            case "activar","on","iniciar"->true;
            case "desactivar","off","detener","parar"->false;
            default->{s.sendMessage(ChatColor.RED+"Usa activar o desactivar.");yield unit.isCombatEnabled();}
        };
        if(!a[2].equalsIgnoreCase("activar")&&!a[2].equalsIgnoreCase("on")&&!a[2].equalsIgnoreCase("iniciar")
                &&!a[2].equalsIgnoreCase("desactivar")&&!a[2].equalsIgnoreCase("off")
                &&!a[2].equalsIgnoreCase("detener")&&!a[2].equalsIgnoreCase("parar"))return;
        int count=combat.engage(id,enabled);save(s);
        s.sendMessage(ChatColor.GREEN+"Combate "+(enabled?"ACTIVADO":"DESACTIVADO")+" para "+count+" NPC de la unidad y sus subordinadas.");
        if(enabled)s.sendMessage(ChatColor.GRAY+"Atacarán monstruos hostiles cercanos; no atacan jugadores.");
    }


    private void battle(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc battle <uuid_unidad> <asalto|mantener|retirada>");return;}
        UUID id=parseId(s,a[1]);if(id==null)return;
        MilitaryUnit unit=military.find(id).orElse(null);
        if(unit==null){s.sendMessage(ChatColor.RED+"Unidad no encontrada.");return;}
        MilitaryBattleOrder order=MilitaryBattleOrder.parse(a[2]).orElse(null);
        if(order==null){s.sendMessage(ChatColor.RED+"Orden inválida. Usa asalto, mantener o retirada.");return;}
        combat.setBattleOrder(id,order);save(s);
        s.sendMessage(ChatColor.GREEN+"Orden de batalla "+order.displayName()+" asignada a "+military.allMembers(id).size()+" NPC (incluidas unidades subordinadas).");
        if(order==MilitaryBattleOrder.RETREAT)s.sendMessage(ChatColor.GRAY+"La unidad dejará de atacar y buscará alejarse de los monstruos cercanos.");
        else if(order==MilitaryBattleOrder.HOLD)s.sendMessage(ChatColor.GRAY+"La unidad atacará únicamente amenazas que se acerquen a su posición.");
        else s.sendMessage(ChatColor.GRAY+"La unidad coordinará el objetivo usando el líder asignado.");
    }

    private void strategy(CommandSender s, String[] a) {
        if (a.length < 3) {
            s.sendMessage(ChatColor.YELLOW + "/aenpc strategy <enable|disable|status|log> <uuid_unidad>");
            return;
        }
        String action = a[1].toLowerCase();
        if (action.equals("log") && a.length == 3 && a[2].equalsIgnoreCase("recent")) {
            s.sendMessage(ChatColor.GOLD + "Últimas decisiones estratégicas:");
            for (String line : strategic.recentLog(8)) s.sendMessage(ChatColor.GRAY + line);
            return;
        }
        UUID id = parseId(s, a[2]);
        if (id == null) return;
        MilitaryUnit unit = military.find(id).orElse(null);
        if (unit == null) { s.sendMessage(ChatColor.RED + "Unidad no encontrada."); return; }
        switch (action) {
            case "enable", "activar" -> {
                strategic.setEnabled(id, true); save(s);
                s.sendMessage(ChatColor.GREEN + "IA estratégica activada para " + unit.getName() + ".");
                s.sendMessage(ChatColor.GRAY + "El comandante evaluará fuerzas y amenazas, decidirá órdenes y podrá solicitar refuerzos cercanos.");
            }
            case "disable", "desactivar" -> {
                strategic.setEnabled(id, false); save(s);
                s.sendMessage(ChatColor.YELLOW + "IA estratégica desactivada para " + unit.getName() + ".");
            }
            case "status", "estado" -> {
                s.sendMessage(ChatColor.GOLD + "Mando estratégico: " + unit.getName());
                s.sendMessage(ChatColor.GRAY + "IA: " + (unit.isStrategicAiEnabled() ? "ACTIVA" : "INACTIVA")
                        + " | orden actual: " + unit.getBattleOrder().displayName());
                var assessment = strategic.assessment(id);
                if (assessment == null) s.sendMessage(ChatColor.GRAY + "Aún no hay evaluación; el comandante debe estar materializado.");
                else {
                    s.sendMessage(ChatColor.GRAY + "Fuerza: " + assessment.friendlyCount()
                            + " | amenazas: " + assessment.hostileCount());
                    s.sendMessage(ChatColor.GRAY + "Decisión: " + assessment.order().displayName()
                            + " — " + assessment.reason());
                    if (assessment.reinforcementUnit() != null)
                        s.sendMessage(ChatColor.GRAY + "Refuerzo solicitado: " + assessment.reinforcementUnit());
                }
            }
            case "log", "registro" -> {
                var assessment = strategic.assessment(id);
                if (assessment == null) s.sendMessage(ChatColor.YELLOW + "No hay decisiones registradas para esta unidad todavía.");
                else s.sendMessage(ChatColor.GRAY + assessment.reason() + " | aliados=" + assessment.friendlyCount()
                        + " | amenazas=" + assessment.hostileCount() + " | orden=" + assessment.order());
            }
            default -> s.sendMessage(ChatColor.YELLOW + "Usa enable, disable, status o log <uuid_unidad>. Para el registro general: /aenpc strategy log recent");
        }
    }

    private void tactics(CommandSender s,String[] a){
        if(a.length<3){s.sendMessage(ChatColor.YELLOW+"/aenpc tactics <uuid_unidad> <linea|columna|cuña|circulo>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc combat <uuid_unidad> <activar|desactivar>");return;}
        if(!(s instanceof Player player)){s.sendMessage(ChatColor.RED+"Debes ejecutar esta orden dentro del juego.");return;}
        UUID id=parseId(s,a[1]);if(id==null)return;
        BattleFormation formation=BattleFormation.parse(String.join("_",Arrays.copyOfRange(a,2,a.length))).orElse(null);
        if(formation==null){s.sendMessage(ChatColor.RED+"Formación inválida. Usa linea, columna, cuña o circulo.");return;}
        MilitaryUnit unit=military.find(id).orElse(null);
        if(unit==null){s.sendMessage(ChatColor.RED+"Unidad no encontrada.");return;}
        int assigned=tactics.deploy(id,formation,player.getLocation());
        if(assigned==0){s.sendMessage(ChatColor.RED+"La unidad no tiene NPC registrados.");return;}
        save(s);
        s.sendMessage(ChatColor.GREEN+"Formación "+formation.displayName()+" desplegada para "+assigned+" NPC.");
        s.sendMessage(ChatColor.GRAY+"Los NPC recibirán posiciones individuales y avanzarán con el pathfinder de Paper.");
    }

    private UUID parseId(CommandSender s,String value){try{return UUID.fromString(value);}catch(IllegalArgumentException ex){s.sendMessage(ChatColor.RED+"UUID inválido: "+value);return null;}}
    private void formationHelp(CommandSender s){
        s.sendMessage(ChatColor.GOLD+"Jerarquía militar AETHERIUM");
        s.sendMessage(ChatColor.YELLOW+"/aenpc formation create <nombre> <tipo> [uuid_padre]");
        s.sendMessage(ChatColor.YELLOW+"/aenpc formation list | info <uuid_unidad>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc formation join <uuid_unidad> <uuid_npc>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc formation leave <uuid_unidad> <uuid_npc>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc formation leader <uuid_unidad> <uuid_npc>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc formation order <uuid_unidad> <guardar|patrullar|detener>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc tactics <uuid_unidad> <linea|columna|cuña|circulo>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc battle <uuid_unidad> <asalto|mantener|retirada>");
        s.sendMessage(ChatColor.GRAY+"Tipos: escuadra, peloton, compania, batallon, regimiento, division, ejercito.");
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
        s.sendMessage(ChatColor.GRAY+"Militar: "+p.getMilitaryRank()+" | especialización: "+p.getMilitaryRole().displayName()+" | calidad: "+p.getQualityRank()+" | EXP: "+p.getMilitaryExperience());
        s.sendMessage(ChatColor.GRAY+"Facción/unidad: "+p.getFaction()+" / "+p.getUnit());
        s.sendMessage(ChatColor.GRAY+"Estado: "+p.getSocialStatus()+" | lealtad: "+p.getLoyalty());
        s.sendMessage(ChatColor.GRAY+"Orden: "+p.getOrderType()+" | ruta: "+p.getRoutePoints().size()+" puntos");
        s.sendMessage(ChatColor.GRAY+"Entidad: "+(p.getEntityId()==null?"no generada":p.getEntityId()));
    }
    private void save(CommandSender s){try{repository.save();military.save();campaigns.save();}catch(IOException ex){s.sendMessage(ChatColor.RED+"Error guardando datos: "+ex.getMessage());plugin.getLogger().severe("Error guardando datos NPC: "+ex.getMessage());}}

    private void architect(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.YELLOW + "/aenpc architect <create|remove|status|respawn>");
            return;
        }
        switch (args[1].toLowerCase(java.util.Locale.ROOT)) {
            case "create", "crear" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(ChatColor.RED + "Debes estar dentro del juego para colocar a Aevian.");
                    return;
                }
                if (architect.createAt(player.getLocation())) {
                    sender.sendMessage(ChatColor.LIGHT_PURPLE + "Aevian, El Arquitecto Primordial, ha sido creado en esta ubicación.");
                    sender.sendMessage(ChatColor.GRAY + "Su posición y entidad única quedaron guardadas.");
                } else {
                    sender.sendMessage(ChatColor.RED + "No se pudo crear a Aevian. Comprueba que el mundo esté cargado.");
                }
            }
            case "remove", "eliminar" -> sender.sendMessage(architect.remove()
                    ? ChatColor.GREEN + "Aevian fue retirado. Su configuración quedó desactivada."
                    : ChatColor.YELLOW + "Aevian quedó desactivado; no había una entidad activa.");
            case "status", "estado" -> sender.sendMessage(architect.status());
            case "respawn", "generar" -> sender.sendMessage(architect.spawnConfigured()
                    ? ChatColor.GREEN + "Aevian está materializado."
                    : ChatColor.RED + "No se pudo generar. Primero usa /aenpc architect create.");
            default -> sender.sendMessage(ChatColor.YELLOW + "/aenpc architect <create|remove|status|respawn>");
        }
    }

    private void help(CommandSender s){
        s.sendMessage(ChatColor.GOLD+"AETHERIUM NPC LIFE v"+plugin.getPluginMeta().getVersion());
        s.sendMessage(ChatColor.YELLOW+"/aenpc architect <create|remove|status|respawn>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc create <nombre> <profesion> | list | info <uuid>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc spawn <uuid> | despawn <uuid>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc profession <uuid> <rango> | military <uuid> <rango> | quality <uuid> <rango>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc role <uuid_npc> <especializacion> | role-list");
        s.sendMessage(ChatColor.YELLOW+"/aenpc faction <uuid> <nombre> | unit <uuid> <nombre>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc social <uuid_npc> <libre|esclavizado|liberado|fugado|rebelde>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc order <uuid> <seguir|guardar|patrullar|detener>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc route <uuid> <add|list|clear>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc battle <uuid_unidad> <asalto|mantener|retirada>");
        s.sendMessage(ChatColor.YELLOW+"/aenpc strategy <enable|disable|status|log> <uuid_unidad>");
        campaignHelp(s);
        formationHelp(s);
        s.sendMessage(ChatColor.GRAY+"Profesiones: "+Arrays.stream(Profession.values()).map(Enum::name).collect(Collectors.joining(", ")));
    }
}