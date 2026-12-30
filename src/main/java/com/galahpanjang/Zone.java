package com.galahpanjang;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

/** Kotak 2D (koordinat blok, inklusif). */
public record Zone(int minX, int maxX, int minZ, int maxZ) {
    public boolean contains(Location l) {
        return l.getX() >= minX && l.getX() < maxX + 1 && l.getZ() >= minZ && l.getZ() < maxZ + 1;
    }

    /** Titik terdekat di dalam kotak, dengan jarak selamat dari tepi. */
    public Location clamp(Location l, double margin) {
        Location c = l.clone();
        c.setX(Math.max(minX + margin, Math.min(maxX + 1 - margin, l.getX())));
        c.setZ(Math.max(minZ + margin, Math.min(maxZ + 1 - margin, l.getZ())));
        return c;
    }

    public double distance(Location l, double margin) {
        Location c = clamp(l, margin);
        return Math.hypot(c.getX() - l.getX(), c.getZ() - l.getZ());
    }

    public void save(ConfigurationSection s) {
        s.set("min-x", minX);
        s.set("max-x", maxX);
        s.set("min-z", minZ);
        s.set("max-z", maxZ);
    }

    public static Zone load(ConfigurationSection s) {
        return s == null ? null : new Zone(s.getInt("min-x"), s.getInt("max-x"), s.getInt("min-z"), s.getInt("max-z"));
    }
}
