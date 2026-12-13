package com.aetherium.npc.model;

public final class WarObjective {
    private final String id;
    private final String name;
    private final String world;
    private final double x;
    private final double y;
    private final double z;
    private String controlledBy;
    private double radius = 32.0;
    private java.util.UUID garrisonUnitId;

    public WarObjective(String id, String name, String world, double x, double y, double z, String controlledBy) {
        this.id = id;
        this.name = name;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.controlledBy = controlledBy == null ? "" : controlledBy;
    }
    public String getId() { return id; }
    public String getName() { return name; }
    public String getWorld() { return world; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public String getControlledBy() { return controlledBy; }
    public double getRadius() { return radius; }
    public java.util.UUID getGarrisonUnitId() { return garrisonUnitId; }
    public void setRadius(double radius) { this.radius = Math.max(8.0, Math.min(256.0, radius)); }
    public void setGarrisonUnitId(java.util.UUID id) { this.garrisonUnitId = id; }
    public void setControlledBy(String faction) { this.controlledBy = faction == null ? "" : faction; }
}
