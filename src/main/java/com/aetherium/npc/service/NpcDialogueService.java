package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.NpcRoutePoint;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversación con los NPC para quien tiene el mod AETHERIUM Visual. El cliente solo dibuja:
 * los botones disponibles y lo que hace cada uno se deciden aquí. Sin el mod, el clic derecho
 * sigue funcionando como antes.
 */
public final class NpcDialogueService implements Listener, PluginMessageListener {
    private static final String DIALOGUE_CHANNEL = "aetherium:npc_dialogue_v2";
    private static final String ACTION_CHANNEL = "aetherium:npc_action";
    private static final int PROTOCOL = 2;
    private static final int OPEN = 0;
    private static final int REPLY = 1;
    private static final int CLOSE = 2;
    private static final int MAX_CUSTOM = 8;
    private static final int MAX_ROUTE = 16;
    /** Pestañas de la ventana. */
    private static final int CHAT = 0;
    private static final int ORDERS = 1;
    private static final int MORE = 2;

    private static final class Session {
        private final UUID npcId;
        private int line;
        private long lastAction;
        private Session(UUID npcId) { this.npcId = npcId; }
    }

    private record Button(String id, String label, int tab) { }

    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private final NpcOrderService orders;
    private final NpcMerchantService merchants;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final NpcFriendship friendship;
    private YamlConfiguration texts;

    public NpcDialogueService(AetheriumNpcPlugin plugin, NpcRepository repository,
                              NpcOrderService orders, NpcMerchantService merchants) {
        this.plugin = plugin;
        this.repository = repository;
        this.orders = orders;
        this.merchants = merchants;
        this.friendship = new NpcFriendship(plugin);
        var messenger = plugin.getServer().getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, DIALOGUE_CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, ACTION_CHANNEL, this);
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::holdStill, 5L, 5L);
    }

    /** Mientras conversan, un NPC sin orden no se va paseando: se queda y mira al jugador. */
    private void holdStill() {
        sessions.forEach((playerId, session) -> {
            Player player = Bukkit.getPlayer(playerId);
            NpcProfile profile = repository.find(session.npcId).orElse(null);
            if (player == null || profile == null || profile.getEntityId() == null) return;
            if (profile.getOrderType() != NpcOrderType.IDLE) return;
            if (Bukkit.getEntity(profile.getEntityId()) instanceof Mob mob && mob.getWorld().equals(player.getWorld())
                    && mob.getLocation().distanceSquared(player.getLocation()) <= 64.0) {
                mob.getPathfinder().stopPathfinding();
                mob.lookAt(player);
            }
        });
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "dialogos.yml");
        if (!file.exists()) plugin.saveResource("dialogos.yml", false);
        texts = YamlConfiguration.loadConfiguration(file);
        // Un dialogos.yml de una versión anterior toma de aquí lo que le falte.
        try (var in = plugin.getResource("dialogos.yml")) {
            if (in != null) texts.setDefaults(YamlConfiguration.loadConfiguration(
                    new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudieron leer los textos por defecto: " + exception.getMessage());
        }
    }

    /** Verdadero si el clic derecho de este jugador abre el diálogo en vez del comportamiento anterior. */
    public boolean handles(Player player) {
        return texts.getBoolean("activado", true)
                && player.getListeningPluginChannels().contains(DIALOGUE_CHANNEL);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        NpcProfile profile = repository.findByEntityId(event.getRightClicked().getUniqueId()).orElse(null);
        if (profile == null || !handles(event.getPlayer())) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        sessions.put(player.getUniqueId(), new Session(profile.getId()));
        friendship.talked(player.getUniqueId(), profile.getId());
        send(player, OPEN, profile, event.getRightClicked(), greeting(profile));
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }

    @Override public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!ACTION_CHANNEL.equals(channel) || message.length > 64) return;
        String action;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            if (in.readUnsignedByte() != PROTOCOL) return;
            action = in.readUTF();
        } catch (IOException exception) {
            return;
        }
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return;
        if (action.equals("bye")) {
            sessions.remove(player.getUniqueId());
            return;
        }
        long now = System.currentTimeMillis();
        if (now - session.lastAction < 300L) return;
        session.lastAction = now;

        NpcProfile profile = repository.find(session.npcId).orElse(null);
        Entity npc = profile == null || profile.getEntityId() == null ? null : Bukkit.getEntity(profile.getEntityId());
        if (npc == null || !npc.isValid() || !npc.getWorld().equals(player.getWorld())
                || npc.getLocation().distanceSquared(player.getLocation()) > 64.0) {
            sessions.remove(player.getUniqueId());
            close(player);
            player.sendMessage(ChatColor.GRAY + "Te alejaste demasiado para seguir hablando.");
            return;
        }
        // Solo se aceptan los botones que este jugador tiene ahora mismo.
        if (buttons(player, profile, npc).stream().noneMatch(button -> button.id().equals(action))) return;

        switch (action) {
            case "talk" -> {
                List<String> lines = lines(profile, "frases");
                String line = lines.isEmpty() ? greeting(profile) : lines.get(session.line++ % lines.size());
                send(player, REPLY, profile, npc, line);
            }
            case "info" -> send(player, REPLY, profile, npc, "Soy " + profile.getName() + ". Profesión: "
                    + profile.getProfession().displayName() + ". Rango: " + readable(profile.getProfessionalRank())
                    + ". Calidad: " + profile.getQualityRank().replace('_', ' ') + ". Facción: "
                    + readable(profile.getFaction()) + ".");
            case "advice" -> send(player, REPLY, profile, npc, random(profile, "consejos"));
            case "rumor" -> send(player, REPLY, profile, npc, random(profile, "rumores"));
            case "story" -> send(player, REPLY, profile, npc, random(profile, "historia"));
            case "secret" -> send(player, REPLY, profile, npc,
                    friendship.points(player.getUniqueId(), profile.getId()) >= NpcFriendship.FRIEND
                            ? random(profile, "secretos")
                            : text("respuestas.sin_confianza", "Aún no nos conocemos lo suficiente."));
            case "trade" -> {
                // El mercado reemplaza la ventana: la conversación termina aquí.
                sessions.remove(player.getUniqueId());
                merchants.trade(player, profile);
            }
            case "gift" -> gift(player, profile, npc);
            case "status" -> send(player, REPLY, profile, npc, "Orden: " + orderName(profile.getOrderType())
                    + ". Puntos de ruta: " + profile.getRoutePoints().size()
                    + ". Defensa: " + (profile.isCombatEnabled() ? "activada" : "desactivada")
                    + ". Lealtad: " + Math.round(profile.getLoyalty()) + "/100.");
            case "follow" -> {
                profile.setOwnerId(player.getUniqueId());
                order(player, profile, npc, NpcOrderType.FOLLOW, player.getLocation(), "respuestas.seguir", "¡Voy contigo!");
            }
            // Vigilar el sitio del jugador lo hace caminar hasta allí y quedarse.
            case "come" -> order(player, profile, npc, NpcOrderType.GUARD, player.getLocation(), "respuestas.venir", "¡Ya voy!");
            case "stay" -> order(player, profile, npc, NpcOrderType.GUARD, npc.getLocation(), "respuestas.quedarse", "Me quedo aquí.");
            case "stop" -> order(player, profile, npc, NpcOrderType.IDLE, null, "respuestas.detener", "De acuerdo, paro.");
            case "route_add" -> {
                if (profile.getRoutePoints().size() >= MAX_ROUTE) {
                    send(player, REPLY, profile, npc, "Ya tengo " + MAX_ROUTE + " puntos, no recuerdo más.");
                } else {
                    var here = player.getLocation();
                    profile.addRoutePoint(new NpcRoutePoint(here.getWorld().getName(), here.getX(), here.getY(), here.getZ()));
                    save();
                    send(player, REPLY, profile, npc, "Anotado. Puntos de ruta: " + profile.getRoutePoints().size() + ".");
                }
            }
            case "route_clear" -> {
                profile.clearRoutePoints();
                save();
                send(player, REPLY, profile, npc, "Borré la ruta.");
            }
            case "patrol" -> {
                if (profile.getRoutePoints().size() < 2) {
                    send(player, REPLY, profile, npc, "Marca al menos 2 puntos de ruta primero.");
                } else {
                    order(player, profile, npc, NpcOrderType.PATROL, npc.getLocation(), "respuestas.patrullar", "Empiezo la ronda.");
                }
            }
            case "defend" -> {
                profile.setCombatEnabled(!profile.isCombatEnabled());
                save();
                send(player, REPLY, profile, npc, profile.isCombatEnabled()
                        ? "Atacaré a los monstruos cercanos." : "Dejo de pelear.");
            }
            default -> custom(profile, action).ifPresent(command -> player.performCommand(command));
        }
    }

    /** Entrega una unidad del objeto de la mano, solo si está en la lista de regalos. */
    private void gift(Player player, NpcProfile profile, Entity npc) {
        ItemStack held = player.getInventory().getItemInMainHand();
        int value = held.isEmpty() ? 0 : texts.getInt("regalos." + held.getType().name(), 0);
        // Los objetos con nombre propio, encantados o con datos no se aceptan para no perderlos por error.
        if (value <= 0 || held.hasItemMeta()) {
            send(player, REPLY, profile, npc, text("respuestas.regalo_no",
                    "Ten en la mano algo que me guste: pan, manzana, flor, pastel, esmeralda o diamante."));
            return;
        }
        long wait = friendship.giftWait(player.getUniqueId(), profile.getId(),
                texts.getInt("regalo_espera_minutos", 60));
        if (wait > 0) {
            send(player, REPLY, profile, npc, "Ya me diste un regalo hace poco. Vuelve en " + wait + " min.");
            return;
        }
        held.setAmount(held.getAmount() - 1);
        friendship.gift(player.getUniqueId(), profile.getId(), value);
        send(player, REPLY, profile, npc, text("respuestas.regalo_si", "¡Muchas gracias, {jugador}!"));
    }

    private void save() {
        try {
            repository.save();
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo guardar el NPC: " + exception.getMessage());
        }
    }

    private void order(Player player, NpcProfile profile, Entity npc, NpcOrderType type, Location point,
                       String answerPath, String fallback) {
        orders.issue(profile, type, point);
        save();
        // Al detenerlo, que no siga caminando hacia el destino anterior.
        if (type == NpcOrderType.IDLE && npc instanceof Mob mob) mob.getPathfinder().stopPathfinding();
        send(player, REPLY, profile, npc, text(answerPath, fallback));
    }

    private List<Button> buttons(Player player, NpcProfile profile, Entity npc) {
        List<Button> result = new ArrayList<>();
        result.add(new Button("talk", text("botones.hablar", "Hablar"), CHAT));
        if (merchants.canTrade(profile)) result.add(new Button("trade", text("botones.comerciar", "Comerciar"), CHAT));
        result.add(new Button("info", text("botones.info", "¿Quién eres?"), CHAT));
        result.add(new Button("advice", text("botones.consejo", "Dame un consejo"), CHAT));
        result.add(new Button("rumor", text("botones.rumores", "¿Qué se cuenta?"), CHAT));
        result.add(new Button("story", text("botones.historia", "Tu historia"), CHAT));
        result.add(new Button("secret", text("botones.secreto", "Un secreto"), CHAT));
        // Dar órdenes: el dueño del NPC, o un administrador si no tiene dueño.
        boolean mine = player.getUniqueId().equals(profile.getOwnerId())
                || profile.getOwnerId() == null && player.hasPermission("aetherium.npc.admin");
        if (mine && npc instanceof Mob) {
            result.add(new Button("follow", text("botones.seguir", "Sígueme"), ORDERS));
            result.add(new Button("come", text("botones.venir", "Ven aquí"), ORDERS));
            result.add(new Button("stay", text("botones.quedarse", "Quédate aquí"), ORDERS));
            result.add(new Button("stop", text("botones.detener", "Detente"), ORDERS));
            result.add(new Button("route_add", text("botones.marcar_ruta", "Marcar punto"), ORDERS));
            result.add(new Button("patrol", text("botones.patrullar", "Patrullar"), ORDERS));
            result.add(new Button("route_clear", text("botones.borrar_ruta", "Borrar ruta"), ORDERS));
            result.add(new Button("defend", profile.isCombatEnabled()
                    ? text("botones.no_defender", "No pelear") : text("botones.defender", "Defender"), ORDERS));
        }
        result.add(new Button("gift", text("botones.regalar", "Dar regalo"), MORE));
        result.add(new Button("status", text("botones.estado", "Estado"), MORE));
        List<Map<?, ?>> extra = customList(profile);
        for (int i = 0; i < Math.min(MAX_CUSTOM, extra.size()); i++) {
            if (extra.get(i).get("texto") instanceof String label) result.add(new Button("c" + i, label, MORE));
        }
        return result;
    }

    /** El comando sale siempre de dialogos.yml y lo ejecuta el jugador, con sus permisos. */
    private java.util.Optional<String> custom(NpcProfile profile, String action) {
        if (!action.matches("c[0-9]")) return java.util.Optional.empty();
        List<Map<?, ?>> extra = customList(profile);
        int index = action.charAt(1) - '0';
        if (index >= extra.size() || !(extra.get(index).get("comando") instanceof String command) || command.isBlank())
            return java.util.Optional.empty();
        return java.util.Optional.of(command.startsWith("/") ? command.substring(1) : command);
    }

    private List<Map<?, ?>> customList(NpcProfile profile) {
        ConfigurationSection own = section(profile);
        if (own != null && own.isList("botones")) return own.getMapList("botones");
        return texts.getMapList("por_profesion." + profile.getProfession().name() + ".botones");
    }

    private ConfigurationSection section(NpcProfile profile) {
        ConfigurationSection all = texts.getConfigurationSection("npcs");
        if (all == null) return null;
        for (String name : all.getKeys(false)) {
            if (key(name).equals(key(profile.getName()))) return all.getConfigurationSection(name);
        }
        return null;
    }

    /** Del NPC si lo define; si no, de su profesión; si no, las generales. */
    private List<String> lines(NpcProfile profile, String field) {
        ConfigurationSection own = section(profile);
        if (own != null && own.isList(field)) return own.getStringList(field);
        String path = "por_profesion." + profile.getProfession().name() + "." + field;
        if (texts.isList(path)) return texts.getStringList(path);
        return texts.getStringList("general." + field);
    }

    private String greeting(NpcProfile profile) {
        List<String> lines = lines(profile, "saludos");
        return lines.isEmpty() ? "Hola." : lines.get((int) (Math.random() * lines.size()));
    }

    private String random(NpcProfile profile, String field) {
        List<String> lines = lines(profile, field);
        return lines.isEmpty() ? "..." : lines.get((int) (Math.random() * lines.size()));
    }

    private static String orderName(NpcOrderType type) {
        return switch (type) {
            case FOLLOW -> "seguirte";
            case GUARD -> "vigilar un sitio";
            case PATROL -> "patrullar";
            case IDLE -> "ninguna";
        };
    }

    private String text(String path, String fallback) {
        return texts.getString(path, fallback);
    }

    /** Nombre del archivo de imagen: "Don José" pasa a "don_jose". */
    static String key(String name) {
        String plain = Normalizer.normalize(ChatColor.stripColor(name), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    private static String readable(String value) {
        return value == null ? "-" : value.replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    private static String cut(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    /** Cierra la ventana del cliente: mismo formato, sin contenido. */
    private void close(Player player) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(PROTOCOL);
            out.writeByte(CLOSE);
            out.writeInt(0);
            for (int i = 0; i < 4; i++) out.writeUTF("");
            out.writeByte(0);
            out.writeUTF("");
            out.writeByte(0);
            out.flush();
            player.sendPluginMessage(plugin, DIALOGUE_CHANNEL, bytes.toByteArray());
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo cerrar el diálogo de " + player.getName());
        }
    }

    private void send(Player player, int mode, NpcProfile profile, Entity npc, String line) {
        ConfigurationSection own = section(profile);
        String image = own != null && own.isString("imagen") ? own.getString("imagen") : key(profile.getName());
        List<Button> buttons = buttons(player, profile, npc);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(PROTOCOL);
            out.writeByte(mode);
            out.writeInt(npc.getEntityId());
            out.writeUTF(cut(image, 64));
            out.writeUTF(cut(profile.getName(), 48));
            out.writeUTF(cut(profile.getProfession().displayName(), 48));
            out.writeUTF(cut(line.replace("{jugador}", player.getName()), 600));
            int points = friendship.points(player.getUniqueId(), profile.getId());
            out.writeByte(points);
            out.writeUTF(NpcFriendship.level(points));
            out.writeByte(buttons.size());
            for (Button button : buttons) {
                out.writeUTF(button.id());
                out.writeUTF(cut(button.label(), 32));
                out.writeByte(button.tab());
            }
            out.flush();
            player.sendPluginMessage(plugin, DIALOGUE_CHANNEL, bytes.toByteArray());
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo enviar el diálogo de " + profile.getName());
        }
    }
}
