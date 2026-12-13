package com.aetherium.npc.command;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.Profession;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.io.IOException;
import java.util.UUID;

public final class NpcCommand implements CommandExecutor {
    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;

    public NpcCommand(AetheriumNpcPlugin plugin, NpcRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("aetherium.npc.admin")) {
            sender.sendMessage(ChatColor.RED + "No tienes permiso para administrar NPC.");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            help(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "create" -> create(sender, args);
            case "list" -> list(sender);
            case "info" -> info(sender, args);
            default -> help(sender);
        }
        return true;
    }

    private void create(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.YELLOW + "Uso: /aenpc create <nombre> <profesion>");
            return;
        }
        Profession profession = Profession.parse(args[2]).orElse(null);
        if (profession == null) {
            sender.sendMessage(ChatColor.RED + "Profesión desconocida. Ejemplo: BLACKSMITH, MINER, FARMER, SOLDIER, ADVENTURER.");
            return;
        }

        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length - 1));
        if (name.isBlank()) {
            sender.sendMessage(ChatColor.RED + "El nombre no puede estar vacío.");
            return;
        }

        NpcProfile profile = new NpcProfile(UUID.randomUUID(), name, profession);
        repository.add(profile);
        try {
            repository.save();
        } catch (IOException exception) {
            sender.sendMessage(ChatColor.RED + "No se pudo guardar el NPC: " + exception.getMessage());
            plugin.getLogger().severe("Error guardando NPC: " + exception.getMessage());
            return;
        }

        sender.sendMessage(ChatColor.GREEN + "Perfil NPC creado: " + ChatColor.WHITE + name);
        sender.sendMessage(ChatColor.GRAY + "ID: " + profile.getId());
        sender.sendMessage(ChatColor.GRAY + "Profesión: " + profession.displayName()
                + " | Rango inicial: " + profile.getProfessionalRank());
        sender.sendMessage(ChatColor.YELLOW + "Este comando crea el perfil persistente; la entidad física y su editor se implementarán en el siguiente módulo.");
    }

    private void list(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "NPC registrados: " + repository.size());
        repository.all().stream().limit(20).forEach(profile ->
                sender.sendMessage(ChatColor.GRAY + "- " + profile.getName() + " ["
                        + profile.getProfession().name() + "] " + profile.getId()));
    }

    private void info(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.YELLOW + "Uso: /aenpc info <uuid>");
            return;
        }
        try {
            UUID id = UUID.fromString(args[1]);
            repository.find(id).ifPresentOrElse(profile -> {
                sender.sendMessage(ChatColor.GOLD + "NPC: " + profile.getName());
                sender.sendMessage(ChatColor.GRAY + "Profesión/rango: " + profile.getProfession().displayName()
                        + " / " + profile.getProfessionalRank());
                sender.sendMessage(ChatColor.GRAY + "Militar: " + profile.getMilitaryRank()
                        + " | Calidad: " + profile.getQualityRank());
                sender.sendMessage(ChatColor.GRAY + "Estado: " + profile.getSocialStatus()
                        + " | Lealtad: " + profile.getLoyalty());
                sender.sendMessage(ChatColor.GRAY + "Facción/unidad: " + profile.getFaction()
                        + " / " + profile.getUnit());
            }, () -> sender.sendMessage(ChatColor.RED + "No existe un NPC con ese UUID."));
        } catch (IllegalArgumentException exception) {
            sender.sendMessage(ChatColor.RED + "UUID inválido.");
        }
    }

    private void help(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "AETHERIUM NPC LIFE v" + plugin.getPluginMeta().getVersion());
        sender.sendMessage(ChatColor.YELLOW + "/aenpc create <nombre> <profesion>");
        sender.sendMessage(ChatColor.YELLOW + "/aenpc list");
        sender.sendMessage(ChatColor.YELLOW + "/aenpc info <uuid>");
        sender.sendMessage(ChatColor.GRAY + "Profesiones: " + java.util.Arrays.stream(Profession.values())
                .map(Enum::name).collect(java.util.stream.Collectors.joining(", ")));
    }
}
