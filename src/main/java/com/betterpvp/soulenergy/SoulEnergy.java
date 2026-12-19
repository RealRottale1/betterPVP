package com.betterpvp.soulenergy;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

public final class SoulEnergy extends JavaPlugin implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    Store store;
    Combat combat;
    Clans clans;
    Shop shop;
    Powerups powerups;
    Enchants enchants;
    SoulItem soulItem;
    Epvp epvp;
    Gathering gathering;
    Warp warp;
    Sell sell;
    Villagers villagers;
    Minecarts minecarts;
    Spawners spawners;
    Verity verity;
    HappyGhasts happyGhasts;
    private final Map<UUID, BossBar> hud = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true); // writes options added in newer versions into an existing config.yml
        saveConfig();
        TripwireDupe.enable(this);
        store = new Store(this);
        powerups = new Powerups(this);
        clans = new Clans(this);
        combat = new Combat(this);
        shop = new Shop(this);
        enchants = new Enchants(this);
        soulItem = new SoulItem(this);
        epvp = new Epvp(this);
        gathering = new Gathering(this);
        warp = new Warp(this);
        sell = new Sell(this);
        villagers = new Villagers(this);
        minecarts = new Minecarts(this);
        spawners = new Spawners(this);
        verity = new Verity(this);
        happyGhasts = new HappyGhasts(this);
        for (Object l : new Object[]{combat, clans, shop, powerups, enchants, soulItem, epvp, gathering, warp, sell, villagers, minecarts, spawners, happyGhasts, this})
            getServer().getPluginManager().registerEvents((org.bukkit.event.Listener) l, this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, ev -> Commands.register(this, ev.registrar()));
        Bukkit.getScheduler().runTaskTimer(this, this::everySecond, 20, 20);
        Bukkit.getScheduler().runTaskTimer(this, enchants::slickTick, 1, 1);
        Bukkit.getScheduler().runTaskTimer(this, HopperFloor::tick, 1, 1);
    }

    @Override
    public void onDisable() {
        if (store != null) store.save(); // combat state is memory-only and simply dropped
    }

    private void everySecond() {
        combat.checkPairs();
        enchants.phantomTick();
        enchants.invisibleTick();
        for (Player p : Bukkit.getOnlinePlayers()) {
            powerups.apply(p);
            updateHud(p);
        }
    }

    /** Boss bar at the top of the screen: Soul Energy, plus a draining red combat timer while in combat. */
    private void updateHud(Player p) {
        BossBar bar = hud.computeIfAbsent(p.getUniqueId(), k -> {
            BossBar b = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
            p.showBossBar(b);
            return b;
        });
        long bal = store.get(p.getUniqueId()).balance;
        if (!combat.inCombat(p.getUniqueId())) {
            long prot = combat.protectionSecondsLeft(p);
            bar.name(prot > 0 ? msg("hud-protected", "n", bal, "time", String.format("%d:%02d", prot / 60, prot % 60)) : msg("hud", "n", bal))
                    .color(prot > 0 ? BossBar.Color.GREEN : BossBar.Color.YELLOW).progress(1f);
            return;
        }
        long[] t = combat.timer(p.getUniqueId());
        long s = (t[0] + 999) / 1000;
        bar.name(msg("hud-combat-timer", "n", bal, "time", String.format("%d:%02d", s / 60, s % 60)))
                .color(BossBar.Color.RED).progress(Math.clamp((float) t[0] / t[1], 0f, 1f));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        hud.remove(e.getPlayer().getUniqueId()); // the client forgets boss bars on disconnect
        updateHud(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { hud.remove(e.getPlayer().getUniqueId()); }

    /** Brief action-bar confirmation (pickups etc.). */
    void flash(Player p, Component c) { p.sendActionBar(c); }

    long num(String path) { return getConfig().getLong(path); }
    double dbl(String path) { return getConfig().getDouble(path); }

    /** Config message with {placeholders}; values are escaped so player names can't inject formatting. */
    Component msg(String key, Object... kv) {
        // Single-argument getString falls back to the jar's defaults; the two-argument form does not, so a message
        // added in an update would show its raw key until the next restart.
        String s = getConfig().getString("messages." + key);
        if (s == null) s = key;
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", MM.escapeTags(String.valueOf(kv[i + 1])));
        return MM.deserialize(s);
    }

    void send(UUID id, Component c) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) p.sendMessage(c);
    }

    String name(UUID id) {
        Player p = Bukkit.getPlayer(id);
        return p != null ? p.getName() : store.get(id).name;
    }
}
