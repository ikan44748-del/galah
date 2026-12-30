package com.galahpanjang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.*;

public final class GameManager {
    enum Phase { IDLE, PREP, PLAY }

    private final GalahPanjangPlugin plugin;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Map<UUID, GPlayer> players = new LinkedHashMap<>();
    private Phase phase = Phase.IDLE;
    private Court court;
    private boolean blueAttacks = true, firstBlue = true;
    private int half, seconds, prep, blueScore, redScore, taskId = -1;
    private long tick, lastAdvance;

    GameManager(GalahPanjangPlugin plugin) {
        this.plugin = plugin;
    }

    boolean running() { return phase != Phase.IDLE; }
    Phase phase() { return phase; }
    GPlayer get(Player p) { return players.get(p.getUniqueId()); }
    Court court() { return court; }
    boolean isAttacker(GPlayer g) { return g.blue == blueAttacks; }

    static Component text(String s) {
        return LegacyComponentSerializer.legacySection().deserialize(s);
    }

    private int cfg(String key, int def) {
        return plugin.getConfig().getInt("game." + key, def);
    }

    // ---------- Lobi ----------

    void join(Player p) {
        if (running()) p.sendMessage("§cPerlawanan sedang berjalan, tunggu pusingan seterusnya!");
        else if (queue.size() >= 8) p.sendMessage("§cAlamak, gelanggang dah penuh (8 orang)!");
        else if (queue.add(p.getUniqueId())) broadcast("§e" + p.getName() + " §fmasuk gelanggang! §7(" + queue.size() + "/8)");
        else p.sendMessage("§eKau dah dalam senarai.");
    }

    void leave(Player p) {
        boolean queued = queue.remove(p.getUniqueId());
        GPlayer g = players.remove(p.getUniqueId());
        if (g == null) {
            if (queued) p.sendMessage("§eKau dah keluar daripada senarai.");
            return;
        }
        if (!p.isDead()) restore(p);
        broadcast("§7" + p.getName() + " keluar gelanggang.");
        long attackers = players.values().stream().filter(this::isAttacker).count();
        if (attackers == 0 || attackers == players.size()) stop("§cSatu pasukan dah kosong. Perlawanan dibatalkan.");
        else if (phase == Phase.PLAY) checkAllOut();
    }

    // ---------- Perlawanan ----------

    void start(CommandSender sender) {
        if (running()) { sender.sendMessage("§cPerlawanan sudah bermula."); return; }
        court = Court.load(plugin.getConfig());
        if (court == null) { sender.sendMessage("§cGelanggang belum ada. Guna /galah buildmap."); return; }
        queue.removeIf(id -> Bukkit.getPlayer(id) == null);
        int size = queue.size(), min = Math.max(1, cfg("min-team-size", 3));
        if (size % 2 != 0 || size / 2 < min || size / 2 > 4) {
            sender.sendMessage("§cPerlu " + (min * 2) + " hingga 8 pemain (bilangan genap). Sekarang: " + size);
            return;
        }
        List<UUID> ids = new ArrayList<>(queue);
        Collections.shuffle(ids);
        players.clear();
        for (int i = 0; i < ids.size(); i++) {
            Player p = Bukkit.getPlayer(ids.get(i));
            if (!save(p)) { sender.sendMessage("§cGagal simpan inventori " + p.getName() + ". Dibatalkan."); stop(null); return; }
            players.put(ids.get(i), new GPlayer(ids.get(i), i < size / 2));
        }
        queue.clear();
        blueScore = redScore = 0;
        half = 1;
        blueAttacks = firstBlue;
        beginHalf();
        taskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, this::onTick, 1L, 1L);
    }

    private void beginHalf() {
        phase = Phase.PREP;
        prep = 5;
        tick = 0;
        seconds = cfg("half-seconds", 180);
        int attacker = 0, defender = 0;
        Zone s = court.start();
        for (GPlayer g : players.values()) {
            Player p = Bukkit.getPlayer(g.id);
            g.out = g.returning = g.tripDone = false;
            g.progress = 0;
            g.abilityReadyAt = 0;
            boolean attack = isAttacker(g);
            g.number = attack ? ++attacker : ++defender;
            equip(p, g);
            if (attack) {
                double z = s.minZ() + 3 + 4 * (g.number - 1);
                p.teleport(court.at(s.minX() + 2.5, z + 0.5, -90));
                title(p, "§9§lPENYERANG", "§fLepas semua garisan, lepas tu balik!");
            } else {
                Zone line = court.lines()[lineIndex(g.number)];
                p.teleport(court.at(line.minX() + 0.5, (line.minZ() + line.maxZ() + 1) / 2.0, 90));
                title(p, "§c§lPENJAGA " + g.number, g.number == 1 ? "§fKau Kepala! Garisan 1 + garisan tengah" : "§fJaga Garisan " + (lineIndex(g.number) + 1));
            }
        }
        broadcast("§6§lSEPARUH MASA " + half + "! §f" + (blueAttacks ? "§9Biru" : "§cMerah") + " §fmenyerang dulu. Sedia...");
        updateBoards();
    }

    /** Indeks garisan (0..3) untuk penjaga. */
    int lineIndex(int number) {
        if (number == 1) return 0;
        List<Integer> lines = plugin.getConfig().getIntegerList("game.guard-lines");
        int line = number - 2 < lines.size() ? lines.get(number - 2) : number;
        return Math.max(1, Math.min(4, line)) - 1;
    }

    private void onTick() {
        tick++;
        if (phase == Phase.PREP) {
            if (tick % 20 != 0) return;
            if (--prep > 0) {
                forEach(p -> title(p, "§e" + prep, "§7Bersedia..."));
                return;
            }
            phase = Phase.PLAY;
            tick = 0;
            lastAdvance = 0;
            forEach(p -> {
                title(p, "§a§lMULA!", "§fJangan sampai terkilas!");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
            });
            return;
        }
        checkProximity();
        if (phase != Phase.PLAY || tick % 20 != 0) return;
        if (--seconds <= 0) { endHalf("§eMasa tamat!"); return; }
        if (tick - lastAdvance >= cfg("stall-seconds", 25) * 20L) {
            lastAdvance = tick;
            for (GPlayer g : players.values()) {
                Player p = Bukkit.getPlayer(g.id);
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 64f, 1f);
                p.sendActionBar(text("§6Jangan main tunggu! Penjaga dapat kelajuan!"));
                if (!isAttacker(g)) p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 0));
            }
        }
        updateBoards();
    }

    // ---------- Pergerakan ----------

    private Zone[] allowed(GPlayer g) {
        Zone line = court.lines()[lineIndex(g.number)];
        return g.number == 1 ? new Zone[]{line, court.spine()} : new Zone[]{line};
    }

    boolean onLine(Player p, GPlayer g) {
        for (Zone z : allowed(g)) if (z.distance(p.getLocation(), 0.1) < 0.05) return true;
        return false;
    }

    /** Pulangkan lokasi yang dibetulkan, atau null jika pergerakan sah. */
    Location move(Player p, GPlayer g, Location from, Location to) {
        if (!to.getWorld().equals(court.world())) return null;
        if (g.out) {
            Zone box = g.number % 2 == 0 ? court.boxB() : court.boxA();
            return box.contains(to) ? null : box.clamp(to, 0.35);
        }
        if (!isAttacker(g)) {
            Location best = null;
            double bestDistance = Double.MAX_VALUE;
            for (Zone z : allowed(g)) {
                double d = z.distance(to, 0.1);
                if (d == 0) return null;
                if (d < bestDistance) { bestDistance = d; best = z.clamp(to, 0.1); }
            }
            return best;
        }
        if (phase == Phase.PREP) {
            if (from.getX() == to.getX() && from.getZ() == to.getZ()) return null;
            Location still = from.clone();
            still.setYaw(to.getYaw());
            still.setPitch(to.getPitch());
            return still;
        }
        if (!court.playArea().contains(to)) return court.playArea().clamp(to, 0.05);
        advance(p, g, to);
        return null;
    }

    private void advance(Player p, GPlayer g, Location to) {
        int passed = 0;
        for (Zone line : court.lines())
            if (g.returning ? to.getX() < line.minX() : to.getX() >= line.maxX() + 1) passed++;
        if (passed > g.progress) {
            g.progress = passed;
            lastAdvance = tick;
        }
        if (!g.returning && court.end().contains(to)) {
            g.returning = true;
            g.progress = 0;
            lastAdvance = tick;
            title(p, "§6§lPUSING BALIK!", "§eLari pulang ke garisan mula!");
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            updateBoards();
        } else if (g.returning && court.start().contains(to)) {
            g.returning = false;
            g.progress = 0;
            g.tripDone = true;
            addScore(1);
            broadcast("§a§lMATA! §f" + p.getName() + " berjaya pergi dan balik! §e+1");
            sweep();
            updateBoards();
        }
    }

    private void sweep() {
        List<GPlayer> alive = players.values().stream().filter(g -> isAttacker(g) && !g.out).toList();
        if (alive.size() < 2 || !alive.stream().allMatch(g -> g.tripDone)) return;
        alive.forEach(g -> g.tripDone = false);
        addScore(2);
        broadcast("§6§lSAPU BERSIH! §fSemua penyerang yang tinggal berjaya balik! §e+2");
        forEach(p -> p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f));
    }

    private void addScore(int n) {
        if (blueAttacks) blueScore += n; else redScore += n;
    }

    // ---------- Sentuhan ----------

    private void checkProximity() {
        double reach = plugin.getConfig().getDouble("game.tag-distance", 0.8);
        for (GPlayer d : List.copyOf(players.values())) {
            if (isAttacker(d)) continue;
            for (GPlayer a : List.copyOf(players.values())) {
                if (phase != Phase.PLAY) return;
                if (isAttacker(a)) tryTag(Bukkit.getPlayer(d.id), d, Bukkit.getPlayer(a.id), a, reach);
            }
        }
    }

    void punch(Player defender, Player attacker) {
        GPlayer d = get(defender), a = get(attacker);
        if (d != null && a != null && !isAttacker(d) && isAttacker(a))
            tryTag(defender, d, attacker, a, plugin.getConfig().getDouble("game.punch-reach", 1.8));
    }

    private void tryTag(Player d, GPlayer dg, Player a, GPlayer ag, double reach) {
        if (phase != Phase.PLAY || ag.out || d == null || a == null) return;
        Location dl = d.getLocation(), al = a.getLocation();
        if (!dl.getWorld().equals(al.getWorld()) || Math.abs(dl.getY() - al.getY()) > 1.5) return;
        if (Math.hypot(dl.getX() - al.getX(), dl.getZ() - al.getZ()) > reach) return;
        if (!onLine(d, dg) || court.start().contains(al) || court.end().contains(al)) return;

        ag.out = true;
        a.getWorld().spawnParticle(Particle.CRIT, al.clone().add(0, 1, 0), 30, 0.3, 0.5, 0.3, 0.2);
        a.getWorld().spawnParticle(Particle.CLOUD, al.clone().add(0, 0.2, 0), 12, 0.3, 0.1, 0.3, 0.02);
        boolean north = ag.number % 2 != 0;
        Zone box = north ? court.boxA() : court.boxB();
        double x = box.minX() + 6.5 + 4 * (ag.number % 4);
        a.setVelocity(new Vector());
        a.teleport(court.at(x, north ? box.maxZ() + 0.5 : box.minZ() + 0.5, north ? 0 : 180));
        title(a, "§c§lTERKILAS!", "§7Duduk tepi dulu, tengok kawan main.");
        broadcast("§c§lTERKILAS! §f" + a.getName() + " kena sentuh oleh §c" + d.getName() + "§f!");
        forEach(p -> p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f));
        updateBoards();
        checkAllOut();
    }

    private void checkAllOut() {
        if (players.values().stream().noneMatch(g -> isAttacker(g) && !g.out)) endHalf("§cSemua penyerang dah terkilas!");
    }

    // ---------- Kemahiran ----------

    void useAbility(Player p, Material item) {
        GPlayer g = get(p);
        if (g == null || g.out || phase != Phase.PLAY) return;
        boolean dash = item == Material.FEATHER && isAttacker(g);
        boolean lunge = item == Material.BLAZE_ROD && !isAttacker(g);
        if (!dash && !lunge) return;
        long now = System.currentTimeMillis();
        if (now < g.abilityReadyAt) {
            p.sendActionBar(text("§cSabar! " + ((g.abilityReadyAt - now) / 1000 + 1) + " saat lagi."));
            return;
        }
        int cooldown = dash ? cfg("dash-cooldown-seconds", 10) : cfg("lunge-cooldown-seconds", 12);
        g.abilityReadyAt = now + cooldown * 1000L;
        p.setCooldown(item, cooldown * 20);
        Vector look = p.getLocation().getDirection().setY(0);
        if (look.lengthSquared() < 1e-6) look = new Vector(1, 0, 0);
        look.normalize();
        if (dash) {
            p.setVelocity(look.multiply(0.9).setY(0.12));
            p.sendActionBar(text("§b§lACAH & PECUT!"));
        } else {
            // Terkam hanya mengikut paksi garisan
            boolean onSpine = g.number == 1 && court.spine().distance(p.getLocation(), 0.1) < 0.05;
            boolean onFront = court.lines()[lineIndex(g.number)].distance(p.getLocation(), 0.1) < 0.05;
            boolean alongX = onSpine && (!onFront || Math.abs(look.getX()) > Math.abs(look.getZ()));
            Vector v = alongX ? new Vector(Math.signum(look.getX()), 0, 0) : new Vector(0, 0, Math.signum(look.getZ()));
            p.setVelocity(v.multiply(1.2).setY(0.1));
            p.sendActionBar(text("§c§lTANGAN PANJANG!"));
        }
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 8, 0.2, 0.1, 0.2, 0.02);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.4f);
    }

    // ---------- Tamat ----------

    void swap(CommandSender sender) {
        if (running()) endHalf("§eAdmin tukar peranan.");
        else {
            firstBlue = !firstBlue;
            sender.sendMessage("§ePasukan " + (firstBlue ? "§9Biru" : "§cMerah") + " §eakan menyerang dulu.");
        }
    }

    private void endHalf(String reason) {
        broadcast(reason);
        if (half == 1) {
            half = 2;
            blueAttacks = !blueAttacks;
            beginHalf();
            return;
        }
        String result = blueScore > redScore ? "§9§lPASUKAN BIRU MENANG!"
                : redScore > blueScore ? "§c§lPASUKAN MERAH MENANG!" : "§e§lSERI!";
        String score = "§9Biru " + blueScore + " §f- §c" + redScore + " Merah";
        forEach(p -> title(p, result, score));
        broadcast("§6§lTAMAT! " + result + " §r" + score);
        stop(null);
    }

    void stop(String reason) {
        if (reason != null) broadcast(reason);
        if (taskId != -1) Bukkit.getScheduler().cancelTask(taskId);
        taskId = -1;
        phase = Phase.IDLE;
        List<UUID> ids = new ArrayList<>(players.keySet());
        players.clear();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead()) restore(p);
        }
    }

    // ---------- Inventori & paparan ----------

    private File dataFile(Player p) {
        return new File(plugin.getDataFolder(), "players/" + p.getUniqueId() + ".yml");
    }

    private boolean save(Player p) {
        p.closeInventory();
        p.leaveVehicle();
        YamlConfiguration y = new YamlConfiguration();
        y.set("location", p.getLocation());
        y.set("mode", p.getGameMode().name());
        y.set("food", p.getFoodLevel());
        y.set("flight", p.getAllowFlight());
        y.set("items", Arrays.asList(p.getInventory().getContents()));
        try {
            y.save(dataFile(p));
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Gagal simpan data pemain: " + e.getMessage());
            return false;
        }
    }

    void restore(Player p) {
        File file = dataFile(p);
        if (!file.exists() || p.isDead()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        p.getInventory().setContents(y.getList("items", List.of()).toArray(new ItemStack[0]));
        p.setGameMode(GameMode.valueOf(y.getString("mode", "SURVIVAL")));
        p.setAllowFlight(y.getBoolean("flight"));
        p.setFoodLevel(y.getInt("food", 20));
        p.removePotionEffect(PotionEffectType.SPEED);
        p.setCooldown(Material.FEATHER, 0);
        p.setCooldown(Material.BLAZE_ROD, 0);
        p.setVelocity(new Vector());
        Location back = y.getLocation("location");
        if (back != null) p.teleport(back);
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        file.delete();
    }

    private void equip(Player p, GPlayer g) {
        p.closeInventory();
        p.getInventory().clear();
        p.setGameMode(GameMode.ADVENTURE);
        p.setAllowFlight(false);
        p.setFoodLevel(20);
        p.removePotionEffect(PotionEffectType.SPEED);
        p.setCooldown(Material.FEATHER, 0);
        p.setCooldown(Material.BLAZE_ROD, 0);
        p.getInventory().setItem(0, isAttacker(g)
                ? Menu.item(Material.FEATHER, "§b§lAcah & Pecut §7(klik kanan)")
                : Menu.item(Material.BLAZE_ROD, "§c§lTangan Panjang §7(klik kanan)"));
        p.getInventory().setChestplate(Menu.vest(g.blue));
    }

    private void updateBoards() {
        long alive = players.values().stream().filter(g -> isAttacker(g) && !g.out).count();
        for (GPlayer g : players.values()) {
            Player p = Bukkit.getPlayer(g.id);
            if (p == null) continue;
            String status = g.out ? "§7Terkilas"
                    : !isAttacker(g) ? (g.number == 1 ? "§cKepala (Garis 1)" : "§cPenjaga Garis " + (lineIndex(g.number) + 1))
                    : g.returning ? "§6Pulang" : "§9Menyerang";
            Sidebar.update(p, g, players.keySet(), List.of(
                    "§fSeparuh Masa: §e" + half,
                    "§fMasa: §e" + String.format("%d:%02d", seconds / 60, seconds % 60),
                    " ",
                    "§9Biru: §f" + blueScore,
                    "§cMerah: §f" + redScore,
                    "§fPenyerang hidup: §a" + alive,
                    "§fStatus: " + status));
        }
    }

    private void forEach(java.util.function.Consumer<Player> action) {
        for (UUID id : players.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) action.accept(p);
        }
    }

    private void title(Player p, String main, String sub) {
        p.showTitle(Title.title(text(main), text(sub),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1500), Duration.ofMillis(300))));
    }

    private void broadcast(String message) {
        Bukkit.broadcast(text("§8[§6Galah§8] §r" + message));
    }
}
