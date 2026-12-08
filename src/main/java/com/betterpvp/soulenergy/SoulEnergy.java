package com.betterpvp.soulenergy;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

public final class SoulEnergy extends JavaPlugin {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    Store store;
    Combat combat;
    Clans clans;
    Shop shop;
    Powerups powerups;
    Enchants enchants;
    Tokens tokens;
    private final Map<UUID, Long> hudPausedUntil = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new Store(this);
        powerups = new Powerups(this);
        clans = new Clans(this);
        combat = new Combat(this);
        shop = new Shop(this);
        enchants = new Enchants(this);
        tokens = new Tokens(this);
        for (Object l : new Object[]{combat, clans, shop, powerups, enchants, tokens})
            getServer().getPluginManager().registerEvents((org.bukkit.event.Listener) l, this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, ev -> Commands.register(this, ev.registrar()));
        Bukkit.getScheduler().runTaskTimer(this, this::everySecond, 20, 20);
        Bukkit.getScheduler().runTaskTimer(this, enchants::slickTick, 1, 1);
    }

    @Override
    public void onDisable() {
        if (store != null) store.save(); // combat state is memory-only and simply dropped
    }

    private void everySecond() {
        combat.checkPairs();
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            powerups.apply(p);
            if (hudPausedUntil.getOrDefault(p.getUniqueId(), 0L) > now) continue;
            p.sendActionBar(msg(combat.inCombat(p.getUniqueId()) ? "hud-combat" : "hud", "n", store.get(p.getUniqueId()).balance));
        }
    }

    /** Brief action-bar confirmation that the 1s HUD refresh won't immediately overwrite. */
    void flash(Player p, Component c) {
        hudPausedUntil.put(p.getUniqueId(), System.currentTimeMillis() + 2000);
        p.sendActionBar(c);
    }

    long num(String path) { return getConfig().getLong(path); }
    double dbl(String path) { return getConfig().getDouble(path); }

    /** Config message with {placeholders}; values are escaped so player names can't inject formatting. */
    Component msg(String key, Object... kv) {
        String s = getConfig().getString("messages." + key, key);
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
