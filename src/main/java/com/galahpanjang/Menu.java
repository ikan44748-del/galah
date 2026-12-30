package com.galahpanjang;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.Map;

/** GUI admin 27 slot dan pembantu item. */
public final class Menu {
    static final Map<Integer, String> ACTIONS = Map.of(10, "buildmap", 11, "undomap", 12, "setlobby",
            13, "start", 14, "stop", 15, "swap");

    static final class Holder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    void open(Player p) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, 27, GameManager.text("§6§lMenu Galah Panjang"));
        holder.inventory = inv;
        inv.setItem(10, item(Material.BRICKS, "§aBina Gelanggang"));
        inv.setItem(11, item(Material.TNT, "§cBuang Gelanggang"));
        inv.setItem(12, item(Material.COMPASS, "§bSet Lobi Di Sini"));
        inv.setItem(13, item(Material.LIME_DYE, "§aMula Perlawanan"));
        inv.setItem(14, item(Material.BARRIER, "§cHenti Perlawanan"));
        inv.setItem(15, item(Material.ENDER_PEARL, "§eTukar Peranan"));
        p.openInventory(inv);
    }

    static ItemStack item(Material m, String name) {
        ItemStack stack = new ItemStack(m);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GameManager.text(name));
        stack.setItemMeta(meta);
        return stack;
    }

    static ItemStack vest(boolean blue) {
        ItemStack stack = item(Material.LEATHER_CHESTPLATE, blue ? "§9Jersi Biru" : "§cJersi Merah");
        LeatherArmorMeta meta = (LeatherArmorMeta) stack.getItemMeta();
        meta.setColor(blue ? Color.BLUE : Color.RED);
        stack.setItemMeta(meta);
        return stack;
    }
}
