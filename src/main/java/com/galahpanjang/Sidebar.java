package com.galahpanjang;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Sidebar tanpa kelipan: setiap baris ialah prefix pasukan yang dikemas kini. */
final class Sidebar {
    static void update(Player p, GPlayer g, Set<UUID> participants, List<String> lines) {
        if (g.board == null) {
            g.board = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = g.board.registerNewObjective("galah", Criteria.DUMMY, GameManager.text("§6§lGALAH PANJANG"));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            for (int i = 0; i < lines.size(); i++) {
                String key = ChatColor.values()[i].toString();
                g.board.registerNewTeam("line" + i).addEntry(key);
                o.getScore(key).setScore(lines.size() - i);
            }
            g.board.registerNewTeam("nocollide").setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
        }
        for (int i = 0; i < lines.size(); i++) g.board.getTeam("line" + i).prefix(GameManager.text(lines.get(i)));
        Team team = g.board.getTeam("nocollide");
        for (UUID id : participants) {
            Player other = Bukkit.getPlayer(id);
            if (other != null) team.addEntry(other.getName());
        }
        if (p.getScoreboard() != g.board) p.setScoreboard(g.board);
    }
}
