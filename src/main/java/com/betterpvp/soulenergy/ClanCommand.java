package com.betterpvp.soulenergy;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;

/** Every clan action lives under /clan <subcommand>. */
final class ClanCommand implements BasicCommand {
    private static final Map<String, String> USAGE = new LinkedHashMap<>();
    static {
        USAGE.put("create", "/clan create <name>");
        USAGE.put("join", "/clan join <clan>");
        USAGE.put("invite", "/clan invite <player>");
        USAGE.put("decline", "/clan decline <clan>");
        USAGE.put("accept", "/clan accept <player>");
        USAGE.put("reject", "/clan reject <player>");
        USAGE.put("cochief", "/clan cochief <player>");
        USAGE.put("exile", "/clan exile <player>");
        USAGE.put("transfer", "/clan transfer <player>");
        USAGE.put("leave", "/clan leave");
        USAGE.put("disband", "/clan disband");
        USAGE.put("members", "/clan members [clan]");
        USAGE.put("list", "/clan list");
    }

    private final SoulEnergy pl;

    ClanCommand(SoulEnergy pl) { this.pl = pl; }

    @Override
    public void execute(CommandSourceStack src, String[] args) {
        CommandSender s = src.getSender();
        Clans c = pl.clans;
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        String arg = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "members" -> { c.info(s, arg); return; }
            case "list" -> { c.list(s); return; }
            case "help" -> { s.sendMessage(pl.msg("clan-help", "commands", String.join("\n", USAGE.values()))); return; }
        }
        if (!USAGE.containsKey(sub)) { s.sendMessage(pl.msg("clan-help", "commands", String.join("\n", USAGE.values()))); return; }
        if (!(s instanceof Player p)) { s.sendMessage(pl.msg("players-only")); return; }
        boolean needsArg = USAGE.get(sub).contains("<");
        if (needsArg && arg == null) { p.sendMessage(pl.msg("usage", "usage", USAGE.get(sub))); return; }
        switch (sub) {
            case "create" -> c.make(p, arg);
            case "join" -> c.join(p, arg);
            case "invite" -> c.invite(p, arg);
            case "decline" -> c.decline(p, arg);
            case "accept" -> c.accept(p, arg);
            case "reject" -> c.reject(p, arg);
            case "cochief" -> c.cochief(p, arg);
            case "exile" -> c.exile(p, arg);
            case "transfer" -> c.transfer(p, arg);
            case "leave" -> c.leave(p);
            case "disband" -> c.disband(p);
            default -> { }
        }
    }

    @Override
    public Collection<String> suggest(CommandSourceStack src, String[] args) {
        CommandSender s = src.getSender();
        Collection<String> options;
        if (args.length <= 1) options = USAGE.keySet();
        else if (args.length == 2) {
            Player p = s instanceof Player x ? x : null;
            options = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "join", "members" -> pl.store.clans.values().stream().map(x -> x.name).toList();
                case "decline" -> p == null ? List.of() : pl.clans.inviteNames(p);
                case "invite" -> Bukkit.getOnlinePlayers().stream().filter(o -> pl.store.clanOf(o.getUniqueId()) == null).map(Player::getName).toList();
                case "accept", "reject" -> p == null ? List.of() : pl.clans.pendingNames(p);
                case "cochief", "exile", "transfer" -> p == null ? List.of() : pl.clans.memberNames(p);
                default -> List.of();
            };
        } else return List.of();
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
