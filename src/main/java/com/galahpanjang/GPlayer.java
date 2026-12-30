package com.galahpanjang;

import org.bukkit.scoreboard.Scoreboard;

import java.util.UUID;

/** Keadaan seorang pemain dalam perlawanan. */
final class GPlayer {
    final UUID id;
    final boolean blue;   // pasukan tetap; peranan berubah setiap separuh masa
    int number;           // nombor penjaga 1..4
    int progress;         // bilangan garisan dilepasi dalam larian semasa
    boolean returning, out, tripDone;
    long abilityReadyAt;
    Scoreboard board;

    GPlayer(UUID id, boolean blue) {
        this.id = id;
        this.blue = blue;
    }
}
