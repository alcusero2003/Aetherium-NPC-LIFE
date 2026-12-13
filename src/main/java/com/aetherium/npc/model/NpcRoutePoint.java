package com.aetherium.npc.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public record NpcRoutePoint(String world, double x, double y, double z) {
    public Location toLocation() {
        World target = Bukkit.getWorld(world);
        return target == null ? null : new Location(target, x, y, z);
    }
}
