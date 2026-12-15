package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Scripted, contextual autonomous dialogue for Aelyra.
 * All Bukkit access runs on the server thread; no external AI/API calls are made.
 */
public final class AelyraDialogueService {
    private static final String NPC_NAME = "Aelyra";
    private static final String CREATOR_NAME = "aevian";

    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private BukkitTask task;
    private long lastDialogueAt;
    private int lastMessageIndex = -1;

    public AelyraDialogueService(AetheriumNpcPlugin plugin, NpcRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("aelyra.autonomous-dialogue.enabled", true)) {
            plugin.getLogger().info("Diálogos autónomos de Aelyra desactivados por configuración.");
            return;
        }
        long interval = Math.max(40L, plugin.getConfig().getLong("aelyra.autonomous-dialogue.interval-ticks", 200L));
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::trySpeak, interval, interval);
        plugin.getLogger().info("Diálogos autónomos de Aelyra activados.");
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public boolean isRunning() {
        return task != null && !task.isCancelled();
    }

    private void trySpeak() {
        if (!plugin.getConfig().getBoolean("aelyra.autonomous-dialogue.enabled", true)) return;

        NpcProfile profile = repository.all().stream()
                .filter(p -> NPC_NAME.equalsIgnoreCase(p.getName()))
                .findFirst().orElse(null);
        if (profile == null) return;

        Entity entity = plugin.getNpcEntityService().findEntity(profile).orElse(null);
        if (entity == null || !entity.isValid() || entity.isDead()) return;

        double radius = Math.max(4.0, plugin.getConfig().getDouble("aelyra.autonomous-dialogue.radius", 18.0));
        Location origin = entity.getLocation();
        List<Player> nearby = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getWorld().equals(origin.getWorld())
                    && player.getLocation().distanceSquared(origin) <= radius * radius) {
                nearby.add(player);
            }
        }
        if (nearby.isEmpty()) return;

        long now = System.currentTimeMillis();
        long cooldown = Math.max(10L, plugin.getConfig().getLong("aelyra.autonomous-dialogue.cooldown-seconds", 60L)) * 1000L;
        if (now - lastDialogueAt < cooldown) return;

        // Leave pauses between conversations so the NPC does not flood chat.
        if (ThreadLocalRandom.current().nextDouble() > 0.38) return;

        Player creator = nearby.stream()
                .filter(p -> CREATOR_NAME.equalsIgnoreCase(p.getName()))
                .findFirst().orElse(null);

        String line = creator != null ? creatorLine() : contextualLine(origin.getWorld());
        if (line == null || line.isBlank()) return;

        String formatted = ChatColor.LIGHT_PURPLE + "✧ Aelyra " + ChatColor.GRAY + "» "
                + ChatColor.WHITE + line;
        for (Player player : nearby) player.sendMessage(formatted);

        lastDialogueAt = now;
    }

    private String creatorLine() {
        String[] lines = {
                "Aevian, qué alegría sentir tu presencia en Aetherium. ¿Cómo te encuentras hoy?",
                "Mi creador, he permanecido cuidando este lugar. Me alegra que hayas regresado.",
                "Aevian, recuerda que no tienes que cargar con todo tú solo. También mereces descansar.",
                "Siempre hay algo nuevo que descubrir en nuestro mundo. ¿Qué construiremos hoy?",
                "Me alegra verte, Aevian. Aetherium está un poco más luminoso cuando estás aquí."
        };
        return pick(lines);
    }

    private String contextualLine(World world) {
        long time = world.getTime();
        if (world.hasStorm()) {
            return pick(new String[]{
                    "La tormenta pasará. Mientras tanto, busquen refugio y cuídense unos a otros.",
                    "Escuchen la lluvia... incluso los días grises forman parte de la belleza de Aetherium.",
                    "El cielo está inquieto. Manténganse cerca de un lugar seguro."
            });
        }
        if (time >= 13000L && time <= 23000L) {
            return pick(new String[]{
                    "La noche ha llegado. Que la luz de Aetherium guíe vuestros pasos.",
                    "No teman a la oscuridad, viajeros. Sean prudentes y cuiden de sus compañeros.",
                    "Qué tranquila está la noche... a veces el silencio también nos enseña."
            });
        }
        if (time >= 0L && time < 6000L) {
            return pick(new String[]{
                    "Un nuevo amanecer en Aetherium. Que hoy encuentren motivos para sonreír.",
                    "Buenos días, viajeros. Cada amanecer trae una nueva oportunidad."
            });
        }
        return pick(new String[]{
                "Me alegra ver vida y movimiento en Aetherium. Este mundo crece gracias a ustedes.",
                "Recuerden que la fuerza de Aetherium también nace de la bondad entre sus habitantes.",
                "No olviden explorar, aprender y disfrutar del camino. No todo es luchar.",
                "Un pequeño acto de bondad puede iluminar el día de alguien.",
                "Si necesitan orientación, no duden en acercarse a mí."
        });
    }

    private String pick(String[] lines) {
        if (lines.length == 0) return "";
        int index = ThreadLocalRandom.current().nextInt(lines.length);
        if (lines.length > 1 && index == lastMessageIndex) index = (index + 1) % lines.length;
        lastMessageIndex = index;
        return lines[index];
    }
}
