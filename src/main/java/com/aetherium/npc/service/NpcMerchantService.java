package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.model.Profession;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

/** Right-click merchant NPC menus backed by the server-authoritative Economy API. */
public final class NpcMerchantService implements Listener {
    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private final NamespacedKey itemKey;
    private volatile Object provider;
    private volatile Class<?> apiType;

    public NpcMerchantService(AetheriumNpcPlugin plugin, NpcRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        this.itemKey = new NamespacedKey(plugin, "merchant_item");
    }

    @EventHandler public void onMerchantInteract(PlayerInteractEntityEvent event) {
        NpcProfile profile = repository.findByEntityId(event.getRightClicked().getUniqueId()).orElse(null);
        if (profile == null || profile.getProfession() != Profession.MERCHANT
                || profile.getMerchantShopId() == null || profile.getMerchantShopId().isBlank()) return;
        event.setCancelled(true);
        openShop(event.getPlayer(), profile);
    }

    private void openShop(Player player, NpcProfile profile) {
        if (!connect()) {
            player.sendMessage(ChatColor.RED + "El mercado de este comerciante no está disponible.");
            return;
        }
        String shopId = profile.getMerchantShopId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Method stockMethod = apiType.getMethod("stockSnapshot", String.class);
                Method quoteMethod = apiType.getMethod("quote", String.class, String.class,
                        long.class, long.class, long.class);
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
                            Object quote = quoteMethod.invoke(provider, shopId, entry.getKey(), 1L, 0L, 0L);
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
                Method purchase = apiType.getMethod("purchase", UUID.class, String.class, String.class,
                        long.class, long.class, long.class);
                Object receipt = purchase.invoke(provider, player.getUniqueId(), holder.shopId, material, quantity, 0L, 0L);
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
