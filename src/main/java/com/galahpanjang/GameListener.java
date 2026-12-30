package com.galahpanjang;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;

public final class GameListener implements Listener {
    private final GameManager game;
    private final GalahCommand command;

    GameListener(GameManager game, GalahCommand command) {
        this.game = game;
        this.command = command;
    }

    private boolean in(Object entity) {
        return entity instanceof Player p && game.get(p) != null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        GPlayer g = game.get(e.getPlayer());
        if (g == null || !game.running()) return;
        Location fixed = game.move(e.getPlayer(), g, e.getFrom(), e.getTo());
        if (fixed != null) e.setTo(fixed);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!in(e.getEntity())) return;
        e.setCancelled(true);
        if (e instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player d && in(d))
            game.punch(d, (Player) e.getEntity());
    }

    // Klik di udara datang dalam keadaan "cancelled", jadi jangan abaikan
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (!in(e.getPlayer())) return;
        if (e.getAction() == Action.PHYSICAL) return;
        e.setCancelled(true);
        boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
        if (right && e.getHand() == EquipmentSlot.HAND && e.getItem() != null)
            game.useAbility(e.getPlayer(), e.getItem().getType());
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (!in(e.getPlayer()) || e.getHand() != EquipmentSlot.HAND) return;
        e.setCancelled(true);
        game.useAbility(e.getPlayer(), e.getPlayer().getInventory().getItemInMainHand().getType());
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof Menu.Holder) {
            e.setCancelled(true);
            String action = Menu.ACTIONS.get(e.getRawSlot());
            if (action != null && e.getWhoClicked() instanceof Player p) {
                p.closeInventory();
                command.run(p, action);
            }
        } else if (in(e.getWhoClicked())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu.Holder || in(e.getWhoClicked())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (in(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        if (in(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (in(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (in(e.getPlayer()) || protectedBlock(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (in(e.getPlayer()) || protectedBlock(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    private boolean protectedBlock(Player p, Location l) {
        Court c = game.court();
        if (!game.running() || c == null || p.hasPermission("galah.admin") || !c.world().equals(l.getWorld())) return false;
        Zone area = c.playArea();
        return new Zone(area.minX() - 4, area.maxX() + 4, area.minZ() - 5, area.maxZ() + 5).contains(l);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (!in(e.getEntity())) return;
        e.setKeepInventory(true);
        e.getDrops().clear();
        game.leave(e.getEntity());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        // Jika keluar kerana mati, inventori dipulihkan pada sertaan semula
        Player p = e.getPlayer();
        org.bukkit.Bukkit.getScheduler().runTask(org.bukkit.plugin.java.JavaPlugin.getPlugin(GalahPanjangPlugin.class),
                () -> game.restore(p));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        game.leave(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        game.restore(e.getPlayer());
    }
}
