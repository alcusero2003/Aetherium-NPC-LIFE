package com.aetherium.npc.model;

import java.util.UUID;

public final class PlayerMemory {
    private final UUID playerId;
    private String lastKnownName;
    private long firstSeen;
    private long lastSeen;
    private long lastAelyraInteraction;
    private int visits;
    private int aelyraInteractions;

    public PlayerMemory(UUID playerId, String name, long now) {
        this.playerId = playerId;
        this.lastKnownName = name;
        this.firstSeen = now;
        this.lastSeen = now;
        this.visits = 0;
        this.aelyraInteractions = 0;
    }

    public UUID getPlayerId() { return playerId; }
    public String getLastKnownName() { return lastKnownName; }
    public long getFirstSeen() { return firstSeen; }
    public long getLastSeen() { return lastSeen; }
    public long getLastAelyraInteraction() { return lastAelyraInteraction; }
    public int getVisits() { return visits; }
    public int getAelyraInteractions() { return aelyraInteractions; }

    public void recordVisit(String name, long now) {
        lastKnownName = name;
        lastSeen = now;
        visits++;
    }

    public void recordAelyraInteraction(String name, long now) {
        lastKnownName = name;
        lastAelyraInteraction = now;
        aelyraInteractions++;
    }

    public void restore(long first, long last, long lastInteraction, int visitCount, int interactionCount) {
        firstSeen = first;
        lastSeen = last;
        lastAelyraInteraction = lastInteraction;
        visits = Math.max(0, visitCount);
        aelyraInteractions = Math.max(0, interactionCount);
    }
}
