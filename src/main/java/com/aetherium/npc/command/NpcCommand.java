package com.aetherium.npc.command;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.Profession;
import com.aetherium.npc.model.ProgressionCatalog;
import com.aetherium.npc.service.NpcEntityService;
import com.aetherium.npc.service.NpcProgressionService;
import com.aetherium.npc.service.NpcOrderService;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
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

    public NpcCommand(AetheriumNpcPlugin plugin, NpcRepository repository,
                      NpcEntityService entities, NpcProgressionService progression, NpcOrderService orders) {
        this.plugin = plugin;
        this.repository = repository;
        this.entities = entities;
        this.progression = progression;
        this.orders = orders;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("aetherium.npc.admin")) {
            sender.sendMessage(ChatColor.RED + "No tienes permiso para administrar NPC.");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) { help(sender); return true; }

        switch (args[0].toLowerCase()) {
            case "create" -> create(sender, args);
            case "list" -> list(sender);
            case "info" -> info(sender, args);
            case "spawn" -> spawn(sender, args);
            case "despawn" -> despawn(sender, args);
            case "profession" -> setRank(sender, args, "profession");
            case "military" -> setRank(sender, args, "military");
            case "quality" -> setRank(sender, args, "quality");
            case "faction" -> setTextField(sender, args, "faction");
            case "unit" -> setTextField(sender, args, "unit");
            case "order" -> order(sender, args);
            default -> help(sender);
        }
        return true;
    }

    private void create(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.YELLOW + "Uso: /aenpc create <nombre> <profesion>");
            return;
        }
        Profession profession = Profession.parse(args[args.length - 1]).orElse(null);
        if (profession == null) {
            sender.sendMessage(ChatColor.RED + "Profesión desconocida. Usa /aenpc help.");
            return;
        }
        String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length - 1)).trim();
        if (name.isBlank()) { sender.sendMessage(ChatColor.RED + "Nombre vacío."); return; }

        NpcProfile profile = new NpcProfile(UUID.randomUUID(), name, profession);
        repository.add(profile);
        save(sender);
        sender.sendMessage(ChatColor.GREEN + "Perfil creado: " + name + " | ID: " + profile.getId());
        sender.sendMessage(ChatColor.GRAY + "Usa /aenpc spawn " + profile.getId() + " para materializarlo.");
    }

    private void spawn(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Este comando solo puede ejecutarlo un jugador.");
            return;
        }
        NpcProfile profile = find(sender, args);
        if (profile == null) return;
        if (entities.findEntity(profile).isPresent()) {
            sender.sendMessage(ChatColor.YELLOW + "Este NPC ya tiene una entidad activa.");
            return;
        }
        Location location = player.getLocation();
        entities.spawn(profile, location).ifPresentOrElse(entity -> {
            save(sender);
            sender.sendMessage(ChatColor.GREEN + "NPC materializado: " + profile.getName()
                    + " (" + entity.getUniqueId() + ")");
        }, () -> sender.sendMessage(ChatColor.RED + "No se pudo generar la entidad en este mundo."));
    }

    private void despawn(CommandSender sender, String[] args) {
        NpcProfile profile = find(sender, args);
        if (profile == null) return;
        boolean removed = entities.remove(profile);
        save(sender);
        sender.sendMessage(removed ? ChatColor.GREEN + "Entidad retirada; perfil conservado."
                : ChatColor.YELLOW + "No había una entidad activa. El perfil se conserva.");
    }

    private void setRank(CommandSender sender, String[] args, String type) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.YELLOW + "Uso: /aenpc " + type + " <uuid> <rango>");
            return;
        }
        NpcProfile profile = find(sender, args);
        if (profile == null) return;
        String value = String.join("_", Arrays.copyOfRange(args, 2, args.length));
        String normalized;
        if (type.equals("profession")) normalized = progression.professionalRank(value).orElse(null);
        else if (type.equals("military")) normalized = progression.militaryRank(value).orElse(null);
        else normalized = progression.qualityRank(value).orElse(null);

        if (normalized == null) {
            sender.sendMessage(ChatColor.RED + "Rango inválido. Disponibles: " +
                    (type.equals("profession") ? ProgressionCatalog.PROFESSIONAL :
                    type.equals("military") ? ProgressionCatalog.MILITARY : ProgressionCatalog.QUALITY));
            return;
        }
        switch (type) {
            case "profession" -> progression.setProfessionalRank(profile, normalized);
            case "military" -> progression.setMilitaryRank(profile, normalized);
            case "quality" -> progression.setQualityRank(profile, normalized);
        }
        save(sender);
        sender.sendMessage(ChatColor.GREEN + "Rango " + type + " actualizado a " + normalized + ".");
    }

    private void setTextField(CommandSender sender, String[] args, String field) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.YELLOW + "Uso: /aenpc " + field + " <uuid> <valor>");
            return;
        }
        NpcProfile profile = find(sender, args);
        if (profile == null) return;
        String value = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
        if (value.isBlank()) { sender.sendMessage(ChatColor.RED + "Valor vacío."); return; }
        if (field.equals("faction")) profile.setFaction(value);
        else profile.setUnit(value);
        save(sender);
        sender.sendMessage(ChatColor.GREEN + field + " actualizado: " + value);
    }

    private void order(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.YELLOW + "Uso: /aenpc order <uuid> <seguir|guardar|patrullar|detener>");
            return;
        }
        NpcProfile profile = find(sender, args);
        if (profile == null) return;
        NpcOrderType order = NpcOrderType.parse(args[2]).orElse(null);
        if (order == null) {
            sender.sendMessage(ChatColor.RED + "Orden desconocida. Usa seguir, guardar, patrullar o detener.");
            return;
        }
        Location point = sender instanceof Player player ? player.getLocation() : null;
        if (order != NpcOrderType.IDLE && point == null) {
            sender.sendMessage(ChatColor.RED + "Debes ejecutar esta orden dentro del juego.");
            return;
        }
        if (order == NpcOrderType.FOLLOW && sender instanceof Player player) profile.setOwnerId(player.getUniqueId());
        orders.issue(profile, order, point);
        save(sender);
        sender.sendMessage(ChatColor.GREEN + "Orden " + order + " asignada a " + profile.getName() + ".");
    }

    private NpcProfile find(CommandSender sender, String[] args) {
        if (args.length < 2) { sender.sendMessage(ChatColor.YELLOW + "Debes indicar el UUID del NPC."); return null; }
        try {
            NpcProfile profile = repository.find(UUID.fromString(args[1])).orElse(null);
            if (profile == null) sender.sendMessage(ChatColor.RED + "NPC no encontrado.");
            return profile;
        } catch (IllegalArgumentException exception) {
            sender.sendMessage(ChatColor.RED + "UUID inválido.");
            return null;
        }
    }

    private void list(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "NPC registrados: " + repository.size());
        repository.all().stream().limit(30).forEach(profile ->
                sender.sendMessage(ChatColor.GRAY + "- " + profile.getName() + " | "
                        + profile.getProfession().name() + " | " + profile.getId()));
    }

    private void info(CommandSender sender, String[] args) {
        NpcProfile profile = find(sender, args);
        if (profile == null) return;
        sender.sendMessage(ChatColor.GOLD + "NPC: " + profile.getName() + " [" + profile.getId() + "]");
        sender.sendMessage(ChatColor.GRAY + "Profesión: " + profile.getProfession().displayName()
                + " | rango: " + profile.getProfessionalRank() + " | EXP: " + profile.getProfessionExperience());
        sender.sendMessage(ChatColor.GRAY + "Militar: " + profile.getMilitaryRank()
                + " | calidad: " + profile.getQualityRank() + " | EXP: " + profile.getMilitaryExperience());
        sender.sendMessage(ChatColor.GRAY + "Facción/unidad: " + profile.getFaction() + " / " + profile.getUnit());
        sender.sendMessage(ChatColor.GRAY + "Estado: " + profile.getSocialStatus() + " | lealtad: " + profile.getLoyalty());
        sender.sendMessage(ChatColor.GRAY + "Orden: " + profile.getOrderType() + " | punto: " + profile.getOrderWorld());
        sender.sendMessage(ChatColor.GRAY + "Entidad: " + (profile.getEntityId() == null ? "no generada" : profile.getEntityId()));
    }

    private void save(CommandSender sender) {
        try { repository.save(); }
        catch (IOException exception) {
            sender.sendMessage(ChatColor.RED + "Error guardando datos NPC: " + exception.getMessage());
            plugin.getLogger().severe("Error guardando datos NPC: " + exception.getMessage());
        }
    }

    private void help(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "AETHERIUM NPC LIFE v" + plugin.getPluginMeta().getVersion());
        sender.sendMessage(ChatColor.YELLOW + "/aenpc create <nombre> <profesion> | list | info <uuid>");
        sender.sendMessage(ChatColor.YELLOW + "/aenpc spawn <uuid> | despawn <uuid>");
        sender.sendMessage(ChatColor.YELLOW + "/aenpc profession <uuid> <rango>");
        sender.sendMessage(ChatColor.YELLOW + "/aenpc military <uuid> <rango> | quality <uuid> <rango>");
        sender.sendMessage(ChatColor.YELLOW + "/aenpc faction <uuid> <nombre> | unit <uuid> <nombre>");
        sender.sendMessage(ChatColor.YELLOW + "/aenpc order <uuid> <seguir|guardar|patrullar|detener>");
        sender.sendMessage(ChatColor.GRAY + "Profesiones: " + Arrays.stream(Profession.values())
                .map(Enum::name).collect(Collectors.joining(", ")));
    }
}
