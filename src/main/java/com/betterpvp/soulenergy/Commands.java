package com.betterpvp.soulenergy;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/** Section 7 (and the clan commands from section 6). */
final class Commands {
    private Commands() { }

    private record Cmd(String usage, int minArgs, String perm, BiConsumer<CommandSender, String[]> run,
                       BiFunction<CommandSender, Integer, Collection<String>> complete) implements BasicCommand {
        @Override
        public void execute(CommandSourceStack src, String[] args) {
            if (args.length < minArgs) src.getSender().sendMessage(SoulEnergy.getPlugin(SoulEnergy.class).msg("usage", "usage", usage));
            else run.accept(src.getSender(), args);
        }

        @Override
        public Collection<String> suggest(CommandSourceStack src, String[] args) {
            int i = Math.max(0, args.length - 1);
            String prefix = args.length == 0 ? "" : args[i].toLowerCase(Locale.ROOT);
            return complete.apply(src.getSender(), i).stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }

        @Override public String permission() { return perm; }
    }

    private static BiFunction<CommandSender, Integer, Collection<String>> none() { return (s, i) -> List.of(); }

    private static BiFunction<CommandSender, Integer, Collection<String>> first(java.util.function.Function<CommandSender, Collection<String>> f) {
        return (s, i) -> i == 0 ? f.apply(s) : List.of();
    }

    private static List<String> online(CommandSender except) {
        return Bukkit.getOnlinePlayers().stream().filter(p -> p != except).map(Player::getName).toList();
    }

    static void register(SoulEnergy pl, io.papermc.paper.command.brigadier.Commands reg) {
        // Player-only wrapper
        java.util.function.Function<BiConsumer<Player, String[]>, BiConsumer<CommandSender, String[]>> player = f -> (s, a) -> {
            if (s instanceof Player p) f.accept(p, a);
            else s.sendMessage(pl.msg("players-only"));
        };

        reg.register("tokens", "Show your Soul Energy and bounty", new Cmd("/tokens", 0, null, player.apply((p, a) -> {
            PlayerData d = pl.store.get(p.getUniqueId());
            p.sendMessage(pl.msg("balance", "balance", d.balance, "bounty", d.bounty));
        }), none()));

        reg.register("give_tokens", "Give Soul Energy to a player", new Cmd("/give_tokens <player> <amount>", 2, null, player.apply((p, a) -> {
            Player t = Bukkit.getPlayerExact(a[0]);
            if (t == null || t == p) { p.sendMessage(pl.msg("player-not-found")); return; }
            PlayerData d = pl.store.get(p.getUniqueId());
            long n = parse(a[1]);
            if (n <= 0 || n > d.balance) { p.sendMessage(n > d.balance ? pl.msg("cant-afford") : pl.msg("bad-amount")); return; }
            if (pl.combat.inCombat(p.getUniqueId())) { p.sendMessage(pl.msg("combat-blocked")); return; }
            d.giveAway(n);
            pl.store.get(t.getUniqueId()).gain(n);
            pl.store.save();
            p.sendMessage(pl.msg("gave", "n", n, "name", t.getName()));
            t.sendMessage(pl.msg("got-gift", "n", n, "name", p.getName()));
        }), (s, i) -> i == 0 ? online(s) : List.of()));

        reg.register("set_tokens", "Set a player's Soul Energy (admin)", new Cmd("/set_tokens <player> <amount>", 2, "tokens.admin", (s, a) -> {
            Optional<PlayerData> t = pl.store.byName(a[0]);
            if (t.isEmpty()) { s.sendMessage(pl.msg("player-not-found")); return; }
            long n = parse(a[1]);
            if (n < 0) { s.sendMessage(pl.msg("bad-amount")); return; }
            t.get().set(n);
            pl.store.save();
            s.sendMessage(pl.msg("set", "name", t.get().name, "n", n, "bounty", t.get().bounty));
        }, first(s -> pl.store.all().stream().map(d -> d.name).filter(n -> !n.isEmpty()).toList())));

        reg.register("shop", "Open the Soul Energy shop", new Cmd("/shop [books|powerups]", 0, null, player.apply((p, a) -> {
            if (a.length == 0) pl.shop.openHub(p);
            else if (a[0].equalsIgnoreCase("books")) pl.shop.openList(p, true);
            else if (a[0].equalsIgnoreCase("powerups")) pl.shop.openList(p, false);
            else p.sendMessage(pl.msg("usage", "usage", "/shop [books|powerups]"));
        }), first(s -> List.of("books", "powerups"))));

        Clans c = pl.clans;
        BiFunction<CommandSender, Integer, Collection<String>> clanNames = first(s -> pl.store.clans.values().stream().map(x -> x.name).toList());
        BiFunction<CommandSender, Integer, Collection<String>> members = first(s -> s instanceof Player p ? c.memberNames(p) : List.of());
        BiFunction<CommandSender, Integer, Collection<String>> pending = first(s -> s instanceof Player p ? c.pendingNames(p) : List.of());
        reg.register("make_clan", "Create a clan", new Cmd("/make_clan <name>", 1, null, player.apply((p, a) -> c.make(p, a[0])), none()));
        reg.register("request_clan", "Ask to join a clan", new Cmd("/request_clan <name>", 1, null, player.apply((p, a) -> c.request(p, a[0])), clanNames));
        reg.register("clan_accept", "Accept a join request", new Cmd("/clan_accept <player>", 1, null, player.apply((p, a) -> c.accept(p, a[0])), pending));
        reg.register("clan_reject", "Reject a join request", new Cmd("/clan_reject <player>", 1, null, player.apply((p, a) -> c.reject(p, a[0])), pending));
        reg.register("make_cochief", "Promote a member to co-chief", new Cmd("/make_cochief <player>", 1, null, player.apply((p, a) -> c.cochief(p, a[0])), members));
        reg.register("exile", "Remove a member from your clan", new Cmd("/exile <player>", 1, null, player.apply((p, a) -> c.exile(p, a[0])), members));
        reg.register("leave_clan", "Leave your clan", new Cmd("/leave_clan", 0, null, player.apply((p, a) -> c.leave(p)), none()));
        reg.register("transfer_chief", "Make another member chief", new Cmd("/transfer_chief <player>", 1, null, player.apply((p, a) -> c.transfer(p, a[0])), members));
        reg.register("disband_clan", "Disband your clan", new Cmd("/disband_clan", 0, null, player.apply((p, a) -> c.disband(p)), none()));
        reg.register("clan_info", "Show clan members", new Cmd("/clan_info [name]", 0, null, (s, a) -> c.info(s, a.length > 0 ? a[0] : null), clanNames));
    }

    private static long parse(String s) {
        try { return Long.parseLong(s); } catch (NumberFormatException e) { return -1; }
    }
}
