package com.galahpanjang;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Susun atur gelanggang dibaca daripada config.yml. Panjang = paksi X, lebar = paksi Z. */
public record Court(World world, int floorY, Zone start, Zone end, Zone spine, Zone[] lines,
                    Zone boxA, Zone boxB, Location lobby) {

    public Zone playArea() {
        return new Zone(start.minX(), end.maxX(), start.minZ(), start.maxZ());
    }

    public Location at(double x, double z, float yaw) {
        return new Location(world, x, floorY + 1, z, yaw, 0);
    }

    public static Court load(FileConfiguration cfg) {
        ConfigurationSection a = cfg.getConfigurationSection("arena");
        if (a == null) return null;
        World w = Bukkit.getWorld(a.getString("world", ""));
        Zone start = Zone.load(a.getConfigurationSection("start-zone"));
        Zone end = Zone.load(a.getConfigurationSection("end-zone"));
        Zone spine = Zone.load(a.getConfigurationSection("center-spine"));
        Zone boxA = Zone.load(a.getConfigurationSection("spectator-box.a"));
        Zone boxB = Zone.load(a.getConfigurationSection("spectator-box.b"));
        Zone[] lines = new Zone[4];
        for (int i = 0; i < 4; i++) lines[i] = Zone.load(a.getConfigurationSection("lines." + (i + 1)));
        Location lobby = a.getLocation("lobby");
        if (w == null || start == null || end == null || spine == null || boxA == null || boxB == null || lobby == null) return null;
        for (Zone z : lines) if (z == null) return null;
        return new Court(w, a.getInt("floor-y"), start, end, spine, lines, boxA, boxB, lobby);
    }
}
