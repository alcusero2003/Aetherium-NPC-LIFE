package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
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
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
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
    private static final String DIALOGUE_CHANNEL = "aetherium:npc_dialogue";
    private static final String ACTION_CHANNEL = "aetherium:npc_action";
    private static final int PROTOCOL = 1;
    private static final int OPEN = 0;
    private static final int REPLY = 1;
    private static final int CLOSE = 2;
    private static final int MAX_CUSTOM = 4;

    private static final class Session {
        private final UUID npcId;
        private int line;
        private long lastAction;
        private Session(UUID npcId) { this.npcId = npcId; }
    }

    private record Button(String id, String label) { }

    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private final NpcOrderService orders;
    private final NpcMerchantService merchants;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private YamlConfiguration texts;

    public NpcDialogueService(AetheriumNpcPlugin plugin, NpcRepository repository,
                              NpcOrderService orders, NpcMerchantService merchants) {
        this.plugin = plugin;
        this.repository = repository;
        this.orders = orders;
        this.merchants = merchants;
        var messenger = plugin.getServer().getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, DIALOGUE_CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, ACTION_CHANNEL, this);
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "dialogos.yml");
        if (!file.exists()) plugin.saveResource("dialogos.yml", false);
        texts = YamlConfiguration.loadConfiguration(file);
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
                    + ". Calidad: " + profile.getQualityRank().replace('_', ' ') + ". Facción: " + readable(profile.getFaction()) + ".");
            case "trade" -> merchants.trade(player, profile);
            case "follow" -> {
                profile.setOwnerId(player.getUniqueId());
                order(player, profile, npc, NpcOrderType.FOLLOW, player, text("respuestas.seguir", "¡Voy contigo!"));
            }
            case "stay" -> order(player, profile, npc, NpcOrderType.GUARD, npc,
                    text("respuestas.quedarse", "Me quedo aquí."));
            default -> custom(profile, action).ifPresent(command -> player.performCommand(command));
        }
    }

    private void order(Player player, NpcProfile profile, Entity npc, NpcOrderType type, Entity point, String answer) {
        orders.issue(profile, type, point.getLocation());
        try {
            repository.save();
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo guardar la orden del NPC: " + exception.getMessage());
        }
        send(player, REPLY, profile, npc, answer);
    }

    private List<Button> buttons(Player player, NpcProfile profile, Entity npc) {
        List<Button> result = new ArrayList<>();
        result.add(new Button("talk", text("botones.hablar", "Hablar")));
        if (merchants.canTrade(profile)) result.add(new Button("trade", text("botones.comerciar", "Comerciar")));
        result.add(new Button("info", text("botones.info", "¿Quién eres?")));
        // Dar órdenes: el dueño del NPC, o un administrador si no tiene dueño.
        boolean mine = player.getUniqueId().equals(profile.getOwnerId())
                || profile.getOwnerId() == null && player.hasPermission("aetherium.npc.admin");
        if (mine && npc instanceof Mob) {
            result.add(new Button("follow", text("botones.seguir", "Sígueme")));
            result.add(new Button("stay", text("botones.quedarse", "Quédate aquí")));
        }
        List<Map<?, ?>> extra = customList(profile);
        for (int i = 0; i < Math.min(MAX_CUSTOM, extra.size()); i++) {
            if (extra.get(i).get("texto") instanceof String label) result.add(new Button("c" + i, label));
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
            out.writeByte(buttons.size());
            for (Button button : buttons) {
                out.writeUTF(button.id());
                out.writeUTF(cut(button.label(), 32));
            }
            out.flush();
            player.sendPluginMessage(plugin, DIALOGUE_CHANNEL, bytes.toByteArray());
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo enviar el diálogo de " + profile.getName());
        }
    }
}
