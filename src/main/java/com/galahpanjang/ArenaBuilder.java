package com.galahpanjang;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Menjana gelanggang 44 (X) x 28 (Z) dan menyimpan snapshot untuk undo. */
public final class ArenaBuilder {
    private static final int LEN = 44, WID = 28, HEIGHT = 9;
    private final GalahPanjangPlugin plugin;
    private final File undoFile;
    private World world;
    private int ox, oy, oz;

    public ArenaBuilder(GalahPanjangPlugin plugin) {
        this.plugin = plugin;
        this.undoFile = new File(plugin.getDataFolder(), "undo.yml");
    }

    public void build(Player admin) {
        if (undoFile.exists()) {
            admin.sendMessage("§cSudah ada gelanggang yang dibina. Guna /galah undomap dahulu.");
            return;
        }
        world = admin.getWorld();
        ox = admin.getLocation().getBlockX();
        oy = admin.getLocation().getBlockY() - 1; // aras lantai
        oz = admin.getLocation().getBlockZ();
        if (oy < world.getMinHeight() || oy + HEIGHT >= world.getMaxHeight()) {
            admin.sendMessage("§cKetinggian tidak sesuai untuk membina gelanggang.");
            return;
        }
        if (!snapshot(admin)) return;

        clear();
        ground();
        chalk();
        stands();
        kampung();
        barriers();
        saveArena();

        admin.teleport(plugin.getConfig().getLocation("arena.lobby"));
        admin.sendMessage("§a§lSiap! §fGelanggang kampung sudah dibina. Taip §e/galah start §fbila pemain cukup.");
    }

    private boolean snapshot(Player admin) {
        List<String> blocks = new ArrayList<>(LEN * WID * (HEIGHT + 1));
        for (int y = 0; y <= HEIGHT; y++)
            for (int u = 0; u < LEN; u++)
                for (int v = 0; v < WID; v++) {
                    Block b = block(u, y, v);
                    if (b.getState() instanceof TileState) {
                        admin.sendMessage("§cAda peti/papan tanda dalam kawasan (" + b.getX() + ", " + b.getY() + ", "
                                + b.getZ() + "). Alihkan dahulu supaya isinya tidak hilang.");
                        return false;
                    }
                    blocks.add(b.getBlockData().getAsString());
                }
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("world", world.getName());
        yml.set("x", ox);
        yml.set("y", oy);
        yml.set("z", oz);
        yml.set("blocks", blocks);
        try {
            yml.save(undoFile);
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Gagal simpan snapshot: " + e.getMessage());
            admin.sendMessage("§cGagal simpan snapshot, pembinaan dibatalkan.");
            return false;
        }
    }

    public boolean undo() {
        if (!undoFile.exists()) return false;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(undoFile);
        world = Bukkit.getWorld(yml.getString("world", ""));
        List<String> blocks = yml.getStringList("blocks");
        if (world == null || blocks.size() != LEN * WID * (HEIGHT + 1)) return false;
        ox = yml.getInt("x");
        oy = yml.getInt("y");
        oz = yml.getInt("z");
        int i = 0;
        for (int y = 0; y <= HEIGHT; y++)
            for (int u = 0; u < LEN; u++)
                for (int v = 0; v < WID; v++)
                    block(u, y, v).setBlockData(Bukkit.createBlockData(blocks.get(i++)), false);
        undoFile.delete();
        plugin.getConfig().set("arena", null);
        plugin.saveConfig();
        return true;
    }

    private Block block(int u, int y, int v) {
        return world.getBlockAt(ox + u, oy + y, oz + v);
    }

    private void set(int u, int y, int v, Material m) {
        block(u, y, v).setType(m, false);
    }

    private void set(int u, int y, int v, BlockData d) {
        block(u, y, v).setBlockData(d, false);
    }

    private void clear() {
        for (int y = HEIGHT; y >= 1; y--)
            for (int u = 0; u < LEN; u++)
                for (int v = 0; v < WID; v++) set(u, y, v, Material.AIR);
    }

    private void ground() {
        Random r = new Random();
        Material[] mix = {Material.PACKED_MUD, Material.PACKED_MUD, Material.COARSE_DIRT, Material.ROOTED_DIRT};
        for (int u = 0; u < LEN; u++)
            for (int v = 0; v < WID; v++) {
                boolean court = u >= 4 && u <= 39 && v >= 5 && v <= 22;
                set(u, 0, v, court ? mix[r.nextInt(mix.length)] : Material.GRASS_BLOCK);
            }
    }

    /** a = 0..35 sepanjang gelanggang, b = 0..17 melintang. */
    private void chalk() {
        for (int a = 0; a < 36; a++)
            for (int b = 0; b < 18; b++) {
                boolean perimeter = a == 0 || a == 35 || b == 0 || b == 17;
                boolean guard = a == 4 || a == 13 || a == 22 || a == 31;
                boolean spine = b == 8 && a >= 4 && a <= 31;
                if (perimeter || guard || spine) set(a + 4, 0, b + 5, Material.WHITE_CONCRETE);
                else if (a < 4) set(a + 4, 0, b + 5, Material.BLUE_TERRACOTTA);
                else if (a > 31) set(a + 4, 0, b + 5, Material.YELLOW_TERRACOTTA);
            }
        for (int v : new int[]{5, 22}) {
            set(3, 1, v, Material.BLUE_BANNER);
            set(40, 1, v, Material.LIME_BANNER);
        }
    }

    private void stands() {
        for (int side = 0; side < 2; side++) {
            int bench = side == 0 ? 1 : 26;
            int fence = side == 0 ? 3 : 24;
            BlockFace outer = side == 0 ? BlockFace.NORTH : BlockFace.SOUTH;
            for (int u = 5; u <= 38; u++) {
                set(u, 1, bench, stair(Material.SPRUCE_STAIRS, outer));
                set(u, 1, fence, joined(Material.SPRUCE_FENCE, BlockFace.EAST, BlockFace.WEST));
                set(u, 2, fence, joined(Material.IRON_BARS, BlockFace.EAST, BlockFace.WEST));
            }
            // Tutup hujung kotak penonton supaya pemain tidak boleh keluar
            for (int u : new int[]{4, 39})
                for (int i = 0; i <= 2; i++) {
                    int v = side == 0 ? 1 + i : 26 - i;
                    BlockFace toFence = side == 0 ? BlockFace.SOUTH : BlockFace.NORTH;
                    BlockFace along = u == 4 ? BlockFace.EAST : BlockFace.WEST;
                    for (int y = 1; y <= 2; y++) {
                        BlockData d = i == 2
                                ? joined(Material.IRON_BARS, toFence.getOppositeFace(), along)
                                : joined(Material.IRON_BARS, BlockFace.NORTH, BlockFace.SOUTH);
                        set(u, y, v, d);
                    }
                }
        }
    }

    private void kampung() {
        // Bumbung bertingkat di kedua-dua sisi
        for (int u = 1; u <= 42; u++)
            for (int side = 0; side < 2; side++) {
                BlockFace outer = side == 0 ? BlockFace.NORTH : BlockFace.SOUTH;
                set(u, 6, side == 0 ? 0 : 27, Material.DARK_OAK_PLANKS);
                set(u, 6, side == 0 ? 1 : 26, stair(Material.SPRUCE_STAIRS, outer));
                set(u, 5, side == 0 ? 2 : 25, stair(Material.DARK_OAK_STAIRS, outer));
            }
        // Tiang dan tanglung
        for (int u : new int[]{3, 12, 22, 31, 40})
            for (int v : new int[]{0, 27}) {
                for (int y = 1; y <= 5; y++) set(u, y, v, u % 2 == 0 ? Material.STRIPPED_OAK_LOG : Material.STRIPPED_SPRUCE_LOG);
                Lantern lantern = (Lantern) Bukkit.createBlockData(Material.LANTERN);
                lantern.setHanging(true);
                set(u, 4, v == 0 ? 2 : 25, lantern);
            }
        // Buluh di penjuru
        for (int u : new int[]{1, 2, 41, 42})
            for (int v : new int[]{1, 2, 25, 26}) {
                if ((u + v) % 2 != 0) continue;
                set(u, 0, v, Material.PODZOL);
                for (int y = 1; y <= 3 + (u + v) % 3; y++) set(u, y, v, Material.BAMBOO);
            }
        // Azalea berbunga di belakang zon
        for (int u : new int[]{1, 42})
            for (int v = 5; v <= 23; v += 3) {
                set(u, 0, v, Material.MOSS_BLOCK);
                set(u, 1, v, Material.FLOWERING_AZALEA);
            }
    }

    private void barriers() {
        for (int u = 0; u < LEN; u++)
            for (int v = 0; v < WID; v++) {
                if (u == 0 || u == LEN - 1 || v == 0 || v == WID - 1)
                    for (int y = 1; y < HEIGHT; y++)
                        if (block(u, y, v).getType().isAir()) set(u, y, v, Material.BARRIER);
                set(u, HEIGHT, v, Material.BARRIER);
            }
    }

    private BlockData stair(Material m, BlockFace facing) {
        Stairs s = (Stairs) Bukkit.createBlockData(m);
        s.setFacing(facing);
        return s;
    }

    private BlockData joined(Material m, BlockFace... faces) {
        MultipleFacing f = (MultipleFacing) Bukkit.createBlockData(m);
        for (BlockFace face : faces) f.setFace(face, true);
        return f;
    }

    private void saveArena() {
        plugin.getConfig().set("arena", null);
        ConfigurationSection a = plugin.getConfig().createSection("arena");
        a.set("world", world.getName());
        a.set("floor-y", oy);
        zone(a, "start-zone", 4, 7, 5, 22);
        zone(a, "end-zone", 36, 39, 5, 22);
        zone(a, "center-spine", 8, 35, 13, 13);
        int[] lineU = {8, 17, 26, 35};
        for (int i = 0; i < 4; i++) zone(a, "lines." + (i + 1), lineU[i], lineU[i], 5, 22);
        zone(a, "spectator-box.a", 5, 38, 1, 2);
        zone(a, "spectator-box.b", 5, 38, 25, 26);
        a.set("lobby", new Location(world, ox + 2.5, oy + 1, oz + 14.0, -90, 0));
        plugin.saveConfig();
    }

    private void zone(ConfigurationSection a, String key, int u1, int u2, int v1, int v2) {
        new Zone(ox + u1, ox + u2, oz + v1, oz + v2).save(a.createSection(key));
    }
}
