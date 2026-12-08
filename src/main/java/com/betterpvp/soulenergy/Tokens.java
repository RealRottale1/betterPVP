package com.betterpvp.soulenergy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Section 3: the token item (only ever chest loot) and its instant conversion into balance. */
public final class Tokens implements Listener {
    private final SoulEnergy pl;
    private final NamespacedKey key;

    Tokens(SoulEnergy pl) {
        this.pl = pl;
        key = new NamespacedKey(pl, "token");
    }

    ItemStack item() {
        ItemStack it = ItemStack.of(Material.SUNFLOWER);
        it.editMeta(m -> {
            m.itemName(Component.text(pl.getConfig().getString("messages.currency", "Soul Energy"), NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
            m.setEnchantmentGlintOverride(true);
            m.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        });
        return it;
    }

    private boolean isToken(ItemStack it) {
        return it != null && it.getType() == Material.SUNFLOWER && it.getPersistentDataContainer().has(key);
    }

    private void credit(Player p, int n) {
        pl.store.get(p.getUniqueId()).gain(n);
        pl.store.save();
        pl.flash(p, pl.msg("token-picked-up", "n", n));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p) || !isToken(e.getItem().getItemStack())) return;
        e.setCancelled(true);
        int n = e.getItem().getItemStack().getAmount();
        e.getItem().remove();
        credit(p, n);
    }

    // Any click/drag can move a token into the inventory or onto the cursor; sweep right after it resolves.
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent e) { later(e.getWhoClicked()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrag(InventoryDragEvent e) { later(e.getWhoClicked()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) { later(e.getPlayer()); }

    private void later(org.bukkit.entity.HumanEntity h) {
        if (h instanceof Player p) Bukkit.getScheduler().runTask(pl, () -> sweep(p));
    }

    private void sweep(Player p) {
        if (!p.isOnline()) return;
        int n = 0;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length; i++)
            if (isToken(c[i])) {
                n += c[i].getAmount();
                p.getInventory().setItem(i, null);
            }
        if (isToken(p.getItemOnCursor())) {
            n += p.getItemOnCursor().getAmount();
            p.setItemOnCursor(null);
        }
        if (n > 0) credit(p, n);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        PlayerData d = pl.store.get(p.getUniqueId());
        d.name = p.getName();
        if (!d.starterGranted) {
            d.starterGranted = true;
            long n = pl.num("starting-tokens");
            d.gain(n);
            p.sendMessage(pl.msg("starter", "n", n));
        }
        pl.store.save();
    }

    // ---------------------------------------------------------------- loot (section 3.4)

    private List<ItemStack> roll(LootTable table) {
        List<ItemStack> extra = new ArrayList<>();
        if (table == null) return extra;
        double chance = pl.getConfig().getDouble("loot.chances." + table.getKey().getKey(), 0);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (r.nextDouble() < chance) extra.add(item());
        if (r.nextDouble() < chance) extra.add(Enchants.randomBook());
        return extra;
    }

    @EventHandler(ignoreCancelled = true)
    public void onLoot(LootGenerateEvent e) {
        List<ItemStack> extra = roll(e.getLootTable());
        if (extra.isEmpty()) return;
        List<ItemStack> loot = new ArrayList<>(e.getLoot());
        loot.addAll(extra);
        e.setLoot(loot);
    }

    @EventHandler(ignoreCancelled = true)
    public void onVault(BlockDispenseLootEvent e) { // ominous trial vaults
        List<ItemStack> extra = roll(e.getLootTable());
        if (extra.isEmpty()) return;
        List<ItemStack> loot = new ArrayList<>(e.getDispensedLoot());
        loot.addAll(extra);
        e.setDispensedLoot(loot);
    }
}
