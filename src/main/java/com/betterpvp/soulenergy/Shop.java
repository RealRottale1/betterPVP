package com.betterpvp.soulenergy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Section 8.1: hub, three list menus and a confirmation screen. Every click in these menus is cancelled. */
public final class Shop implements Listener {
    /** Exactly one of powerup, book or mob is set. */
    record Entry(String name, String desc, Material icon, long price, Powerup powerup, CustomEnchant book, Spawners.Mob mob) {
        private Kind kind() { return powerup != null ? Kind.POWERUPS : book != null ? Kind.BOOKS : Kind.MOBS; }
    }

    private enum Kind { HUB, BOOKS, POWERUPS, MOBS, CONFIRM }

    private static final class Menu implements InventoryHolder {
        final Kind kind;
        final List<Entry> entries;
        Inventory inv;

        Menu(Kind kind, List<Entry> entries) { this.kind = kind; this.entries = entries; }

        @Override public Inventory getInventory() { return inv; }
    }

    private static final int BALANCE = 22, CONFIRM = 11, CANCEL = 15;          // 3-row hub/confirm
    private static final int LIST_SIZE = 45, LIST_BACK = 36, LIST_BALANCE = 40; // 5-row lists

    /** Entry i sits in a 7-wide grid starting at slot 10 (rows 2-4, framed by empty columns). */
    private static int slotOf(int i) { return 10 + (i / 7) * 9 + i % 7; }

    private static int indexOf(int slot) {
        int rel = slot - 10;
        return rel < 0 || rel % 9 >= 7 ? -1 : (rel / 9) * 7 + rel % 9;
    }
    private final SoulEnergy pl;

    Shop(SoulEnergy pl) { this.pl = pl; }

    private List<Entry> entries(Kind kind) {
        List<Entry> l = new ArrayList<>();
        if (kind == Kind.BOOKS) for (CustomEnchant ce : CustomEnchant.values())
            l.add(new Entry(ce.display + " Book", ce.description, Material.ENCHANTED_BOOK, pl.num("prices.books." + ce.id), null, ce, null));
        else if (kind == Kind.POWERUPS) for (Powerup u : Powerup.values())
            l.add(new Entry(u.display, u.description, u.icon, pl.num("prices.powerups." + u.id), u, null, null));
        else for (Spawners.Mob m : Spawners.MOBS)
            l.add(new Entry(m.display(), m.description(), m.material(), pl.num("prices.mobs." + m.id()), null, null, m));
        l.sort(Comparator.comparingLong(Entry::price).thenComparing(Entry::name));
        return l;
    }

    private static Component plain(String s, NamedTextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack icon(Material m, Component name, List<Component> lore, boolean glint) {
        ItemStack it = ItemStack.of(m);
        it.editMeta(meta -> {
            meta.itemName(name);
            meta.lore(lore);
            if (glint) meta.setEnchantmentGlintOverride(true);
            meta.addItemFlags(ItemFlag.values());
        });
        return it;
    }

    private Inventory create(Menu m, String title) { return create(m, title, 27); }

    private Inventory create(Menu m, String title, int size) {
        m.inv = Bukkit.createInventory(m, size, Component.text(title));
        return m.inv;
    }

    private void balance(Inventory inv, Player p) { balance(inv, p, BALANCE); }

    private void balance(Inventory inv, Player p, int slot) {
        inv.setItem(slot, icon(Material.SUNFLOWER, plain(pl.getConfig().getString("messages.currency") + ": " + pl.store.get(p.getUniqueId()).balance, NamedTextColor.GOLD), List.of(), true));
    }

    void openHub(Player p) {
        Inventory inv = create(new Menu(Kind.HUB, List.of()), "Shop");
        inv.setItem(11, icon(Material.ENCHANTED_BOOK, plain("Enchantment Books", NamedTextColor.LIGHT_PURPLE), List.of(), false));
        inv.setItem(13, icon(Material.EMERALD, plain("Sell", NamedTextColor.GREEN), List.of(plain("Trade items for " + pl.getConfig().getString("messages.currency"), NamedTextColor.GRAY)), false));
        inv.setItem(15, icon(Material.NETHER_STAR, plain("Power-ups", NamedTextColor.AQUA), List.of(), false));
        inv.setItem(4, icon(Material.SPAWNER, plain("Pets & Spawners", NamedTextColor.GREEN), List.of(), false));
        balance(inv, p);
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.6f, 1f);
    }

    void openList(Player p, boolean books) { openList(p, books ? Kind.BOOKS : Kind.POWERUPS); }

    void openMobs(Player p) { openList(p, Kind.MOBS); }

    private void openList(Player p, Kind kind) {
        List<Entry> list = entries(kind);
        String title = kind == Kind.BOOKS ? "Enchantment Books" : kind == Kind.POWERUPS ? "Power-ups" : "Pets & Spawners";
        Inventory inv = create(new Menu(kind, list), title, LIST_SIZE);
        PlayerData d = pl.store.get(p.getUniqueId());
        for (int i = 0; i < list.size(); i++) {
            Entry en = list.get(i);
            List<Component> lore = new ArrayList<>(List.of(plain(en.desc, NamedTextColor.GRAY), plain("Price: " + en.price + " " + pl.getConfig().getString("messages.currency"), NamedTextColor.GOLD)));
            if (en.powerup != null && d.powerups.contains(en.powerup)) lore.add(plain("Active", NamedTextColor.GREEN));
            else if (d.balance < en.price) lore.add(plain("You can't afford this", NamedTextColor.RED));
            inv.setItem(slotOf(i), icon(en.icon, plain(en.name, NamedTextColor.YELLOW), lore, en.powerup != null && d.powerups.contains(en.powerup)));
        }
        inv.setItem(LIST_BACK, icon(Material.ARROW, plain("Back", NamedTextColor.WHITE), List.of(), false));
        balance(inv, p, LIST_BALANCE);
        p.openInventory(inv);
    }

    private void openConfirm(Player p, Entry en) {
        Inventory inv = create(new Menu(Kind.CONFIRM, List.of(en)), "Confirm purchase");
        inv.setItem(13, icon(en.icon, plain(en.name, NamedTextColor.YELLOW), List.of(plain(en.desc, NamedTextColor.GRAY),
                plain("Price: " + en.price + " " + pl.getConfig().getString("messages.currency"), NamedTextColor.GOLD)), false));
        inv.setItem(CONFIRM, icon(Material.LIME_CONCRETE, plain("Confirm", NamedTextColor.GREEN), List.of(), false));
        inv.setItem(CANCEL, icon(Material.RED_CONCRETE, plain("Cancel", NamedTextColor.RED), List.of(), false));
        balance(inv, p);
        p.openInventory(inv);
    }

    /** Everything is re-validated at confirm time. */
    private void buy(Player p, Entry en) {
        PlayerData d = pl.store.get(p.getUniqueId());
        if (pl.getConfig().getBoolean("shop-blocked-in-combat") && pl.combat.inCombat(p.getUniqueId())) fail(p, pl.msg("combat-blocked"));
        else if (en.powerup != null && d.powerups.contains(en.powerup)) fail(p, pl.msg("already-owned"));
        else if (d.balance < en.price) fail(p, pl.msg("cant-afford"));
        else if (en.powerup == null && p.getInventory().firstEmpty() == -1) fail(p, pl.msg("inventory-full"));
        else {
            d.spend(en.price);
            if (en.powerup != null) {
                d.powerups.add(en.powerup);
                pl.powerups.apply(p);
            } else p.getInventory().addItem(en.book != null ? Enchants.book(en.book) : pl.spawners.item(en.mob));
            pl.store.save();
            p.sendMessage(pl.msg("bought", "item", en.name));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
        }
        openList(p, en.kind());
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
                    : slot == 13 ? () -> pl.sell.openHub(p) : slot == 4 ? () -> openMobs(p) : null;
            case BOOKS, POWERUPS, MOBS -> {
                int i = indexOf(slot);
                if (slot == LIST_BACK) yield () -> openHub(p);
                yield i >= 0 && i < m.entries.size() ? () -> openConfirm(p, m.entries.get(i)) : null;
            }
            case CONFIRM -> {
                Entry en = m.entries.getFirst();
                yield slot == CONFIRM ? () -> buy(p, en) : slot == CANCEL ? () -> openList(p, en.kind()) : null;
            }
        };
        if (next != null) {
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
            Bukkit.getScheduler().runTask(pl, next); // never swap inventories inside the click handler
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (e.getPlayer().getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) e.getPlayer().closeInventory();
    }
}
