package com.galahpanjang;

import org.bukkit.plugin.java.JavaPlugin;

public final class GalahPanjangPlugin extends JavaPlugin {
    private GameManager game;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        game = new GameManager(this);
        ArenaBuilder builder = new ArenaBuilder(this);
        Menu menu = new Menu();
        GalahCommand command = new GalahCommand(this, game, builder, menu);
        getCommand("galah").setExecutor(command);
        getCommand("galah").setTabCompleter(command);
        getServer().getPluginManager().registerEvents(new GameListener(game, command), this);
        // Pulihkan pemain yang masih online selepas /reload atau crash
        getServer().getOnlinePlayers().forEach(game::restore);
    }

    @Override
    public void onDisable() {
        if (game != null) game.stop(null);
    }
}
