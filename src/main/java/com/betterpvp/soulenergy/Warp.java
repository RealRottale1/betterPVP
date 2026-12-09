package com.betterpvp.soulenergy;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.stream.Stream;

/** /warp <player>: ask to teleport to someone; they accept or deny, and it fails on its own after a timeout. */
final class Warp implements BasicCommand, Listener {
    private record Request(UUID target, long time, BukkitTask expiry) { }

    private final SoulEnergy pl;
    private final Map<UUID, Request> outgoing = new HashMap<>(); // requester -> their one pending request

    Warp(SoulEnergy pl) { this.pl = pl; }

    @Override
    public void execute(CommandSourceStack src, String[] args) {
        if (!(src.getSender() instanceof Player p)) { src.getSender().sendMessage(pl.msg("players-only")); return; }
        if (args.length == 0) { p.sendMessage(pl.msg("usage", "usage", "/warp <player> | /warp accept [player] | /warp deny [player]")); return; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "accept" -> answer(p, args.length > 1 ? args[1] : null, true);
            case "deny" -> answer(p, args.length > 1 ? args[1] : null, false);
            default -> request(p, args[0]);
        }
    }

    private void request(Player p, String name) {
        if (pl.combat.inCombat(p.getUniqueId())) { p.sendMessage(pl.msg("combat-blocked")); return; }
        Player t = Bukkit.getPlayerExact(name);
        if (t == null || t == p) { p.sendMessage(pl.msg("player-not-found")); return; }
        cancel(p.getUniqueId()); // one outgoing request at a time; a new one replaces the old
        UUID id = p.getUniqueId();
        long secs = pl.num("warp.timeout-seconds");
        BukkitTask expiry = Bukkit.getScheduler().runTaskLater(pl, () -> {
            Request r = outgoing.remove(id);
            if (r == null) return;
            pl.send(id, pl.msg("warp-expired", "name", pl.name(r.target())));
            pl.send(r.target(), pl.msg("warp-expired", "name", pl.name(id)));
        }, secs * 20);
        outgoing.put(id, new Request(t.getUniqueId(), System.currentTimeMillis(), expiry));
        p.sendMessage(pl.msg("warp-sent", "name", t.getName(), "seconds", secs));
        t.sendMessage(pl.msg("warp-notice", "name", p.getName(), "seconds", secs).appendSpace()
                .append(pl.msg("warp-accept-button").clickEvent(ClickEvent.runCommand("/warp accept " + p.getName()))).appendSpace()
                .append(pl.msg("warp-deny-button").clickEvent(ClickEvent.runCommand("/warp deny " + p.getName()))));
    }

    /** Requests waiting on this player, newest first. */
    private List<UUID> incoming(UUID target) {
        return outgoing.entrySet().stream().filter(e -> e.getValue().target().equals(target))
                .sorted(Comparator.comparingLong((Map.Entry<UUID, Request> e) -> e.getValue().time()).reversed())
                .map(Map.Entry::getKey).toList();
    }

    private void answer(Player t, String name, boolean accept) {
        List<UUID> in = incoming(t.getUniqueId());
        UUID req = name == null ? in.stream().findFirst().orElse(null)
                : in.stream().filter(u -> pl.name(u).equalsIgnoreCase(name)).findFirst().orElse(null);
        if (req == null) { t.sendMessage(pl.msg("warp-none")); return; }
        cancel(req);
        Player p = Bukkit.getPlayer(req);
        if (p == null) { t.sendMessage(pl.msg("player-not-found")); return; }
        if (!accept) {
            p.sendMessage(pl.msg("warp-denied", "name", t.getName()));
            t.sendMessage(pl.msg("warp-you-denied", "name", p.getName()));
            return;
        }
        if (pl.combat.inCombat(req)) { // re-checked: they may have started a fight while waiting
            p.sendMessage(pl.msg("combat-blocked"));
            t.sendMessage(pl.msg("warp-requester-in-combat", "name", p.getName()));
            return;
        }
        p.teleport(t.getLocation());
        p.sendMessage(pl.msg("warp-done", "name", t.getName()));
        t.sendMessage(pl.msg("warp-accepted", "name", p.getName()));
    }

    private void cancel(UUID requester) {
        Request r = outgoing.remove(requester);
        if (r != null) r.expiry().cancel();
    }

    @Override
    public Collection<String> suggest(CommandSourceStack src, String[] args) {
        Player self = src.getSender() instanceof Player x ? x : null;
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        Stream<String> options;
        if (args.length <= 1)
            options = Stream.concat(Stream.of("accept", "deny"), Bukkit.getOnlinePlayers().stream().filter(o -> o != self).map(Player::getName));
        else if (args.length == 2 && self != null && (args[0].equalsIgnoreCase("accept") || args[0].equalsIgnoreCase("deny")))
            options = incoming(self.getUniqueId()).stream().map(pl::name);
        else return List.of();
        return options.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        cancel(id);
        for (UUID r : incoming(id)) {
            cancel(r);
            pl.send(r, pl.msg("warp-expired", "name", e.getPlayer().getName()));
        }
    }
}
