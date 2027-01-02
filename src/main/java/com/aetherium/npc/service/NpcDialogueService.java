package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.MilitaryRole;
import com.aetherium.npc.model.NpcOrderType;
import com.aetherium.npc.model.Profession;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;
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
import java.lang.reflect.InvocationTargetException;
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
    private static final String DIALOGUE_CHANNEL = "aetherium:npc_dialogue_v3";
    private static final String CHAT_CHANNEL = "aetherium:npc_chat";
    private static final String ACTION_CHANNEL = "aetherium:npc_action";
    private static final int PROTOCOL = 3;
    private static final int OPEN = 0;
    private static final int REPLY = 1;
    private static final int CLOSE = 2;
    /** Aviso del juego (no lo dice el NPC). */
    private static final int NOTICE = 3;
    private static final int MAX_MESSAGE = 200;
    private static final int MAX_CUSTOM = 8;
    private static final int MAX_ROUTE = 16;
    /** Pestañas de la ventana. */
    private static final int DEAL = 0;
    private static final int FOLLOWING = 1;
    private static final int ROUTE = 2;
    private static final int MILITARY = 3;

    private static final class Session {
        private final UUID npcId;
        private long lastAction;
        private long confirmDismiss;
        private boolean thinking;
        /** Aldeano común (sin perfil guardado) con el que se está hablando. */
        private NpcProfile visitor;
        private Session(UUID npcId) { this.npcId = npcId; }
    }

    private record Button(String id, String label, int tab) { }

    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private final NpcOrderService orders;
    private final NpcMerchantService merchants;
    private final NamespacedKey naturalKey;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final NpcFriendship friendship;
    private final NpcAiService ai;
    /** NPC cuyo contrato se está cobrando, para que no lo contraten dos a la vez. */
    private final java.util.Set<UUID> hiring = new java.util.HashSet<>();
    private YamlConfiguration texts;

    public NpcDialogueService(AetheriumNpcPlugin plugin, NpcRepository repository,
                              NpcOrderService orders, NpcMerchantService merchants) {
        this.plugin = plugin;
        this.repository = repository;
        this.orders = orders;
        this.merchants = merchants;
        this.naturalKey = new NamespacedKey(plugin, "aldeano_natural");
        this.friendship = new NpcFriendship(plugin);
        this.ai = new NpcAiService(plugin);
        var messenger = plugin.getServer().getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, DIALOGUE_CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, ACTION_CHANNEL, this);
        messenger.registerIncomingPluginChannel(plugin, CHAT_CHANNEL, this);
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::holdStill, 5L, 5L);
    }

    /** Mientras conversan, un NPC sin orden no se va paseando: se queda y mira al jugador. */
    private void holdStill() {
        sessions.forEach((playerId, session) -> {
            Player player = Bukkit.getPlayer(playerId);
            NpcProfile profile = profile(session);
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
        if (ai != null) ai.reload();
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
        Entity clicked = event.getRightClicked();
        Player player = event.getPlayer();
        if (!handles(player)) return;
        NpcProfile profile = repository.findByEntityId(clicked.getUniqueId()).orElse(null);
        NpcProfile visitor = null;
        // Un aldeano común (aunque esté contratado) solo conversa agachado: el clic normal sigue siendo el del juego.
        if (profile == null || natural(clicked)) {
            if (!(clicked instanceof Villager villager) || !wantsToTalk(player, villager, event.getHand())) return;
            if (profile == null) profile = visitor = visitor(villager);
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Session session = new Session(profile.getId());
        session.visitor = visitor;
        sessions.put(player.getUniqueId(), session);
        friendship.talked(player.getUniqueId(), profile.getId());
        boolean greet = ai.enabled() && ai.greets() && ai.limit(player.getUniqueId()).isEmpty();
        session.thinking = greet;
        send(player, OPEN, profile, event.getRightClicked(), "");
        if (greet) answer(player, session, profile, "(" + player.getName()
                + " se acerca a hablarte. Salúdalo en una frase.)", false);
    }

    private boolean natural(Entity entity) {
        return entity.getPersistentDataContainer().has(naturalKey, PersistentDataType.BYTE);
    }

    private boolean wantsToTalk(Player player, Villager villager, EquipmentSlot hand) {
        if (!player.isSneaking() || !texts.getBoolean("aldeanos.conversar", true) || villager.hasMetadata("NPC")) return false;
        // Con etiqueta, correa o huevo en la mano se respeta lo que hace el juego.
        var held = player.getInventory().getItemInMainHand().getType();
        return held != org.bukkit.Material.NAME_TAG && held != org.bukkit.Material.LEAD && !held.name().endsWith("_SPAWN_EGG");
    }

    /** Perfil temporal de un aldeano común; solo se guarda si alguien lo contrata. */
    private NpcProfile visitor(Villager villager) {
        String[] names = texts.getStringList("aldeanos.nombres").toArray(String[]::new);
        String name = villager.getCustomName() != null ? villager.getCustomName()
                : names.length == 0 ? "Aldeano" : names[Math.floorMod(villager.getUniqueId().hashCode(), names.length)];
        Profession profession = switch (villager.getProfession().getKey().getKey()) {
            case "farmer" -> Profession.FARMER;
            case "armorer", "toolsmith", "weaponsmith" -> Profession.BLACKSMITH;
            case "cleric" -> Profession.HEALER;
            case "butcher" -> Profession.COOK;
            case "mason" -> Profession.BUILDER;
            case "cartographer" -> Profession.EXPLORER;
            default -> Profession.NONE;
        };
        NpcProfile profile = new NpcProfile(villager.getUniqueId(), name, profession);
        profile.setEntityId(villager.getUniqueId());
        profile.setWorldName(villager.getWorld().getName());
        var at = villager.getLocation();
        profile.setX(at.getX());
        profile.setY(at.getY());
        profile.setZ(at.getZ());
        return profile;
    }

    private NpcProfile profile(Session session) {
        return repository.find(session.npcId).orElse(session.visitor);
    }

    /** Guarda lo conversado antes de apagar el plugin. */
    public void shutdown() {
        ai.save();
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }

    @Override public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (CHAT_CHANNEL.equals(channel)) {
            onChat(player, message);
            return;
        }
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

        NpcProfile profile = profile(session);
        Entity npc = near(player, profile);
        if (npc == null) return;
        // Solo se aceptan los botones que este jugador tiene ahora mismo.
        if (buttons(player, profile, npc).stream().noneMatch(button -> button.id().equals(action))) return;

        switch (action) {
            case "trade" -> {
                // El mercado reemplaza la ventana: la conversación termina aquí.
                sessions.remove(player.getUniqueId());
                merchants.trade(player, profile);
            }
            case "hire" -> hire(player, profile);
            case "dismiss" -> {
                if (now - session.confirmDismiss > 5000L) {
                    session.confirmDismiss = now;
                    notice(player, profile, npc, "Pulsa Despedir otra vez para confirmar. No se devuelve el pago.");
                } else {
                    profile.setOwnerId(null);
                    profile.setCombatEnabled(false);
                    profile.setMilitaryRole(MilitaryRole.UNASSIGNED);
                    profile.setMilitaryRank("SIN_RANGO");
                    order(player, profile, npc, NpcOrderType.IDLE, null, profile.getName() + " ya no trabaja para ti.");
                    if (natural(npc)) release(session, profile, npc);
                }
            }
            case "gift" -> gift(player, profile, npc);
            case "status" -> notice(player, profile, npc, "Orden: " + orderName(profile.getOrderType())
                    + ". Ruta: " + profile.getRoutePoints().size() + " puntos. Rol: "
                    + profile.getMilitaryRole().displayName() + ". Rango militar: " + readable(profile.getMilitaryRank())
                    + ". Defensa: " + (profile.isCombatEnabled() ? "activada" : "desactivada")
                    + ". Lealtad: " + Math.round(profile.getLoyalty()) + "/100.");
            case "follow" -> {
                profile.setOwnerId(player.getUniqueId());
                order(player, profile, npc, NpcOrderType.FOLLOW, player.getLocation(), profile.getName() + " ahora te sigue.");
            }
            // Vigilar el sitio del jugador lo hace caminar hasta allí y quedarse.
            case "come" -> order(player, profile, npc, NpcOrderType.GUARD, player.getLocation(), profile.getName() + " va hacia ti.");
            case "stay" -> order(player, profile, npc, NpcOrderType.GUARD, npc.getLocation(), profile.getName() + " se queda aquí.");
            case "stop" -> order(player, profile, npc, NpcOrderType.IDLE, null, profile.getName() + " deja de cumplir órdenes.");
            case "route_add" -> {
                if (profile.getRoutePoints().size() >= MAX_ROUTE) {
                    notice(player, profile, npc, "La ruta ya tiene el máximo de " + MAX_ROUTE + " puntos.");
                } else {
                    var here = player.getLocation();
                    profile.addRoutePoint(new NpcRoutePoint(here.getWorld().getName(), here.getX(), here.getY(), here.getZ()));
                    save();
                    notice(player, profile, npc, "Punto " + profile.getRoutePoints().size() + " añadido a la ruta.");
                }
            }
            case "route_clear" -> {
                profile.clearRoutePoints();
                save();
                notice(player, profile, npc, "Ruta borrada.");
            }
            case "patrol" -> {
                if (profile.getRoutePoints().size() < 2) {
                    notice(player, profile, npc, "Marca al menos 2 puntos de ruta primero.");
                } else {
                    order(player, profile, npc, NpcOrderType.PATROL, npc.getLocation(), profile.getName() + " empieza la ronda.");
                }
            }
            case "enlist" -> {
                profile.setMilitaryRole(MilitaryRole.INFANTRY);
                profile.setMilitaryRank("RECLUTA");
                save();
                notice(player, profile, npc, profile.getName() + " se alista como recluta de infantería.");
            }
            case "discharge" -> {
                profile.setMilitaryRole(MilitaryRole.UNASSIGNED);
                profile.setMilitaryRank("SIN_RANGO");
                profile.setCombatEnabled(false);
                save();
                notice(player, profile, npc, profile.getName() + " queda licenciado.");
            }
            case "role" -> {
                MilitaryRole[] roles = MilitaryRole.values();
                int next = profile.getMilitaryRole().ordinal() % (roles.length - 1) + 1;
                profile.setMilitaryRole(roles[next]);
                save();
                notice(player, profile, npc, "Nuevo rol: " + roles[next].displayName() + ".");
            }
            case "defend" -> {
                profile.setCombatEnabled(!profile.isCombatEnabled());
                save();
                notice(player, profile, npc, profile.getName() + (profile.isCombatEnabled()
                        ? " atacará a los monstruos cercanos." : " deja de pelear."));
            }
            default -> custom(profile, action).ifPresent(command -> player.performCommand(command));
        }
    }

    /** La entidad del NPC si el jugador sigue cerca; si no, cierra la conversación. */
    private Entity near(Player player, NpcProfile profile) {
        Entity npc = profile == null || profile.getEntityId() == null ? null : Bukkit.getEntity(profile.getEntityId());
        if (npc != null && npc.isValid() && npc.getWorld().equals(player.getWorld())
                && npc.getLocation().distanceSquared(player.getLocation()) <= 64.0) return npc;
        sessions.remove(player.getUniqueId());
        close(player);
        player.sendMessage(ChatColor.GRAY + "Te alejaste demasiado para seguir hablando.");
        return null;
    }

    private void onChat(Player player, byte[] message) {
        if (message.length > 1024) return;
        String text;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            if (in.readUnsignedByte() != PROTOCOL) return;
            text = in.readUTF().replace("§", "").replaceAll("\\p{Cntrl}", " ").trim();
        } catch (IOException exception) {
            return;
        }
        Session session = sessions.get(player.getUniqueId());
        if (session == null || text.isEmpty()) return;
        NpcProfile profile = profile(session);
        Entity npc = near(player, profile);
        if (npc == null) return;
        if (!ai.enabled()) {
            notice(player, profile, npc, "La IA de los NPC está desactivada en este servidor.");
            return;
        }
        if (session.thinking) {
            notice(player, profile, npc, "Espera a que termine de responder.");
            return;
        }
        String refusal = ai.limit(player.getUniqueId());
        if (!refusal.isEmpty()) {
            notice(player, profile, npc, refusal);
            return;
        }
        session.thinking = true;
        answer(player, session, profile, text.substring(0, Math.min(MAX_MESSAGE, text.length())), true);
    }

    private void answer(Player player, Session session, NpcProfile profile, String message, boolean remember) {
        ai.ask(player.getUniqueId(), profile.getId(), persona(player, profile), message, remember, reply -> {
            session.thinking = false;
            // La respuesta llega tarde si el jugador cerró la ventana o habla con otro NPC.
            if (!player.isOnline() || sessions.get(player.getUniqueId()) != session) return;
            Entity npc = profile.getEntityId() == null ? null : Bukkit.getEntity(profile.getEntityId());
            if (npc == null) return;
            if (reply == null) notice(player, profile, npc, "La IA no está disponible ahora. Avisa a un administrador.");
            else send(player, REPLY, profile, npc, reply);
        });
    }

    private String persona(Player player, NpcProfile profile) {
        StringBuilder text = new StringBuilder(ai.instructions()
                .replace("{nombre}", profile.getName())
                .replace("{profesion}", profile.getProfession().displayName())
                .replace("{jugador}", player.getName()));
        ConfigurationSection own = section(profile);
        if (own != null && own.isString("personalidad")) text.append("\nTu personalidad: ").append(own.getString("personalidad"));
        int points = friendship.points(player.getUniqueId(), profile.getId());
        text.append("\nTu relación con el jugador: ").append(NpcFriendship.level(points)).append(" (").append(points)
                .append(" de 100). Con desconocidos eres más reservado.");
        if (player.getUniqueId().equals(profile.getOwnerId())) text.append("\nAhora trabajas para este jugador.");
        if (!"NINGUNA".equalsIgnoreCase(profile.getFaction())) text.append("\nFacción: ").append(profile.getFaction());
        if (profile.getMilitaryRole() != MilitaryRole.UNASSIGNED)
            text.append("\nSirves como ").append(profile.getMilitaryRole().displayName()).append('.');
        var time = player.getWorld().getTime();
        text.append("\nAhora es de ").append(time < 12000 ? "día" : "noche").append(player.getWorld().hasStorm() ? " y llueve." : ".");
        return text.toString();
    }

    private void hire(Player player, NpcProfile profile) {
        if (profile.getOwnerId() != null || !hiring.add(profile.getId())) return;
        long price = Math.max(0L, texts.getLong("contratar.precio", 500L));
        UUID playerId = player.getUniqueId();
        UUID npcId = profile.getId();
        if (price == 0) {
            hired(playerId, profile, 0);
            return;
        }
        Object economy = null;
        Class<?> api = null;
        var economyPlugin = Bukkit.getPluginManager().getPlugin("AetheriumEconomy");
        if (economyPlugin != null && economyPlugin.isEnabled()) {
            try {
                api = Class.forName("com.aetherium.economy.api.EconomyApi", true, economyPlugin.getClass().getClassLoader());
                var registration = Bukkit.getServicesManager().getRegistration(api);
                if (registration != null) economy = registration.getProvider();
            } catch (ClassNotFoundException exception) {
                plugin.getLogger().warning("Esta versión de AetheriumEconomy no ofrece EconomyApi.");
            }
        }
        if (economy == null) {
            hiring.remove(npcId);
            tell(player, profile, "La economía no está disponible; no se puede contratar.");
            return;
        }
        Object provider = economy;
        Class<?> type = api;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String failure = null;
            try {
                type.getMethod("transfer", UUID.class, UUID.class, long.class, String.class)
                        .invoke(provider, playerId, npcId, price, "contrato-npc");
            } catch (InvocationTargetException exception) {
                failure = exception.getCause() instanceof IllegalStateException cause ? cause.getMessage() : "error de la economía";
                if (!(exception.getCause() instanceof IllegalStateException))
                    plugin.getLogger().warning("No se pudo cobrar el contrato: " + exception.getCause());
            } catch (ReflectiveOperationException exception) {
                failure = "error de la economía";
                plugin.getLogger().warning("No se pudo cobrar el contrato: " + exception);
            }
            String reason = failure;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (reason == null) {
                    hired(playerId, profile, price);
                } else {
                    hiring.remove(npcId);
                    Player online = Bukkit.getPlayer(playerId);
                    if (online != null) tell(online, profile, "No se pudo contratar: " + reason + ".");
                }
            });
        });
    }

    private void hired(UUID playerId, NpcProfile profile, long price) {
        hiring.remove(profile.getId());
        if (repository.find(profile.getId()).isEmpty()) {
            // Aldeano común: pasa a tener perfil para poder recibir órdenes.
            Entity entity = Bukkit.getEntity(profile.getEntityId());
            if (entity instanceof Villager villager) {
                villager.getPersistentDataContainer().set(naturalKey, PersistentDataType.BYTE, (byte) 1);
                villager.setPersistent(true);
                villager.setRemoveWhenFarAway(false);
            }
            repository.add(profile);
        }
        profile.setOwnerId(playerId);
        save();
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) tell(player, profile, "Contrataste a " + profile.getName()
                + (price > 0 ? " por " + price + " AC." : "."));
    }

    /** El aldeano despedido vuelve a ser uno común. */
    private void release(Session session, NpcProfile profile, Entity npc) {
        npc.getPersistentDataContainer().remove(naturalKey);
        repository.remove(profile.getId());
        session.visitor = profile;
    }

    /** Aviso en la ventana si sigue abierta con este NPC; si no, en el chat del juego. */
    private void tell(Player player, NpcProfile profile, String text) {
        Session session = sessions.get(player.getUniqueId());
        Entity npc = profile.getEntityId() == null ? null : Bukkit.getEntity(profile.getEntityId());
        if (session != null && session.npcId.equals(profile.getId()) && npc != null) notice(player, profile, npc, text);
        else player.sendMessage(ChatColor.GRAY + text);
    }

    private void notice(Player player, NpcProfile profile, Entity npc, String text) {
        send(player, NOTICE, profile, npc, text);
    }

    /** Entrega una unidad del objeto de la mano, solo si está en la lista de regalos. */
    private void gift(Player player, NpcProfile profile, Entity npc) {
        ItemStack held = player.getInventory().getItemInMainHand();
        int value = held.isEmpty() ? 0 : texts.getInt("regalos." + held.getType().name(), 0);
        // Los objetos con nombre propio, encantados o con datos no se aceptan para no perderlos por error.
        if (value <= 0 || held.hasItemMeta()) {
            notice(player, profile, npc, "Ten en la mano un regalo: pan, manzana, flor, pastel, esmeralda o diamante.");
            return;
        }
        long wait = friendship.giftWait(player.getUniqueId(), profile.getId(), texts.getInt("regalo_espera_minutos", 60));
        if (wait > 0) {
            notice(player, profile, npc, "Ya le diste un regalo hace poco. Vuelve en " + wait + " min.");
            return;
        }
        held.setAmount(held.getAmount() - 1);
        friendship.gift(player.getUniqueId(), profile.getId(), value);
        notice(player, profile, npc, profile.getName() + " acepta tu regalo. Amistad +" + value + ".");
    }

    private void save() {
        try {
            repository.save();
        } catch (IOException exception) {
            plugin.getLogger().warning("No se pudo guardar el NPC: " + exception.getMessage());
        }
    }

    private void order(Player player, NpcProfile profile, Entity npc, NpcOrderType type, Location point, String answer) {
        orders.issue(profile, type, point);
        save();
        // Al detenerlo, que no siga caminando hacia el destino anterior.
        if (type == NpcOrderType.IDLE && npc instanceof Mob mob) mob.getPathfinder().stopPathfinding();
        notice(player, profile, npc, answer);
    }

    private List<Button> buttons(Player player, NpcProfile profile, Entity npc) {
        List<Button> result = new ArrayList<>();
        if (merchants.canTrade(profile)) result.add(new Button("trade", text("botones.comerciar", "Comerciar"), DEAL));
        boolean hired = player.getUniqueId().equals(profile.getOwnerId());
        if (profile.getOwnerId() == null && npc instanceof Mob) {
            long price = texts.getLong("contratar.precio", 500L);
            result.add(new Button("hire", text("botones.contratar", "Contratar")
                    + (price > 0 ? " " + price + " AC" : ""), DEAL));
        }
        if (hired) result.add(new Button("dismiss", text("botones.despedir", "Despedir"), DEAL));
        result.add(new Button("gift", text("botones.regalar", "Dar regalo"), DEAL));
        result.add(new Button("status", text("botones.estado", "Estado"), DEAL));
        List<Map<?, ?>> extra = customList(profile);
        for (int i = 0; i < Math.min(MAX_CUSTOM, extra.size()); i++) {
            if (extra.get(i).get("texto") instanceof String label) result.add(new Button("c" + i, label, DEAL));
        }
        // Órdenes: quien lo contrató, o un administrador si no tiene dueño.
        boolean mine = hired || profile.getOwnerId() == null && player.hasPermission("aetherium.npc.admin");
        if (mine && npc instanceof Mob) {
            result.add(new Button("follow", text("botones.seguir", "Sígueme"), FOLLOWING));
            result.add(new Button("come", text("botones.venir", "Ven aquí"), FOLLOWING));
            result.add(new Button("stay", text("botones.quedarse", "Quédate aquí"), FOLLOWING));
            result.add(new Button("stop", text("botones.detener", "Detente"), FOLLOWING));
            result.add(new Button("route_add", text("botones.marcar_ruta", "Marcar punto"), ROUTE));
            result.add(new Button("patrol", text("botones.patrullar", "Patrullar"), ROUTE));
            result.add(new Button("route_clear", text("botones.borrar_ruta", "Borrar ruta"), ROUTE));
            if (profile.getMilitaryRole() == MilitaryRole.UNASSIGNED) {
                result.add(new Button("enlist", text("botones.alistar", "Alistar"), MILITARY));
            } else {
                result.add(new Button("discharge", text("botones.licenciar", "Licenciar"), MILITARY));
                result.add(new Button("role", text("botones.rol", "Cambiar rol"), MILITARY));
            }
            result.add(new Button("defend", profile.isCombatEnabled()
                    ? text("botones.no_defender", "No pelear") : text("botones.defender", "Defender"), MILITARY));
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
            Session session = sessions.get(player.getUniqueId());
            out.writeByte((ai.enabled() ? 1 : 0) | (session != null && session.thinking ? 2 : 0));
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
