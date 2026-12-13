package com.betterpvp.soulenergy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The Sell section of /shop: trade bundles of items for Soul Energy. Renewables share a daily cap; non-renewables don't. */
public final class Sell implements Listener {
    record Offer(Material item, int amount, int reward, boolean renewable) { }

    private enum Kind { HUB, RENEWABLE, NON_RENEWABLE, CONFIRM }

    private static final class Menu implements InventoryHolder {
        final Kind kind;
        final List<Offer> offers;
        Inventory inv;

        Menu(Kind kind, List<Offer> offers) { this.kind = kind; this.offers = offers; }

        @Override public Inventory getInventory() { return inv; }
    }

    private static final int BACK = 18, BALANCE = 22, CONFIRM = 11, CANCEL = 15;
    private static final int LIST_SIZE = 45, LIST_BACK = 36, LIST_BALANCE = 40;
    private final SoulEnergy pl;

    Sell(SoulEnergy pl) { this.pl = pl; }

    /** Bundles that can be sold now: limited by what the player carries and, for renewables, today's remaining cap. */
    static int bundles(int have, int amount, int reward, boolean renewable, long capLeft) {
        int n = have / amount;
        return renewable ? (int) Math.min(n, Math.max(0, capLeft) / reward) : n;
    }

    private List<Offer> offers(boolean renewable) {
        List<Offer> out = new ArrayList<>();
        ConfigurationSection s = pl.getConfig().getConfigurationSection(renewable ? "sell.renewable" : "sell.non-renewable");
        if (s == null) return out;
        for (String k : s.getKeys(false)) {
            Material m = Material.matchMaterial(k);
            int amount = s.getInt(k + ".amount"), reward = s.getInt(k + ".reward");
            if (m == null || amount <= 0 || reward <= 0) pl.getLogger().warning("Sell: bad entry sell." + k);
            else out.add(new Offer(m, amount, reward, renewable));
        }
        return out;
    }

    private long windowMs() { return pl.num("sell.renewable-reset-hours") * 3_600_000L; }

    /** Windows are fixed slots counted from the Unix epoch (UTC), e.g. 00:00-12:00 and 12:00-24:00 for 12 hours. */
    private long window() { return System.currentTimeMillis() / windowMs(); }

    private String untilReset() {
        long m = ((window() + 1) * windowMs() - System.currentTimeMillis() + 59_999) / 60_000;
        return m / 60 + "h " + m % 60 + "m";
    }

    /** Renewable Soul Energy this player can still earn in the current window. */
    private long capLeft(PlayerData d) {
        long window = window();
        if (d.sellWindow != window) { d.sellWindow = window; d.soldToday = 0; }
        return pl.num("sell.renewable-cap") - d.soldToday;
    }

    // Only plain items count, so what we count is exactly what we can remove (renamed/damaged items are skipped).
    private static int count(Player p, Material m) {
        ItemStack plain = ItemStack.of(m);
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.isSimilar(plain)) n += it.getAmount();
        return n;
    }

    private static void take(Player p, Material m, int total) {
        ItemStack plain = ItemStack.of(m);
        ItemStack[] c = p.getInventory().getStorageContents();
        for (int i = 0; i < c.length && total > 0; i++) {
            if (c[i] == null || !c[i].isSimilar(plain)) continue;
            int t = Math.min(total, c[i].getAmount());
            total -= t;
            c[i] = c[i].getAmount() == t ? null : c[i].asQuantity(c[i].getAmount() - t);
        }
        p.getInventory().setStorageContents(c);
    }

    private static Component plain(String s, NamedTextColor c) { return Component.text(s, c).decoration(TextDecoration.ITALIC, false); }

    private static ItemStack icon(Material m, Component name, List<Component> lore) {
        ItemStack it = ItemStack.of(m);
        it.editMeta(meta -> {
            meta.itemName(name);
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.values());
        });
        return it;
    }

    private static String name(Material m) {
        String s = m.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String qty(int n) {
        return n >= 64 && n % 64 == 0 ? n + " (" + n / 64 + " stack" + (n == 64 ? "" : "s") + ")" : String.valueOf(n);
    }

    private String cur() { return pl.getConfig().getString("messages.currency"); }

    private Inventory create(Menu m, String title, int size, Player p, int balanceSlot) {
        m.inv = Bukkit.createInventory(m, size, Component.text(title));
        ItemStack bal = icon(Material.SUNFLOWER, plain(cur() + ": " + pl.store.get(p.getUniqueId()).balance, NamedTextColor.GOLD), List.of());
        bal.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        m.inv.setItem(balanceSlot, bal);
        return m.inv;
    }

    private String limitLine(Player p) {
        PlayerData d = pl.store.get(p.getUniqueId());
        long cap = pl.num("sell.renewable-cap");
        return "Limit: " + (cap - capLeft(d)) + "/" + cap + " " + cur() + " (resets in " + untilReset() + ")";
    }

    void openHub(Player p) {
        Inventory inv = create(new Menu(Kind.HUB, List.of()), "Sell", 27, p, BALANCE);
        inv.setItem(11, icon(Material.WHEAT, plain("Renewable", NamedTextColor.GREEN), List.of(plain("Crops", NamedTextColor.GRAY), plain(limitLine(p), NamedTextColor.YELLOW))));
        inv.setItem(15, icon(Material.DIAMOND, plain("Non-renewable", NamedTextColor.AQUA), List.of(plain("Rare items", NamedTextColor.GRAY), plain("Unlimited", NamedTextColor.YELLOW))));
        inv.setItem(BACK, icon(Material.ARROW, plain("Back", NamedTextColor.WHITE), List.of()));
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.6f, 1f);
    }

    void openList(Player p, boolean renewable) {
        List<Offer> list = offers(renewable);
        Inventory inv = create(new Menu(renewable ? Kind.RENEWABLE : Kind.NON_RENEWABLE, list), renewable ? "Sell: Renewable" : "Sell: Non-renewable", LIST_SIZE, p, LIST_BALANCE);
        long left = capLeft(pl.store.get(p.getUniqueId()));
        for (int i = 0; i < list.size(); i++) {
            Offer o = list.get(i);
            int have = count(p, o.item);
            List<Component> lore = new ArrayList<>(List.of(
                    plain("Sell " + qty(o.amount) + " for " + o.reward + " " + cur(), NamedTextColor.GOLD),
                    plain("You have: " + have, NamedTextColor.GRAY)));
            if (renewable && left < o.reward) lore.add(plain("Daily limit reached", NamedTextColor.RED));
            else if (have < o.amount) lore.add(plain("Not enough to sell", NamedTextColor.RED));
            else lore.add(plain("Click to sell", NamedTextColor.GREEN));
            inv.setItem(10 + (i / 7) * 9 + i % 7, icon(o.item, plain(name(o.item), NamedTextColor.YELLOW), lore));
        }
        if (renewable) inv.setItem(4, icon(Material.CLOCK, plain(limitLine(p), NamedTextColor.YELLOW), List.of()));
        inv.setItem(LIST_BACK, icon(Material.ARROW, plain("Back", NamedTextColor.WHITE), List.of()));
        p.openInventory(inv);
    }

    private void openConfirm(Player p, Offer o) {
        int n = bundles(count(p, o.item), o.amount, o.reward, o.renewable, capLeft(pl.store.get(p.getUniqueId())));
        if (n == 0) { fail(p, pl.msg(o.renewable && count(p, o.item) >= o.amount ? "sell-limit-reached" : "sell-not-enough",
                "item", name(o.item), "cap", pl.num("sell.renewable-cap"), "hours", pl.num("sell.renewable-reset-hours"))); return; }
        Inventory inv = create(new Menu(Kind.CONFIRM, List.of(o)), "Confirm sale", 27, p, BALANCE);
        inv.setItem(13, icon(o.item, plain("Sell " + n * o.amount + " " + name(o.item), NamedTextColor.YELLOW),
                List.of(plain("You get " + n * o.reward + " " + cur(), NamedTextColor.GOLD))));
        inv.setItem(CONFIRM, icon(Material.LIME_CONCRETE, plain("Confirm", NamedTextColor.GREEN), List.of()));
        inv.setItem(CANCEL, icon(Material.RED_CONCRETE, plain("Cancel", NamedTextColor.RED), List.of()));
        p.openInventory(inv);
    }

    /** Re-validated at confirm time: inventory and the daily cap may have changed. */
    private void sell(Player p, Offer o) {
        PlayerData d = pl.store.get(p.getUniqueId());
        int n = bundles(count(p, o.item), o.amount, o.reward, o.renewable, capLeft(d));
        if (n == 0) fail(p, pl.msg(o.renewable && count(p, o.item) >= o.amount ? "sell-limit-reached" : "sell-not-enough",
                "item", name(o.item), "cap", pl.num("sell.renewable-cap"), "hours", pl.num("sell.renewable-reset-hours")));
        else {
            take(p, o.item, n * o.amount);
            d.gain((long) n * o.reward);
            if (o.renewable) d.soldToday += (long) n * o.reward;
            pl.store.save();
            p.sendMessage(pl.msg("sold", "amount", n * o.amount, "item", name(o.item), "n", n * o.reward));
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        }
        openList(p, o.renewable);
    }

    private void fail(Player p, Component msg) {
        p.sendMessage(msg);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Menu m)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory() || !(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        Runnable next = switch (m.kind) {
            case HUB -> slot == 11 ? () -> openList(p, true) : slot == 15 ? () -> openList(p, false)
                    : slot == BACK ? () -> pl.shop.openHub(p) : null;
            case RENEWABLE, NON_RENEWABLE -> {
                int rel = slot - 10, i = rel < 0 || rel % 9 >= 7 ? -1 : (rel / 9) * 7 + rel % 9;
                if (slot == LIST_BACK) yield () -> openHub(p);
                yield i >= 0 && i < m.offers.size() ? () -> openConfirm(p, m.offers.get(i)) : null;
            }
            case CONFIRM -> {
                Offer o = m.offers.getFirst();
                yield slot == CONFIRM ? () -> sell(p, o) : slot == CANCEL ? () -> openList(p, o.renewable) : null;
            }
        };
        if (next != null) {
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
            Bukkit.getScheduler().runTask(pl, next);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
    }
}
