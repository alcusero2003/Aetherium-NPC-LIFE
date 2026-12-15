package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Reproduce el discurso de bienvenida de Aelyra una sola vez por jugador.
 * El registro se conserva entre reinicios del servidor.
 */
public final class AelyraWelcomeService implements Listener {
    private static final String NPC_NAME = "Aelyra";

    private static final List<String> WELCOME_LINES = Arrays.asList(
            "¡Ohhh! ¡Espera un momento...! ¿Tenemos una nueva visita?",
            "¡Je, je! ¡Qué alegría! ¡Ven, ven! No te quedes ahí, querido viajero. ¡Déjame ser la primera en darte la bienvenida!",
            "¡BIENVENIDO A AETHERIUM!",
            "No imaginas lo bonito que es ver un nuevo rostro entre nosotros. Cada persona que llega trae consigo un mundo entero de sueños, ideas y posibilidades... y ahora tengo uno nuevo que descubrir: ¡el tuyo!",
            "Dime, ¿qué aventuras te esperan? ¿Serás de los que recorren tierras lejanas sin mirar atrás? ¿De los que construyen maravillas con sus propias manos? ¿O quizás de los que encuentran su felicidad haciendo sonreír a los demás?",
            "¡Ay, ahora me has dejado con muchísima curiosidad!",
            "Pero no quiero adelantarme. Quiero que seas tú quien me muestre, con tus decisiones y tus acciones, la persona en la que deseas convertirte.",
            "Yo soy Aelyra, y tengo el privilegio de cuidar estas tierras. Pero hoy no quiero hablarte de mis deberes ni de antiguas historias... ¡hoy quiero celebrar tu llegada!",
            "Espero que encuentres amigos que te hagan reír, aventuras que aceleren tu corazón y un rincón de este mundo al que puedas llamar hogar.",
            "Y cuando necesites una palabra amable, un consejo o simplemente alguien con quien conversar, puedes venir a verme. ¡Me encantará recibirte!",
            "AETHERIUM: TU DESTINO NO ESTÁ ESCRITO, TU HISTORIA AÚN NO HA SIDO CONTADA. FORJA TU CAMINO, DESAFÍA LO IMPOSIBLE Y DEJA UNA HUELLA QUE NI LA ETERNIDAD PUEDA BORRAR.",
            "¡Cuídate mucho, querido viajero!",
            "Que las estrellas iluminen tus pasos y que nunca te falten motivos para sonreír.",
            "¡BIENVENIDO A AETHERIUM!",
            "¡Y ahora ve, ve! ¡Tengo muchas ganas de descubrir qué maravillosa historia vas a escribir!"
    );

    private final AetheriumNpcPlugin plugin;
    private final NpcRepository npcRepository;
    private final File dataFile;
    private final YamlConfiguration data;
    private final Set<UUID> welcomed = new HashSet<>();

    public AelyraWelcomeService(AetheriumNpcPlugin plugin, NpcRepository npcRepository) {
        this.plugin = plugin;
        this.npcRepository = npcRepository;
        this.dataFile = new File(plugin.getDataFolder(), "aelyra-welcomed.yml");
        this.data = YamlConfiguration.loadConfiguration(dataFile);
        for (String key : data.getConfigurationSection("welcomed") == null
                ? Set.<String>of()
                : data.getConfigurationSection("welcomed").getKeys(false)) {
            try {
                welcomed.add(UUID.fromString(key));
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("UUID inválido en aelyra-welcomed.yml: " + key);
            }
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!plugin.getConfig().getBoolean("aelyra.first-join-welcome.enabled", true)) return;

        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        if (welcomed.contains(playerId)) return;

        boolean aelyraExists = npcRepository.all().stream()
                .anyMatch(profile -> NPC_NAME.equalsIgnoreCase(profile.getName()));
        if (!aelyraExists) {
            plugin.getLogger().warning("No se envió la bienvenida: no existe un perfil NPC llamado Aelyra.");
            return;
        }

        long delay = Math.max(0L, plugin.getConfig().getLong("aelyra.first-join-welcome.delay-ticks", 40L));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player joiningPlayer = Bukkit.getPlayer(playerId);
            if (joiningPlayer == null || !joiningPlayer.isOnline() || welcomed.contains(playerId)) return;

            final int[] lineIndex = {0};
            long interval = Math.max(20L, plugin.getConfig().getLong("aelyra.first-join-welcome.line-interval-ticks", 40L));
            BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!joiningPlayer.isOnline()) {
                    // No se registra como recibido si abandona durante el discurso.
                    return;
                }
                if (lineIndex[0] >= WELCOME_LINES.size()) {
                    welcomed.add(playerId);
                    data.set("welcomed." + playerId, true);
                    saveData();
                    return;
                }

                String message = ChatColor.LIGHT_PURPLE + "✧ Aelyra "
                        + ChatColor.GRAY + "» " + ChatColor.WHITE + WELCOME_LINES.get(lineIndex[0]++);
                Bukkit.broadcastMessage(message);

                if (lineIndex[0] >= WELCOME_LINES.size()) {
                    welcomed.add(playerId);
                    data.set("welcomed." + playerId, true);
                    saveData();
                }
            }, 0L, interval);

            // Evita dejar una tarea activa si el jugador se desconecta.
            Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!joiningPlayer.isOnline() && !task.isCancelled()) task.cancel();
            }, 20L, 20L);
        }, delay);
    }

    private void saveData() {
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
                throw new IOException("No se pudo crear la carpeta de datos del plugin.");
            }
            data.save(dataFile);
        } catch (IOException exception) {
            plugin.getLogger().severe("No se pudo guardar el registro de bienvenidas de Aelyra: " + exception.getMessage());
        }
    }
}
