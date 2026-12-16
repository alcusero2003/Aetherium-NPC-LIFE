package com.aetherium.npc.net;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.aetherium.npc.model.MilitaryRole;
import com.aetherium.npc.model.NpcProfile;
import com.aetherium.npc.storage.NpcRepository;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridge for the AETHERIUM-VISUALS NPC menu protocol v1.
 * The wire format intentionally mirrors NpcNetworking on the Fabric client.
 */
public final class NpcMenuService implements PluginMessageListener {
    public static final String REQUEST_CHANNEL = "aetherium:npc_request";
    public static final String LIST_CHANNEL = "aetherium:npc_list";
    public static final String DETAIL_CHANNEL = "aetherium:npc_detail";
    private static final int PROTOCOL_VERSION = 1;
    private static final int PAGE_SIZE = 8;
    private static final long REQUEST_COOLDOWN_MS = 350L;

    private final AetheriumNpcPlugin plugin;
    private final NpcRepository repository;
    private final Map<UUID, Long> lastRequest = new ConcurrentHashMap<>();
    private boolean registered;

    public NpcMenuService(AetheriumNpcPlugin plugin, NpcRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    public void register() {
        if (registered) return;
        var messenger = plugin.getServer().getMessenger();
        messenger.registerIncomingPluginChannel(plugin, REQUEST_CHANNEL, this);
        messenger.registerOutgoingPluginChannel(plugin, LIST_CHANNEL);
        messenger.registerOutgoingPluginChannel(plugin, DETAIL_CHANNEL);
        registered = true;
        plugin.getLogger().info("Protocolo NPC v1 registrado para AETHERIUM-VISUALS.");
    }

    public void unregister() {
        if (!registered) return;
        var messenger = plugin.getServer().getMessenger();
        messenger.unregisterIncomingPluginChannel(plugin, REQUEST_CHANNEL, this);
        messenger.unregisterOutgoingPluginChannel(plugin, LIST_CHANNEL);
        messenger.unregisterOutgoingPluginChannel(plugin, DETAIL_CHANNEL);
        registered = false;
        lastRequest.clear();
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!REQUEST_CHANNEL.equals(channel) || message == null || message.length < 2) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            int version = in.readUnsignedByte();
            int operation = in.readUnsignedByte();
            if (version != PROTOCOL_VERSION) {
                sendStatus(player, operation, 4);
                return;
            }
            long now = System.currentTimeMillis();
            Long previous = lastRequest.put(player.getUniqueId(), now);
            if (previous != null && now - previous < REQUEST_COOLDOWN_MS) {
                sendStatus(player, operation, 5);
                return;
            }
            if (!player.hasPermission("aetherium.npc.view")) {
                sendStatus(player, operation, 1);
                return;
            }
            if (operation == 1) {
                int page = in.readUnsignedShort();
                String query = in.readUTF();
                int filter = in.readUnsignedByte();
                sendList(player, page, query, filter);
            } else if (operation == 2) {
                UUID id = new UUID(in.readLong(), in.readLong());
                sendDetail(player, id);
            }
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().fine("Solicitud NPC inválida de " + player.getName() + ": " + exception.getMessage());
        }
    }

    private void sendList(Player player, int requestedPage, String rawQuery, int filter) throws IOException {
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.length() > 32) query = query.substring(0, 32);
        List<NpcProfile> matches = new ArrayList<>();
        for (NpcProfile profile : repository.all()) {
            boolean military = isMilitary(profile);
            boolean loaded = plugin.getNpcEntityService().findEntity(profile).isPresent();
            if (filter == 1 && military) continue;
            if (filter == 2 && !military) continue;
            if (filter == 3 && !loaded) continue;
            if (!query.isEmpty()) {
                String haystack = (profile.getName() + " " + profile.getProfession().name() + " " + profile.getFaction())
                        .toLowerCase(Locale.ROOT);
                if (!haystack.contains(query)) continue;
            }
            matches.add(profile);
        }
        matches.sort(Comparator.comparing(NpcProfile::getName, String.CASE_INSENSITIVE_ORDER));
        int total = Math.min(matches.size(), 65535);
        int pages = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, total);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(PROTOCOL_VERSION);
            out.writeByte(0);
            out.writeShort(page);
            out.writeShort(pages);
            out.writeShort(total);
            out.writeByte(end - start);
            for (int i = start; i < end; i++) {
                NpcProfile profile = matches.get(i);
                Entity entity = plugin.getNpcEntityService().findEntity(profile).orElse(null);
                Location location = entity != null ? entity.getLocation() : null;
                out.writeLong(profile.getId().getMostSignificantBits());
                out.writeLong(profile.getId().getLeastSignificantBits());
                out.writeUTF(safe(profile.getName(), 64));
                out.writeUTF(safe(profile.getProfession().name(), 64));
                out.writeUTF(safe(profile.getFaction(), 64));
                out.writeUTF(safe(profile.getQualityRank(), 32));
                out.writeUTF(safe(profile.getOrderType().name(), 32));
                out.writeUTF(location != null && location.getWorld() != null
                        ? safe(location.getWorld().getName(), 64) : safe(profile.getWorldName(), 64));
                out.writeInt(location != null ? location.getBlockX() : (int) Math.floor(profile.getX()));
                out.writeInt(location != null ? location.getBlockY() : (int) Math.floor(profile.getY()));
                out.writeInt(location != null ? location.getBlockZ() : (int) Math.floor(profile.getZ()));
                out.writeByte((int) Math.round(Math.max(0.0, Math.min(100.0, profile.getLoyalty()))));
                out.writeBoolean(entity != null);
                out.writeBoolean(isMilitary(profile));
            }
        }
        player.sendPluginMessage(plugin, LIST_CHANNEL, bytes.toByteArray());
    }

    private void sendDetail(Player player, UUID id) throws IOException {
        NpcProfile profile = repository.find(id).orElse(null);
        if (profile == null) {
            sendStatus(player, 2, 3);
            return;
        }
        Entity entity = plugin.getNpcEntityService().findEntity(profile).orElse(null);
        Location location = entity != null ? entity.getLocation() : null;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(PROTOCOL_VERSION);
            out.writeByte(0);
            out.writeLong(profile.getId().getMostSignificantBits());
            out.writeLong(profile.getId().getLeastSignificantBits());
            out.writeUTF(safe(profile.getName(), 64));
            out.writeUTF(safe(profile.getProfession().name(), 64));
            out.writeUTF(safe(profile.getProfessionalRank(), 32));
            out.writeUTF(safe(profile.getMilitaryRank(), 32));
            out.writeUTF(safe(profile.getMilitaryRole() == null ? "UNASSIGNED" : profile.getMilitaryRole().name(), 32));
            out.writeUTF(safe(profile.getQualityRank(), 32));
            out.writeLong(profile.getQualityExperience());
            out.writeUTF(safe(profile.getSocialStatus(), 32));
            out.writeUTF(safe(profile.getFaction(), 64));
            out.writeUTF(safe(profile.getUnit(), 64));
            out.writeDouble(profile.getLoyalty());
            out.writeBoolean(profile.isReleased());
            out.writeBoolean(profile.isCombatEnabled());
            out.writeUTF(safe(profile.getOrderType().name(), 32));
            out.writeUTF(location != null && location.getWorld() != null
                    ? safe(location.getWorld().getName(), 64) : safe(profile.getWorldName(), 64));
            out.writeInt(location != null ? location.getBlockX() : (int) Math.floor(profile.getX()));
            out.writeInt(location != null ? location.getBlockY() : (int) Math.floor(profile.getY()));
            out.writeInt(location != null ? location.getBlockZ() : (int) Math.floor(profile.getZ()));
            out.writeShort(Math.min(65535, profile.getRoutePoints().size()));
            out.writeLong(profile.getCreatedAt());
            out.writeBoolean(entity != null);
            out.writeUTF(profile.getOwnerId() == null ? "" : profile.getOwnerId().toString());
        }
        player.sendPluginMessage(plugin, DETAIL_CHANNEL, bytes.toByteArray());
    }

    private void sendStatus(Player player, int operation, int status) {
        String channel = operation == 2 ? DETAIL_CHANNEL : LIST_CHANNEL;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeByte(PROTOCOL_VERSION);
                out.writeByte(status);
            }
            player.sendPluginMessage(plugin, channel, bytes.toByteArray());
        } catch (RuntimeException exception) {
            plugin.getLogger().fine("No se pudo responder a " + player.getName() + ": " + exception.getMessage());
        }
    }

    private boolean isMilitary(NpcProfile profile) {
        return (profile.getMilitaryRole() != null && profile.getMilitaryRole() != MilitaryRole.UNASSIGNED)
                || (profile.getMilitaryRank() != null && !profile.getMilitaryRank().equalsIgnoreCase("SIN_RANGO"));
    }

    private String safe(String value, int maxLength) {
        if (value == null || value.isBlank()) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
