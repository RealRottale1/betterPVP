package com.betterpvp.soulenergy;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/** Player data and clans, persisted to YAML. Small server (~20 players), so the whole file is rewritten on every change. */
public final class Store {
    private final SoulEnergy pl;
    private final File playersFile, clansFile;
    private final Map<UUID, PlayerData> players = new HashMap<>();
    public final Map<String, Clan> clans = new LinkedHashMap<>(); // keyed by lower-case name
    public final Map<UUID, Clan.Request> requests = new HashMap<>();

    Store(SoulEnergy pl) {
        this.pl = pl;
        playersFile = new File(pl.getDataFolder(), "players.yml");
        clansFile = new File(pl.getDataFolder(), "clans.yml");
        load();
    }

    public PlayerData get(UUID id) { return players.computeIfAbsent(id, PlayerData::new); }

    public Optional<PlayerData> byName(String name) {
        return players.values().stream().filter(d -> d.name.equalsIgnoreCase(name)).findFirst();
    }

    public Collection<PlayerData> all() { return players.values(); }

    public Clan clanOf(UUID id) {
        for (Clan c : clans.values()) if (c.members.containsKey(id)) return c;
        return null;
    }

    public boolean clanmates(UUID a, UUID b) {
        Clan c = clanOf(a);
        return c != null && c.members.containsKey(b);
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(playersFile);
        ConfigurationSection ps = y.getConfigurationSection("players");
        if (ps != null) for (String k : ps.getKeys(false)) {
            ConfigurationSection s = ps.getConfigurationSection(k);
            PlayerData d = get(UUID.fromString(k));
            d.name = s.getString("name", "");
            d.balance = s.getLong("balance");
            d.bounty = s.getLong("bounty");
            d.starterGranted = s.getBoolean("starterGranted");
            d.pendingLogoutDeath = s.getBoolean("pendingLogoutDeath");
            d.sellWindow = s.getLong("sellWindow");
            d.protectionEnded = s.getBoolean("protectionEnded");
            d.soldToday = s.getLong("soldToday");
            for (String p : s.getStringList("powerups")) try { d.powerups.add(Powerup.valueOf(p)); } catch (IllegalArgumentException ignored) { }
            ConfigurationSection items = s.getConfigurationSection("pendingRespawnItems");
            if (items != null) for (String slot : items.getKeys(false))
                d.pendingRespawnItems.put(Integer.parseInt(slot), ItemStack.deserializeBytes(Base64.getDecoder().decode(items.getString(slot))));
        }
        YamlConfiguration c = YamlConfiguration.loadConfiguration(clansFile);
        ConfigurationSection cs = c.getConfigurationSection("clans");
        if (cs != null) for (String k : cs.getKeys(false)) {
            Clan clan = new Clan(cs.getString(k + ".name", k));
            ConfigurationSection m = cs.getConfigurationSection(k + ".members");
            if (m != null) for (String u : m.getKeys(false)) clan.members.put(UUID.fromString(u), Clan.Role.valueOf(m.getString(u)));
            clans.put(clan.name.toLowerCase(Locale.ROOT), clan);
        }
        ConfigurationSection rs = c.getConfigurationSection("requests");
        if (rs != null) for (String u : rs.getKeys(false))
            requests.put(UUID.fromString(u), new Clan.Request(rs.getString(u + ".clan"), rs.getLong(u + ".time")));
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (PlayerData d : players.values()) {
            String p = "players." + d.id + ".";
            y.set(p + "name", d.name);
            y.set(p + "balance", d.balance);
            y.set(p + "bounty", d.bounty);
            y.set(p + "starterGranted", d.starterGranted);
            y.set(p + "pendingLogoutDeath", d.pendingLogoutDeath);
            y.set(p + "sellWindow", d.sellWindow);
            y.set(p + "protectionEnded", d.protectionEnded);
            y.set(p + "soldToday", d.soldToday);
            y.set(p + "powerups", d.powerups.stream().map(Enum::name).toList());
            d.pendingRespawnItems.forEach((slot, item) ->
                    y.set(p + "pendingRespawnItems." + slot, Base64.getEncoder().encodeToString(item.serializeAsBytes())));
        }
        YamlConfiguration c = new YamlConfiguration();
        for (Clan clan : clans.values()) {
            String p = "clans." + clan.name.toLowerCase(Locale.ROOT) + ".";
            c.set(p + "name", clan.name);
            clan.members.forEach((u, r) -> c.set(p + "members." + u, r.name()));
        }
        requests.forEach((u, r) -> { c.set("requests." + u + ".clan", r.clan()); c.set("requests." + u + ".time", r.time()); });
        try {
            y.save(playersFile);
            c.save(clansFile);
        } catch (IOException e) {
            pl.getLogger().log(Level.SEVERE, "Could not save SoulEnergy data", e);
        }
    }
}
