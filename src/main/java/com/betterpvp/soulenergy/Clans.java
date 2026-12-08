package com.betterpvp.soulenergy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.*;
import java.util.stream.Collectors;

/** Section 6. Clanmates are invisible to the combat system (see Store#clanmates). */
public final class Clans implements Listener {
    private final SoulEnergy pl;
    private final Map<UUID, Long> rejectedAt = new HashMap<>();

    Clans(SoulEnergy pl) { this.pl = pl; }

    private Store st() { return pl.store; }

    private boolean expired(Clan.Request r) {
        return System.currentTimeMillis() - r.time() > pl.num("clans.request-expiry-hours") * 3_600_000L || !st().clans.containsKey(r.clan());
    }

    private boolean blockedByCombat(Player p, UUID who) {
        if (!pl.combat.inCombat(who)) return false;
        p.sendMessage(who.equals(p.getUniqueId()) ? pl.msg("combat-blocked") : pl.msg("clan-target-in-combat", "name", pl.name(who)));
        return true;
    }

    /** The sender's clan, or null after telling them they have none. */
    private Clan own(Player p) {
        Clan c = st().clanOf(p.getUniqueId());
        if (c == null) p.sendMessage(pl.msg("clan-not-member"));
        return c;
    }

    private Clan ownAsChief(Player p) {
        Clan c = own(p);
        if (c != null && c.members.get(p.getUniqueId()) != Clan.Role.CHIEF) {
            p.sendMessage(pl.msg("clan-not-chief"));
            return null;
        }
        return c;
    }

    /** A member of the sender's clan by name, or null after an error message. */
    private UUID member(Player p, Clan c, String name) {
        UUID id = st().byName(name).map(d -> d.id).filter(c.members::containsKey).orElse(null);
        if (id == null) p.sendMessage(pl.msg("clan-target-not-member", "name", name));
        return id;
    }

    private void tellClan(Clan c, Component msg) { c.members.keySet().forEach(u -> pl.send(u, msg)); }

    private Component requestNotice(String name, String clan) {
        return pl.msg("clan-request-notice", "name", name, "clan", clan).appendSpace()
                .append(pl.msg("clan-accept-button").clickEvent(ClickEvent.runCommand("/clan_accept " + name))).appendSpace()
                .append(pl.msg("clan-reject-button").clickEvent(ClickEvent.runCommand("/clan_reject " + name)));
    }

    void make(Player p, String name) {
        if (st().clanOf(p.getUniqueId()) != null) { p.sendMessage(pl.msg("clan-already-in")); return; }
        if (!name.matches("[A-Za-z0-9_]{3,16}")) { p.sendMessage(pl.msg("clan-name-invalid")); return; }
        if (st().clans.containsKey(name.toLowerCase(Locale.ROOT))) { p.sendMessage(pl.msg("clan-name-taken")); return; }
        if (blockedByCombat(p, p.getUniqueId())) return;
        Clan c = new Clan(name);
        c.members.put(p.getUniqueId(), Clan.Role.CHIEF);
        st().clans.put(name.toLowerCase(Locale.ROOT), c);
        st().requests.remove(p.getUniqueId());
        st().save();
        p.sendMessage(pl.msg("clan-created", "clan", name));
    }

    void request(Player p, String name) {
        UUID id = p.getUniqueId();
        if (st().clanOf(id) != null) { p.sendMessage(pl.msg("clan-already-in")); return; }
        Clan c = st().clans.get(name.toLowerCase(Locale.ROOT));
        if (c == null) { p.sendMessage(pl.msg("clan-not-found")); return; }
        long wait = rejectedAt.getOrDefault(id, 0L) + pl.num("clans.request-cooldown-seconds") * 1000 - System.currentTimeMillis();
        if (wait > 0) { p.sendMessage(pl.msg("clan-request-cooldown", "s", (wait + 999) / 1000)); return; }
        Clan.Request old = st().requests.get(id);
        if (old != null && !expired(old)) { p.sendMessage(pl.msg("clan-request-pending")); return; }
        st().requests.put(id, new Clan.Request(c.name.toLowerCase(Locale.ROOT), System.currentTimeMillis()));
        st().save();
        p.sendMessage(pl.msg("clan-request-sent", "clan", c.name));
        c.members.keySet().stream().filter(c::isLeader).forEach(u -> pl.send(u, requestNotice(p.getName(), c.name)));
    }

    /** Finds a pending, unexpired request from {@code name} to the sender's clan (sender must be chief/co-chief). */
    private Map.Entry<UUID, Clan> pending(Player p, String name) {
        Clan c = own(p);
        if (c == null) return null;
        if (!c.isLeader(p.getUniqueId())) { p.sendMessage(pl.msg("clan-not-leader")); return null; }
        UUID req = st().byName(name).map(d -> d.id).orElse(null);
        Clan.Request r = req == null ? null : st().requests.get(req);
        if (r == null || expired(r) || !r.clan().equals(c.name.toLowerCase(Locale.ROOT))) {
            p.sendMessage(pl.msg("clan-no-request", "name", name));
            return null;
        }
        return Map.entry(req, c);
    }

    void accept(Player p, String name) {
        var e = pending(p, name);
        if (e == null || blockedByCombat(p, e.getKey())) return;
        UUID req = e.getKey();
        Clan c = e.getValue();
        st().requests.remove(req);
        if (st().clanOf(req) != null) { st().save(); p.sendMessage(pl.msg("clan-already-in")); return; }
        for (UUID m : c.members.keySet()) pl.combat.endPair(req, m); // normally no-op: membership changes need no combat
        c.members.put(req, Clan.Role.MEMBER);
        st().save();
        tellClan(c, pl.msg("clan-joined", "name", pl.name(req), "clan", c.name));
    }

    void reject(Player p, String name) {
        var e = pending(p, name);
        if (e == null) return;
        st().requests.remove(e.getKey());
        st().save();
        rejectedAt.put(e.getKey(), System.currentTimeMillis());
        pl.send(e.getKey(), pl.msg("clan-rejected", "clan", e.getValue().name));
        p.sendMessage(pl.msg("clan-reject-done", "name", pl.name(e.getKey())));
    }

    void cochief(Player p, String name) {
        Clan c = ownAsChief(p);
        UUID t = c == null ? null : member(p, c, name);
        if (t == null || t.equals(p.getUniqueId())) return;
        c.members.put(t, Clan.Role.COCHIEF);
        st().save();
        tellClan(c, pl.msg("clan-promoted", "name", pl.name(t), "clan", c.name));
    }

    void exile(Player p, String name) {
        Clan c = ownAsChief(p);
        UUID t = c == null ? null : member(p, c, name);
        if (t == null || t.equals(p.getUniqueId()) || blockedByCombat(p, t)) return;
        tellClan(c, pl.msg("clan-exiled", "name", pl.name(t), "clan", c.name));
        c.members.remove(t);
        st().save();
    }

    void leave(Player p) {
        Clan c = own(p);
        if (c == null) return;
        if (c.members.get(p.getUniqueId()) == Clan.Role.CHIEF) { p.sendMessage(pl.msg("clan-chief-cant-leave")); return; }
        if (blockedByCombat(p, p.getUniqueId())) return;
        tellClan(c, pl.msg("clan-left", "name", p.getName(), "clan", c.name));
        c.members.remove(p.getUniqueId());
        st().save();
    }

    void transfer(Player p, String name) {
        Clan c = ownAsChief(p);
        UUID t = c == null ? null : member(p, c, name);
        if (t == null || t.equals(p.getUniqueId())) return;
        c.members.put(p.getUniqueId(), Clan.Role.COCHIEF);
        c.members.put(t, Clan.Role.CHIEF);
        st().save();
        tellClan(c, pl.msg("clan-transferred", "name", pl.name(t), "clan", c.name));
    }

    void disband(Player p) {
        Clan c = ownAsChief(p);
        if (c == null) return;
        for (UUID u : c.members.keySet()) if (blockedByCombat(p, u)) return;
        tellClan(c, pl.msg("clan-disbanded", "clan", c.name));
        String key = c.name.toLowerCase(Locale.ROOT);
        st().clans.remove(key);
        st().requests.values().removeIf(r -> r.clan().equals(key));
        st().save();
    }

    void info(CommandSender s, String name) {
        Clan c = name != null ? st().clans.get(name.toLowerCase(Locale.ROOT))
                : s instanceof Player p ? st().clanOf(p.getUniqueId()) : null;
        if (c == null) { s.sendMessage(pl.msg(name == null ? "clan-not-member" : "clan-not-found")); return; }
        s.sendMessage(pl.msg("clan-info", "clan", c.name,
                "chief", names(c, Clan.Role.CHIEF), "cochiefs", names(c, Clan.Role.COCHIEF), "members", names(c, Clan.Role.MEMBER)));
    }

    private String names(Clan c, Clan.Role r) {
        String s = c.members.entrySet().stream().filter(e -> e.getValue() == r).map(e -> pl.name(e.getKey())).collect(Collectors.joining(", "));
        return s.isEmpty() ? "-" : s;
    }

    /** Names that currently have an unexpired request to the player's clan (for tab completion). */
    List<String> pendingNames(Player p) {
        Clan c = st().clanOf(p.getUniqueId());
        if (c == null) return List.of();
        String key = c.name.toLowerCase(Locale.ROOT);
        return st().requests.entrySet().stream().filter(e -> e.getValue().clan().equals(key) && !expired(e.getValue()))
                .map(e -> pl.name(e.getKey())).toList();
    }

    List<String> memberNames(Player p) {
        Clan c = st().clanOf(p.getUniqueId());
        return c == null ? List.of() : c.members.keySet().stream().filter(u -> !u.equals(p.getUniqueId())).map(pl::name).toList();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Clan c = st().clanOf(p.getUniqueId());
        if (c != null && c.isLeader(p.getUniqueId())) for (String n : pendingNames(p)) p.sendMessage(requestNotice(n, c.name));
    }
}
