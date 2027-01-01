package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.Profession;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Right-click merchant menus with a Fabric catalog and legacy Bukkit inventory fallback. */
public final class NpcMerchantService implements Listener, PluginMessageListener {
    private static final String BUY_CHANNEL = "aetherium:market_buy";
    private static final String CATALOG_CHANNEL = "aetherium:market_catalog";
    private static final String RESULT_CHANNEL = "aetherium:market_result";
    private static final int PROTOCOL = 1;
    private static final long SESSION_LIFETIME_MS = 5 * 60_000L;

    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private final NamespacedKey itemKey;
    private final Map<UUID, ShopSession> sessions = new ConcurrentHashMap<>();
    private volatile Object provider;
    private volatile Class<?> apiType;
    private java.util.function.Predicate<Player> dialogue = player -> false;

    private record ShopSession(String shopId, UUID npcEntityId, String worldId, long expiresAt) { }
    private record ResolvedShop(String shopId, String worldId) { }
    private record CatalogItem(String key, long stock, long unitPrice) { }

    public NpcMerchantService(AetheriumNpcPlugin plugin, NpcRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        this.itemKey = new NamespacedKey(plugin, "merchant_item");
        var messenger = plugin.getServer().getMessenger();
        messenger.registerIncomingPluginChannel(plugin, BUY_CHANNEL, this);
        messenger.registerOutgoingPluginChannel(plugin, CATALOG_CHANNEL);
        messenger.registerOutgoingPluginChannel(plugin, RESULT_CHANNEL);
    }

    @EventHandler public void onMerchantInteract(PlayerInteractEntityEvent event) {
        // Con el mod Visual el mercado se abre desde el botón "Comerciar" del diálogo.
        if (dialogue.test(event.getPlayer())) return;
        NpcProfile profile = repository.findByEntityId(event.getRightClicked().getUniqueId()).orElse(null);
        if (profile == null || profile.getProfession() != Profession.MERCHANT) return;
        ResolvedShop shop = resolveShop(profile);
        if (shop == null) return;
        if (shop.worldId() != null && !shop.worldId().isBlank()
                && !shop.worldId().equalsIgnoreCase(event.getRightClicked().getWorld().getName())) {
            event.getPlayer().sendMessage(ChatColor.RED + "Este mercado pertenece al mundo " + shop.worldId() + ".");
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (player.getListeningPluginChannels().contains(BUY_CHANNEL)) openFabricShop(player, profile, shop);
        else openShop(player, profile, shop);
    }

    boolean canTrade(NpcProfile profile) {
        return profile.getProfession() == Profession.MERCHANT && resolveShop(profile) != null;
    }

    /** Abre el mercado desde el diálogo, con las mismas comprobaciones que el clic derecho. */
    void trade(Player player, NpcProfile profile) {
        ResolvedShop shop = resolveShop(profile);
        if (shop == null) return;
        if (shop.worldId() != null && !shop.worldId().isBlank()
                && !shop.worldId().equalsIgnoreCase(player.getWorld().getName())) {
            player.sendMessage(ChatColor.RED + "Este mercado pertenece al mundo " + shop.worldId() + ".");
            return;
        }
        openShop(player, profile, shop);
    }

    public void setDialogue(java.util.function.Predicate<Player> handles) {
        this.dialogue = handles;
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }

    private void openFabricShop(Player player, NpcProfile profile, ResolvedShop shop) {
        if (!connect()) {
            sendResult(player, false, "El mercado de este comerciante no está disponible.");
            return;
        }
        String shopId = shop.shopId();
        UUID npcEntityId = profile.getEntityId();
        ShopSession session = new ShopSession(shopId, npcEntityId, shop.worldId(),
                System.currentTimeMillis() + SESSION_LIFETIME_MS);
        sessions.put(player.getUniqueId(), session);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Method stockMethod = apiType.getMethod("stockSnapshot", String.class);
                Method quoteMethod = apiType.getMethod("quote", String.class, String.class, long.class);
                @SuppressWarnings("unchecked")
                Map<String, Long> stock = (Map<String, Long>) stockMethod.invoke(provider, shopId);
                List<CatalogItem> items = new ArrayList<>();
                for (Map.Entry<String, Long> entry : stock.entrySet()) {
                    if (entry.getValue() <= 0 || Material.matchMaterial(entry.getKey()) == null) continue;
                    Object quote = quoteMethod.invoke(provider, shopId, entry.getKey(), 1L);
                    long price = ((Number) quote.getClass().getMethod("unitPriceAc").invoke(quote)).longValue();
                    items.add(new CatalogItem(entry.getKey(), entry.getValue(), price));
                    if (items.size() >= 54) break;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline() && session.equals(sessions.get(player.getUniqueId())))
                        sendCatalog(player, shopId, profile.getName(), items);
                });
            } catch (ReflectiveOperationException ex) {
                Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) sendResult(player, false, "No se pudo cargar el mercado: " + safeMessage(cause));
                });
            }
        });
    }

    private void sendCatalog(Player player, String shopId, String merchantName, List<CatalogItem> items) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(PROTOCOL);
            out.writeUTF(shopId);
            out.writeUTF(merchantName.length() > 48 ? merchantName.substring(0, 48) : merchantName);
            out.writeByte(Math.min(54, items.size()));
            for (CatalogItem item : items.subList(0, Math.min(54, items.size()))) {
                out.writeUTF(item.key());
                out.writeLong(item.stock());
                out.writeLong(item.unitPrice());
            }
            out.flush();
            player.sendPluginMessage(plugin, CATALOG_CHANNEL, bytes.toByteArray());
        } catch (IOException ex) {
            plugin.getLogger().warning("No se pudo serializar el catálogo de " + shopId);
        }
    }

    @Override public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!BUY_CHANNEL.equals(channel)) return;
        ShopSession session = sessions.get(player.getUniqueId());
        if (session == null || System.currentTimeMillis() > session.expiresAt()) {
            sessions.remove(player.getUniqueId());
            sendResult(player, false, "La sesión del mercado expiró. Vuelve a hablar con el comerciante.");
            return;
        }
        final String requestedShop;
        final String item;
        final long quantity;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            int version = in.readUnsignedByte();
            if (version != PROTOCOL) {
                sendResult(player, false, "Versión de protocolo de mercado incompatible.");
                return;
            }
            requestedShop = in.readUTF();
            item = in.readUTF();
            quantity = in.readLong();
            if (in.available() != 0 || quantity < 1 || quantity > 16
                    || !item.matches("[A-Z0-9_]{1,64}") || !session.shopId().equals(requestedShop)) {
                sendResult(player, false, "Solicitud de compra inválida.");
                return;
            }
        } catch (IOException ex) {
            sendResult(player, false, "Paquete de compra incompleto.");
            return;
        }

        Entity npc = session.npcEntityId() == null ? null : Bukkit.getEntity(session.npcEntityId());
        if (npc == null || !npc.isValid() || !npc.getWorld().equals(player.getWorld())
                || (session.worldId() != null && !session.worldId().isBlank()
                    && !session.worldId().equalsIgnoreCase(npc.getWorld().getName()))
                || npc.getLocation().distanceSquared(player.getLocation()) > 64.0) {
            sessions.remove(player.getUniqueId());
            sendResult(player, false, "Debes estar cerca del comerciante para comprar.");
            return;
        }
        if (!connect()) {
            sendResult(player, false, "El servicio de Economía no está disponible.");
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Method purchase = apiType.getMethod("purchase", UUID.class, String.class, String.class, long.class);
                Object receipt = purchase.invoke(provider, player.getUniqueId(), requestedShop, item, quantity);
                long total = ((Number) receipt.getClass().getMethod("totalPriceAc").invoke(receipt)).longValue();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) return;
                    sendResult(player, true, "Compra confirmada: " + quantity + "x " + item + " por " + total
                            + " AC. Reclama con /tienda reclamar.");
                    NpcProfile profile = repository.findByEntityId(session.npcEntityId()).orElse(null);
                    if (profile != null && session.equals(sessions.get(player.getUniqueId())))
                        openFabricShop(player, profile, new ResolvedShop(requestedShop, session.worldId()));
                });
            } catch (ReflectiveOperationException ex) {
                Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) sendResult(player, false, "Compra rechazada: " + safeMessage(cause));
                });
            }
        });
    }

    private void sendResult(Player player, boolean success, String message) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(PROTOCOL);
            out.writeBoolean(success);
            out.writeUTF(message.length() > 240 ? message.substring(0, 240) : message);
            out.flush();
            player.sendPluginMessage(plugin, RESULT_CHANNEL, bytes.toByteArray());
        } catch (IOException ex) {
            plugin.getLogger().warning("No se pudo enviar el resultado del mercado a " + player.getUniqueId());
        }
    }

    private static String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) return "error interno";
        return message.length() > 120 ? message.substring(0, 120) : message;
    }

    private void openShop(Player player, NpcProfile profile, ResolvedShop shop) {
        if (!connect()) {
            player.sendMessage(ChatColor.RED + "El mercado de este comerciante no está disponible.");
            return;
        }
        String shopId = shop.shopId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Method stockMethod = apiType.getMethod("stockSnapshot", String.class);
                Method quoteMethod = apiType.getMethod("quote", String.class, String.class, long.class);
                @SuppressWarnings("unchecked")
                Map<String, Long> stock = (Map<String, Long>) stockMethod.invoke(provider, shopId);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) return;
                    ShopHolder holder = new ShopHolder(shopId);
                    int size = Math.max(9, Math.min(54, ((int)Math.ceil(Math.max(1, stock.size()) / 9.0)) * 9));
                    Inventory inventory = Bukkit.createInventory(holder, size,
                            ChatColor.DARK_PURPLE + "Mercado: " + profile.getName());
                    holder.inventory = inventory;
                    int slot = 0;
                    for (Map.Entry<String, Long> entry : stock.entrySet()) {
                        if (entry.getValue() <= 0 || slot >= size) continue;
                        Material material = Material.matchMaterial(entry.getKey());
                        if (material == null || material.isAir()) continue;
                        try {
                            Object quote = quoteMethod.invoke(provider, shopId, entry.getKey(), 1L);
                            long price = ((Number) quote.getClass().getMethod("unitPriceAc").invoke(quote)).longValue();
                            ItemStack icon = new ItemStack(material);
                            ItemMeta meta = icon.getItemMeta();
                            meta.setDisplayName(ChatColor.GOLD + entry.getKey());
                            meta.setLore(java.util.List.of(ChatColor.YELLOW + "Precio: " + price + " AC",
                                    ChatColor.GRAY + "Existencias: " + entry.getValue(),
                                    ChatColor.GREEN + "Click: comprar 1",
                                    ChatColor.GRAY + "Shift + click: comprar hasta 16"));
                            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, entry.getKey());
                            icon.setItemMeta(meta);
                            inventory.setItem(slot++, icon);
                        } catch (ReflectiveOperationException ex) {
                            plugin.getLogger().warning("No se pudo cotizar " + entry.getKey() + " en " + shopId);
                        }
                    }
                    if (slot == 0) player.sendMessage(ChatColor.GRAY + "Este comerciante no tiene existencias disponibles.");
                    player.openInventory(inventory);
                });
            } catch (ReflectiveOperationException ex) {
                plugin.getLogger().warning("No se pudo consultar el mercado " + shopId + ": " + ex.getMessage());
                Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(ChatColor.RED + "No se pudo cargar el mercado."));
            }
        });
    }

    @EventHandler public void onShopClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ShopHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String material = clicked.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        if (material == null) return;
        long quantity = event.isShiftClick() ? 16L : 1L;
        player.closeInventory();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Method purchase = apiType.getMethod("purchase", UUID.class, String.class, String.class, long.class);
                Object receipt = purchase.invoke(provider, player.getUniqueId(), holder.shopId, material, quantity);
                long total = ((Number) receipt.getClass().getMethod("totalPriceAc").invoke(receipt)).longValue();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) player.sendMessage(ChatColor.GREEN + "Compra confirmada: "
                            + quantity + "x " + material + " por " + total + " AC. Usa /tienda reclamar para recibirlo.");
                });
            } catch (ReflectiveOperationException ex) {
                Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) player.sendMessage(ChatColor.RED + "Compra cancelada: " + cause.getMessage());
                });
            }
        });
    }

    private ResolvedShop resolveShop(NpcProfile profile) {
        String explicitlyLinked = profile.getMerchantShopId();
        if (explicitlyLinked != null && !explicitlyLinked.isBlank())
            return new ResolvedShop(explicitlyLinked, null);

        var civilizations = Bukkit.getPluginManager().getPlugin("AETHERIUM-CIVILIZATIONS");
        if (civilizations == null || !civilizations.isEnabled()) return null;
        try {
            Object markets = civilizations.getClass().getMethod("markets").invoke(civilizations);
            Method lookup = markets.getClass().getMethod("forMerchantNpc", String.class);
            java.util.Optional<?> found = (java.util.Optional<?>) lookup.invoke(markets, profile.getId().toString());
            if (found.isEmpty() && profile.getEntityId() != null)
                found = (java.util.Optional<?>) lookup.invoke(markets, profile.getEntityId().toString());
            if (found.isEmpty()) return null;
            Object merchantShop = found.get();
            String shopId = (String) merchantShop.getClass().getMethod("shopId").invoke(merchantShop);
            String worldId = (String) merchantShop.getClass().getMethod("worldId").invoke(merchantShop);
            if (shopId == null || shopId.isBlank()) return null;
            return new ResolvedShop(shopId, worldId);
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().warning("No se pudo resolver el mercado de civilización para NPC "
                    + profile.getId() + ": " + ex.getMessage());
            return null;
        }
    }

    private boolean connect() {
        if (provider != null) return true;
        var economy = Bukkit.getPluginManager().getPlugin("AetheriumEconomy");
        if (economy == null || !economy.isEnabled()) return false;
        try {
            Class<?> api = Class.forName("com.aetherium.economy.shop.NpcMarketApi", true, economy.getClass().getClassLoader());
            RegisteredServiceProvider<?> registration = Bukkit.getServicesManager().getRegistration(api);
            if (registration == null) return false;
            apiType = api;
            provider = registration.getProvider();
            return true;
        } catch (ClassNotFoundException ex) {
            plugin.getLogger().warning("No se encontró la API de mercados de Economy: " + ex.getMessage());
            return false;
        }
    }

    private static final class ShopHolder implements InventoryHolder {
        private final String shopId;
        private Inventory inventory;
        private ShopHolder(String shopId) { this.shopId = shopId; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
