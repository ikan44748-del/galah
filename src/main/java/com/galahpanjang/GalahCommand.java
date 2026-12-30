package com.galahpanjang;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Stream;

public final class GalahCommand implements TabExecutor {
    private final GalahPanjangPlugin plugin;
    private final GameManager game;
    private final ArenaBuilder builder;
    private final Menu menu;

    GalahCommand(GalahPanjangPlugin plugin, GameManager game, ArenaBuilder builder, Menu menu) {
        this.plugin = plugin;
        this.game = game;
        this.builder = builder;
        this.menu = menu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return false;
        run(sender, args[0].toLowerCase());
        return true;
    }

    void run(CommandSender sender, String sub) {
        boolean playing = sub.equals("join") || sub.equals("leave");
        if (!sender.hasPermission(playing ? "galah.play" : "galah.admin")) {
            sender.sendMessage("§cKau tak ada kebenaran.");
            return;
        }
        switch (sub) {
            case "start" -> game.start(sender);
            case "swap" -> game.swap(sender);
            case "stop" -> {
                if (game.running()) game.stop("§cPerlawanan dihentikan oleh admin.");
                else sender.sendMessage("§eTiada perlawanan berjalan.");
            }
            default -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("§cArahan ini untuk pemain sahaja.");
                    return;
                }
                switch (sub) {
                    case "join" -> game.join(p);
                    case "leave" -> game.leave(p);
                    case "menu" -> menu.open(p);
                    case "buildmap", "undomap" -> {
                        if (game.running()) p.sendMessage("§cHentikan perlawanan dahulu.");
                        else if (sub.equals("buildmap")) builder.build(p);
                        else p.sendMessage(builder.undo() ? "§aKawasan asal dipulihkan." : "§cTiada apa untuk dipulihkan.");
                    }
                    case "setlobby" -> {
                        plugin.getConfig().set("arena.lobby", p.getLocation());
                        plugin.saveConfig();
                        p.sendMessage("§aLobi disimpan.");
                    }
                    default -> p.sendMessage("§e/galah <join|leave|buildmap|undomap|setlobby|start|stop|swap|menu>");
                }
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        Stream<String> subs = sender.hasPermission("galah.admin")
                ? Stream.of("join", "leave", "buildmap", "undomap", "setlobby", "start", "stop", "swap", "menu")
                : Stream.of("join", "leave");
        return subs.filter(s -> s.startsWith(args[0].toLowerCase())).toList();
    }
}
