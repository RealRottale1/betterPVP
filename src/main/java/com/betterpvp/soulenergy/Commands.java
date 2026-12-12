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

        add(reg, "soul_energy", "Show your Soul Energy and bounty", List.of(), new Cmd("/soul_energy", 0, null, player.apply((p, a) -> {
            PlayerData d = pl.store.get(p.getUniqueId());
            p.sendMessage(pl.msg("balance", "balance", d.balance, "bounty", d.bounty));
        }), none()));

        add(reg, "give_soul_energy", "Give Soul Energy to a player", List.of(), new Cmd("/give_soul_energy <player> <amount>", 2, null, player.apply((p, a) -> {
            Player t = Bukkit.getPlayerExact(a[0]);
            if (t == p) { p.sendMessage(pl.msg("cant-give-self")); return; }
            if (t == null) { p.sendMessage(pl.msg("player-not-found")); return; }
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

        add(reg, "set_soul_energy", "Set a player's Soul Energy (admin)", List.of(), new Cmd("/set_soul_energy <player> <amount>", 2, "soulenergy.admin", (s, a) -> {
            Optional<PlayerData> t = pl.store.byName(a[0]);
            if (t.isEmpty()) { s.sendMessage(pl.msg("player-not-found")); return; }
            long n = parse(a[1]);
            if (n < 0) { s.sendMessage(pl.msg("bad-amount")); return; }
            t.get().set(n);
            pl.store.save();
            s.sendMessage(pl.msg("set", "name", t.get().name, "n", n, "bounty", t.get().bounty));
        }, first(s -> pl.store.all().stream().map(d -> d.name).filter(n -> !n.isEmpty()).toList())));

        add(reg, "shop", "Open the Soul Energy shop", List.of(), new Cmd("/shop [books|powerups|mobs]", 0, null, player.apply((p, a) -> {
            if (a.length == 0) pl.shop.openHub(p);
            else if (a[0].equalsIgnoreCase("books")) pl.shop.openList(p, true);
            else if (a[0].equalsIgnoreCase("powerups")) pl.shop.openList(p, false);
            else if (a[0].equalsIgnoreCase("mobs")) pl.shop.openMobs(p);
            else p.sendMessage(pl.msg("usage", "usage", "/shop [books|powerups|mobs]"));
        }), first(s -> List.of("books", "powerups", "mobs"))));

        add(reg, "sell", "Sell items for Soul Energy", List.of(), new Cmd("/sell", 0, null, player.apply((p, a) -> pl.sell.openHub(p)), none()));
        add(reg, "verity", "Ask Verity a Minecraft question", List.of(), new Cmd("/verity <question>", 1, null, (s, a) -> pl.verity.ask(s, String.join(" ", a)), none()));
        add(reg, "warp", "Ask to teleport to a player", List.of(), pl.warp);
        add(reg, "clan", "Clan commands: /clan help", List.of(), new ClanCommand(pl));
    }

    /** Registers the command plus its underscore-free spelling, e.g. /give_soul_energy and /givesoulenergy. */
    private static void add(io.papermc.paper.command.brigadier.Commands reg, String label, String desc, List<String> aliases, BasicCommand cmd) {
        List<String> all = new ArrayList<>(aliases);
        if (label.contains("_")) all.add(label.replace("_", ""));
        reg.register(label, desc, all, cmd);
    }

    private static long parse(String s) {
        try { return Long.parseLong(s); } catch (NumberFormatException e) { return -1; }
    }
}